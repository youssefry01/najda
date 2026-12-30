import { Client } from "@stomp/stompjs";
import { expect, test } from "@playwright/test";
import { ACCOUNTS, Api, tokenOf, type Account } from "./stack/client";
import { URLS } from "./stack/env.mjs";

/** The rules of the whole response, checked on the real backend and database without a browser. */

interface Incident { id: number; status: string; owner: { name: string } | null; citizenId: number | null }
interface Mission { id: number; status: string }
interface Unit { id: number; plateNumber: string; status: string }
interface Event { type: string; actor: string | null }

const people = {} as Record<Account, Api>;
const units = {} as Record<string, number>;

const phoneReport = (changes: object = {}) => ({
  category: "MEDICAL", description: "A man collapsed in the street", callerName: "Hany", callerPhone: "0223456789",
  latitude: 30.0444, longitude: 31.2357, address: "Tahrir Square", injuredCount: 1, clientRequestId: crypto.randomUUID(), ...changes,
});

const newIncident = (by: Account = "sara") => people[by].call<Incident>("POST", "/api/phone-reports", phoneReport());
const read = (id: number, by: Account = "sara") => people[by].call<Incident>("GET", `/api/incidents/${id}`);
const assign = (incidentId: number, plate: string, by: Account = "sara") =>
  people[by].call<Mission>("POST", "/api/missions/assign-unit", { incidentId, unitId: units[plate] });
const step = (by: Account, missionId: number, action: string, body?: object) =>
  people[by].call<Mission>("POST", `/api/missions/${missionId}/${action}`, body);
const statusOf = async (plate: string) =>
  (await people.sara.call<Unit[]>("GET", "/api/units")).find((unit) => unit.plateNumber === plate)!.status;

test.beforeAll(async () => {
  for (const account of Object.keys(ACCOUNTS) as Account[]) people[account] = await Api.as(account);
  for (const unit of await people.admin.call<Unit[]>("GET", "/api/units")) units[unit.plateNumber] = unit.id;
  for (const [account, plate] of [["ambulance", "AMB-1"], ["secondAmbulance", "AMB-2"], ["police", "POL-1"]] as const) {
    const started = await people[account].send("POST", "/api/shifts/start", { unitId: units[plate] });
    expect([200, 409]).toContain(started.status()); // 409: still on shift from the last run
  }
  await people.sara.call("PUT", "/api/dispatchers/online");
  await people.omar.call("PUT", "/api/dispatchers/online");
});

test("from the citizen's report to the hospital door, although the first ambulance refuses", async () => {
  const reported = await people.citizen.call<Incident>("POST", "/api/incidents", {
    category: "MEDICAL", textMessage: "My father has chest pain", latitude: 30.0444, longitude: 31.2357, locationSource: "GPS", injuredCount: 1,
  });
  await people.sara.call("POST", `/api/incidents/${reported.id}/take`);

  const refused = await assign(reported.id, "AMB-1");
  await step("ambulance", refused.id, "reject", { reason: "Flat tyre" });
  expect((await read(reported.id)).status).toBe("DISPATCHER_REVIEW"); // back in the queue, not lost as "assigned"
  expect(await statusOf("AMB-1")).toBe("AVAILABLE");

  const mission = await assign(reported.id, "AMB-2");
  for (const action of ["accept", "en-route", "arrived"]) await step("secondAmbulance", mission.id, action);

  const me = await people.hospital.call<{ facilityId: number }>("GET", "/api/auth/me");
  const transfer = await people.secondAmbulance.call<{ id: number }>("POST", "/api/hospital-transfers/select", { missionId: mission.id, hospitalId: me.facilityId });
  await people.secondAmbulance.call("POST", `/api/hospital-transfers/${transfer.id}/en-route`);
  await people.secondAmbulance.call("POST", "/api/hospital-transfers/vitals", { hospitalTransferId: transfer.id, heartRate: 96, spo2: 95, consciousnessLevel: "ALERT" });
  expect(await people.hospital.call<unknown[]>("GET", `/api/hospital-transfers/${transfer.id}/vitals`)).toHaveLength(1);
  await people.secondAmbulance.call("POST", `/api/hospital-transfers/${transfer.id}/arrived`);

  expect((await read(reported.id, "citizen")).status).toBe("RESOLVED");
  expect(await statusOf("AMB-2")).toBe("AVAILABLE");
  const timeline = await people.sara.call<Event[]>("GET", `/api/incidents/${reported.id}/timeline`);
  expect(timeline.map((event) => event.type)).toEqual([
    "REPORTED", "TAKEN", "UNIT_ASSIGNED", "UNIT_REJECTED", "UNIT_ASSIGNED", "UNIT_ACCEPTED", "UNIT_EN_ROUTE", "UNIT_ARRIVED", "UNIT_FINISHED", "RESOLVED",
  ]);
});

test("of two dispatchers taking an incident at the same moment, exactly one gets it", async () => {
  for (let round = 0; round < 5; round++) {
    const { id } = await newIncident("omar");
    await people.omar.call("POST", `/api/incidents/${id}/release`);

    const answers = await Promise.all([
      people.sara.send("POST", `/api/incidents/${id}/take`),
      people.omar.send("POST", `/api/incidents/${id}/take`),
    ]);
    expect(answers.map((answer) => answer.status()).sort()).toEqual([204, 409]);
    const owner = answers[0].ok() ? "sara" : "omar";
    await people[owner].call("POST", `/api/incidents/${id}/complete`);
  }
});

test("a dispatcher cannot act on a colleague's incident until taking it over, on the record", async () => {
  const { id } = await newIncident("sara");
  for (const [path, body] of [
    ["/api/missions/assign-unit", { incidentId: id, unitId: units["AMB-1"] }],
    [`/api/incidents/${id}/complete`, undefined],
    [`/api/incidents/${id}/false-report`, { type: "PRANK_OR_HOAX" }],
  ] as const) {
    const refused = await people.omar.send("POST", path, body);
    expect(refused.status(), path).toBe(409);
    expect(await refused.text()).toContain("is handling this incident");
  }
  expect((await people.omar.send("POST", `/api/incidents/${id}/take-over`, { reason: " " })).status()).toBe(400);

  await people.omar.call("POST", `/api/incidents/${id}/take-over`, { reason: "Sara is on a call" });
  await people.omar.call("POST", `/api/incidents/${id}/complete`);
  const events = await people.sara.call<Event[]>("GET", `/api/incidents/${id}/timeline`);
  expect(events.map((event) => event.type)).toEqual(["REPORTED", "TAKEN", "TAKEN_OVER", "RESOLVED"]);
});

test("closing a duplicate frees the units that were sent to it", async () => {
  const original = await newIncident();
  const duplicate = await newIncident();
  const mission = await assign(duplicate.id, "AMB-1");
  await step("ambulance", mission.id, "accept");
  expect(await statusOf("AMB-1")).toBe("BUSY");

  await people.sara.call("POST", `/api/incidents/${duplicate.id}/mark-duplicate`, { canonicalIncidentId: original.id });
  expect(await statusOf("AMB-1")).toBe("AVAILABLE");
  expect((await read(duplicate.id)).status).toBe("CANCELLED");
  await people.sara.call("POST", `/api/incidents/${original.id}/complete`);
});

test("a hospital stops expecting a patient whose mission dispatch has cancelled", async () => {
  const incident = await newIncident();
  const mission = await assign(incident.id, "AMB-1");
  for (const action of ["accept", "en-route", "arrived"]) await step("ambulance", mission.id, action);
  const { facilityId } = await people.hospital.call<{ facilityId: number }>("GET", "/api/auth/me");
  const transfer = await people.ambulance.call<{ id: number }>("POST", "/api/hospital-transfers/select", { missionId: mission.id, hospitalId: facilityId });
  const expected = async () => (await people.hospital.call<{ id: number }[]>("GET", `/api/hospital-transfers?hospitalId=${facilityId}`)).some(({ id }) => id === transfer.id);
  expect(await expected()).toBe(true);

  await people.sara.call("POST", `/api/missions/${mission.id}/cancel`);
  expect(await expected()).toBe(false);
  expect((await people.ambulance.send("POST", `/api/hospital-transfers/${transfer.id}/arrived`)).status()).toBe(409);
  await people.sara.call("POST", `/api/incidents/${incident.id}/complete`);
});

test("a phone report is filed once, corrected, and cancelled by dispatch; the caller's number stays with dispatch", async () => {
  const report = phoneReport({ category: "FIRE" });
  const [first, second] = await Promise.all([
    people.sara.call<Incident>("POST", "/api/phone-reports", report),
    people.sara.call<Incident>("POST", "/api/phone-reports", report),
  ]);
  expect(second.id).toBe(first.id);
  expect(first.citizenId).toBeNull();

  await people.sara.call("PUT", `/api/phone-reports/${first.id}`, { ...report, address: "14 Tahrir St", injuredCount: 3 });
  expect(await read(first.id)).toMatchObject({ address: "14 Tahrir St", injuredCount: 3 });
  expect(await people.omar.call("GET", `/api/incidents/${first.id}/caller-contact`)).toEqual({ phone: "0223456789", phoneVerified: false });
  expect((await people.ambulance.send("GET", `/api/incidents/${first.id}/caller-contact`)).status()).toBe(403);
  expect((await people.citizen.send("POST", "/api/phone-reports", phoneReport())).status()).toBe(403);
  expect((await people.sara.send("POST", "/api/phone-reports", phoneReport({ latitude: 48.85, longitude: 2.35 }))).status()).toBe(422);

  await people.sara.call("POST", `/api/incidents/${first.id}/cancel`, { category: "SITUATION_RESOLVED" });
  expect((await read(first.id)).status).toBe("CANCELLED");
});

test("an Admin cannot take over a Super Admin, and a disabled account is locked out at once", async () => {
  const boss = await people.superAdmin.call<{ id: number }>("GET", "/api/auth/me");
  expect((await people.admin.send("POST", `/api/users/${boss.id}/admin-override-email`, { email: "attacker@example.com" })).status()).toBe(403);
  expect((await people.admin.send("POST", `/api/users/${boss.id}/password-reset-link`)).status()).toBe(403);
  expect((await people.admin.send("POST", `/api/users/${boss.id}/disable`)).status()).toBe(403);

  const omar = await people.omar.call<{ id: number }>("GET", "/api/auth/me");
  await people.admin.call("POST", `/api/users/${omar.id}/disable`);
  try {
    const refused = await people.omar.send("GET", "/api/incidents/active");
    expect(refused.status()).toBe(403);
    expect(await refused.text()).toContain("ACCOUNT_DISABLED");
    expect((await people.omar.send("GET", "/api/auth/me")).status()).toBe(200);
  } finally {
    await people.admin.call("POST", `/api/users/${omar.id}/enable`);
  }
  expect((await people.omar.send("GET", "/api/incidents/active")).status()).toBe(200);
});

test("live updates need a sign-in and never carry data", async () => {
  const connect = (token?: string) =>
    new Promise<Client | null>((resolve) => {
      const client = new Client({
        webSocketFactory: () => new WebSocket(`${URLS.backend.replace("http", "ws")}/ws`),
        connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
        reconnectDelay: 0,
        onConnect: () => resolve(client),
        onWebSocketClose: () => resolve(null),
      });
      client.activate();
    });

  expect(await connect()).toBeNull();
  expect(await connect("made-up")).toBeNull();

  const client = await connect(await tokenOf(ACCOUNTS.sara));
  const heard: string[] = [];
  client!.subscribe("/topic/incidents", (message) => heard.push(message.body));
  await new Promise((resolve) => setTimeout(resolve, 300));
  const incident = await newIncident();
  await expect.poll(() => heard.length).toBeGreaterThan(0);
  expect(new Set(heard)).toEqual(new Set(['{"type":"refresh"}']));
  await client!.deactivate();
  await people.sara.call("POST", `/api/incidents/${incident.id}/complete`);
});
