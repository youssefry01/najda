import { ACCOUNTS, Api, preparePassword, signUpOnce, tokenOf } from "./stack/client";
import { URLS } from "./stack/env.mjs";

interface Facility { id: number; name: string }
interface Unit { id: number; plateNumber: string }

/** Passwords for the demo accounts, one verified citizen, and a vehicle at each station. */
export default async function setup() {
  const { citizen, ...staff } = ACCOUNTS;
  await Promise.all(Object.values(staff).map(preparePassword));

  const admin = await Api.as("superAdmin");
  const units = await admin.call<Unit[]>("GET", "/api/units");
  if (units.some((unit) => unit.plateNumber === "AMB-1")) return; // the stack is still running from the last test run

  await signUpOnce(citizen);
  await preparePassword(citizen);
  const registered = await fetch(`${URLS.backend}/api/auth/register/citizen`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${await tokenOf(citizen)}` },
    body: JSON.stringify({
      firstName: "Mona", lastName: "Said", email: citizen, phone: "+201012345678", gender: "FEMALE",
      addressDetails: { governorate: "CAIRO", city: "Cairo", street: "12 Tahrir St" },
    }),
  });
  if (!registered.ok) throw new Error(`Citizen registration: ${registered.status} ${await registered.text()}`);

  const mona = await (await Api.as("citizen")).call<{ id: number }>("GET", "/api/auth/me");
  await admin.call("POST", `/api/users/${mona.id}/admin-phone-verification`, { verified: true, note: "test" });

  // Last, because they mark the setup as complete.
  const facilities = await admin.call<Facility[]>("GET", "/api/facilities");
  const station = (name: string) => facilities.find((facility) => facility.name === name)!.id;
  await admin.call("POST", "/api/units", { plateNumber: "AMB-1", unitType: "AMBULANCE", facilityId: station("Najda Test Ambulance Station") });
  await admin.call("POST", "/api/units", { plateNumber: "AMB-2", unitType: "AMBULANCE", facilityId: station("Najda Test Ambulance Station") });
  await admin.call("POST", "/api/units", { plateNumber: "POL-1", unitType: "POLICE_CAR", facilityId: station("Najda Test Police Station") });
}
