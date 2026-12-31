import { screen, waitFor, within } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { beforeEach, expect, test, vi } from "vitest";
import IncidentDetailPanel from "@/components/Dispatch/IncidentDetailPanel";
import IncidentQueueList from "@/components/Dispatch/IncidentQueueList";
import { useDispatchStore } from "@/store/dispatch-store";
import type { Incident } from "@/types/incident";
import { dispatcher, incident, minutesAgo, OMAR, SARA } from "../support/data";
import { renderApp } from "../support/render";
import { API, server } from "../support/server";

vi.mock("@/hooks/auth/useAuth", () => ({ default: () => ({ user: dispatcher, status: "authenticated" }) }));
vi.mock("@/lib/ws/hub", () => ({
  liveHub: { subscribe: () => () => {}, getStatus: () => "live", onStatusChange: () => () => {}, reset: () => {} },
}));

let open: Incident[];
let requests: string[];

beforeEach(() => {
  requests = [];
  useDispatchStore.setState({ selectedIncidentId: null, tab: "waiting", searchQuery: "" });
  const record = (name: string, answer: () => Response = () => new HttpResponse(null, { status: 204 })) =>
    async ({ request }: { request: Request }) => {
      const body = await request.text();
      requests.push(body ? `${name} ${body}` : name);
      return answer();
    };
  server.use(
    http.get(`${API}/api/incidents/active`, () => HttpResponse.json(open)),
    http.get(`${API}/api/incidents/:id/chat`, () => HttpResponse.json([])),
    http.get(`${API}/api/incidents/:id/timeline`, () =>
      HttpResponse.json([
        { id: 1, type: "REPORTED", actor: "Mona Said", details: { source: "CITIZEN_APP" }, at: minutesAgo(5) },
        { id: 2, type: "TAKEN_OVER", actor: "Omar Nabil", details: { from: "Sara Adel", reason: "on a call" }, at: minutesAgo(1) },
      ])),
    http.get(`${API}/api/incidents/:id/caller-contact`, () => HttpResponse.json({ phone: null, phoneVerified: false })),
    http.get(`${API}/api/incidents/:id/caller-history`, () => HttpResponse.json({ cancelledReports: 0, falseReports: 0 })),
    http.get(`${API}/api/incidents/:id/medical-profile`, () => HttpResponse.json({ shared: false, profile: null })),
    http.get(`${API}/api/incidents/:id/presence`, () => HttpResponse.json([])),
    http.put(`${API}/api/incidents/:id/presence`, () => HttpResponse.json([])),
    http.delete(`${API}/api/incidents/:id/presence`, () => new HttpResponse(null, { status: 204 })),
    http.get(`${API}/api/incidents/:id`, ({ params }) => HttpResponse.json(open.find((one) => one.id === Number(params.id)))),
    http.get(`${API}/api/hospital-transfers/incident/:id`, () => HttpResponse.json([])),
    http.get(`${API}/api/hospital-transfers/incident/:id/vitals`, () => HttpResponse.json([])),
    http.get(`${API}/api/missions`, () => HttpResponse.json([])),
    http.get(`${API}/api/units`, () => HttpResponse.json([])),
    http.post(`${API}/api/incidents/:id/take`, record("take")),
    http.post(`${API}/api/incidents/:id/release`, record("release")),
    http.post(`${API}/api/incidents/:id/take-over`, record("take-over")),
  );
});

const ownedBy = (person: typeof SARA) => ({ owner: { ...person, since: minutesAgo(3) } });

test("each dispatcher sees what waits, what is theirs, and everything", async () => {
  open = [
    incident({ id: 1, citizenName: "Waiting Caller", aiPriority: "LOW" }),
    incident({ id: 2, citizenName: "Critical Caller", aiPriority: "CRITICAL" }),
    incident({ id: 3, citizenName: "My Caller", ...ownedBy(SARA) }),
    incident({ id: 4, citizenName: "Omar's Caller", ...ownedBy(OMAR) }),
  ];
  const { user } = renderApp(<IncidentQueueList />);

  const waiting = await screen.findAllByRole("listitem");
  expect(waiting.map((row) => within(row).getByText(/Caller/).textContent)).toEqual(["#2 · Critical Caller", "#1 · Waiting Caller"]);
  expect(within(waiting[0]).getByText("Unhandled")).toBeVisible();

  await user.click(screen.getByRole("tab", { name: "Mine (1)" }));
  expect(screen.getByText("#3 · My Caller")).toBeVisible();
  expect(screen.queryByText(/Waiting Caller/)).toBeNull();

  await user.click(screen.getByRole("tab", { name: "All open (4)" }));
  expect(screen.getByText("Omar Nabil")).toBeVisible();
});

test("the queue reads in Arabic, priorities included", async () => {
  open = [incident({ aiPriority: "CRITICAL", citizenName: null, phoneReport: { takenBy: "Sara Adel" } })];
  renderApp(<IncidentQueueList />, { locale: "ar" });
  expect(await screen.findByText("حرجة")).toBeVisible();
  expect(screen.getByText(/متصل هاتفي/)).toBeVisible();
});

test("an incident nobody handles can be taken", async () => {
  open = [incident({ id: 7 })];
  useDispatchStore.setState({ selectedIncidentId: 7 });
  const { user } = renderApp(<IncidentDetailPanel />);

  await user.click(await screen.findByRole("button", { name: "Take" }));
  await waitFor(() => expect(requests).toEqual(["take"]));
});

test("someone else's incident can be watched but not changed, until it is taken over with a reason", async () => {
  open = [incident({ id: 7, ...ownedBy(OMAR) })];
  useDispatchStore.setState({ selectedIncidentId: 7 });
  const { user } = renderApp(<IncidentDetailPanel />);

  expect(await screen.findByText(/Omar Nabil is handling this incident/)).toBeVisible();
  expect(screen.queryByRole("button", { name: "Mark whole incident complete" })).toBeNull();
  expect(screen.queryByText("Mark as duplicate")).toBeNull();
  expect(screen.queryByText(/assign a unit/i)).toBeNull();

  await user.click(screen.getByRole("button", { name: "Take over" }));
  const confirm = screen.getByRole("button", { name: "Take over now" });
  expect(confirm).toBeDisabled();
  await user.type(screen.getByLabelText(/Why are you taking over/), "Omar is on another call");
  await user.click(confirm);
  await waitFor(() => expect(requests).toEqual(['take-over {"reason":"Omar is on another call"}']));
});

test("when a colleague was faster, the console says who", async () => {
  open = [incident({ id: 7 })];
  useDispatchStore.setState({ selectedIncidentId: 7 });
  server.use(http.post(`${API}/api/incidents/7/take`, () =>
    HttpResponse.json({ status: 409, message: "Omar Nabil is handling this incident." }, { status: 409 })));
  const { user } = renderApp(<IncidentDetailPanel />);

  await user.click(await screen.findByRole("button", { name: "Take" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("Omar Nabil is handling this incident.");
});

test("a half-written message never follows the dispatcher to another incident", async () => {
  open = [incident({ id: 7, ...ownedBy(SARA) }), incident({ id: 8, ...ownedBy(SARA) })];
  useDispatchStore.setState({ selectedIncidentId: 7 });
  const { user } = renderApp(<IncidentDetailPanel />);

  const box = await screen.findByPlaceholderText(/message/i);
  await user.type(box, "Stay with the patient");
  useDispatchStore.setState({ selectedIncidentId: 8 });

  await screen.findByRole("heading", { name: /#8/ });
  expect(screen.getByPlaceholderText(/message/i)).toHaveValue("");
});

test("the timeline tells who did what, newest first", async () => {
  open = [incident({ id: 7 })];
  useDispatchStore.setState({ selectedIncidentId: 7 });
  renderApp(<IncidentDetailPanel />);

  const newest = await screen.findByText("Took over from Sara Adel: on a call");
  const oldest = screen.getByText("Reported in the app");
  expect(newest.compareDocumentPosition(oldest) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
});
