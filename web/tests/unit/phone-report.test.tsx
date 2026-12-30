import { screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { beforeEach, expect, test, vi } from "vitest";
import PhoneReportSheet from "@/components/Dispatch/PhoneReport/PhoneReportSheet";
import type { PhoneReportRequest } from "@/types/incident";
import { incident, minutesAgo } from "../support/data";
import { renderApp } from "../support/render";
import { API, server } from "../support/server";

const egypt = { type: "Polygon", coordinates: [[[25, 22], [37, 22], [37, 32], [25, 32], [25, 22]]] };
const tahrir = { label: "Tahrir Square, Cairo", latitude: 30.0444, longitude: 31.2357 };

let sent: PhoneReportRequest[];
let nearby: unknown[];
const onClose = vi.fn();
const onOpenIncident = vi.fn();

beforeEach(() => {
  sent = [];
  nearby = [];
  onClose.mockReset();
  onOpenIncident.mockReset();
  server.use(
    http.get(`${API}/api/config/incident-location`, () => HttpResponse.json({ allowManualPin: true, manualPinMaxRadiusMeters: 300, boundary: egypt })),
    http.get(`${API}/api/phone-reports/address-search`, () => HttpResponse.json([tahrir])),
    http.get(`${API}/api/phone-reports/nearby`, () => HttpResponse.json(nearby)),
    http.post(`${API}/api/phone-reports`, async ({ request }) => {
      sent.push((await request.json()) as PhoneReportRequest);
      return HttpResponse.json(incident({ id: 55 }), { status: 201 });
    }),
  );
});

const open = () => renderApp(<PhoneReportSheet onClose={onClose} onOpenIncident={onOpenIncident} />);

async function findPlace(user: ReturnType<typeof open>["user"]) {
  await user.type(screen.getByPlaceholderText(/Street, landmark/), "Tahrir{Enter}");
  await user.click(await screen.findByRole("button", { name: tahrir.label }));
}

test("a call becomes an incident, which opens at once", async () => {
  const { user } = open();
  await user.type(screen.getByLabelText("Caller's number"), "٠٢ 2345-6789");
  await user.type(screen.getByLabelText("Caller's name (optional)"), "Mona");
  await user.click(screen.getByLabelText("Fire"));
  await user.type(screen.getByLabelText("What happened?"), "Smoke from the third floor");
  await findPlace(user);
  await user.click(screen.getByRole("button", { name: "Create incident" }));

  await waitFor(() => expect(onOpenIncident).toHaveBeenCalledWith(55));
  expect(onClose).toHaveBeenCalled();
  expect(sent).toHaveLength(1);
  expect(sent[0]).toMatchObject({
    category: "FIRE", callerPhone: "0223456789", callerName: "Mona", description: "Smoke from the third floor",
    latitude: tahrir.latitude, longitude: tahrir.longitude, address: tahrir.label, injuredCount: 0,
  });
  expect(sent[0].clientRequestId).toMatch(/^[\w-]{8,64}$/);
});

test("nothing is sent while something essential is missing, and the form says what", async () => {
  const { user } = open();
  await user.click(screen.getByRole("button", { name: "Create incident" }));

  expect(screen.getByText("Choose the type of emergency.")).toBeVisible();
  expect(screen.getByText("Write what the caller said.")).toBeVisible();
  expect(screen.getByText("Place the pin on the map.")).toBeVisible();
  expect(screen.getByLabelText("Caller's number")).toBeInvalid();
  expect(sent).toEqual([]);
});

test("a hidden number is no obstacle", async () => {
  const { user } = open();
  await user.click(screen.getByLabelText("The number is hidden or unknown"));
  await user.click(screen.getByLabelText("Medical"));
  await user.type(screen.getByLabelText("What happened?"), "A man collapsed");
  await findPlace(user);
  await user.click(screen.getByRole("button", { name: "Create incident" }));
  await waitFor(() => expect(sent[0]?.callerPhone).toBeNull());
});

test("a similar open incident nearby can be opened instead", async () => {
  nearby = [{ id: 12, category: "FIRE", status: "ASSIGNED", address: null, message: "Fire in a flat", distanceMeters: 80, createdAt: minutesAgo(4) }];
  const { user } = open();
  await findPlace(user);

  expect(await screen.findByText("An open incident is nearby. Is it the same one?")).toBeVisible();
  await user.click(screen.getByRole("button", { name: "Open this one" }));
  expect(onOpenIncident).toHaveBeenCalledWith(12);
  expect(sent).toEqual([]);
});

test("closing by accident does not lose what was written", async () => {
  const { user } = open();
  await user.type(screen.getByLabelText("What happened?"), "Car accident");
  await user.click(screen.getByRole("button", { name: "Close" }));
  expect(onClose).not.toHaveBeenCalled();

  await user.click(screen.getByRole("button", { name: "Discard" }));
  expect(onClose).toHaveBeenCalled();
});

test("a failed save keeps the form and shows the reason", async () => {
  server.use(http.post(`${API}/api/phone-reports`, () => HttpResponse.json({ message: "The incident location must be inside Egypt" }, { status: 422 })));
  const { user } = open();
  await user.click(screen.getByLabelText("The number is hidden or unknown"));
  await user.click(screen.getByLabelText("Police"));
  await user.type(screen.getByLabelText("What happened?"), "Robbery");
  await findPlace(user);
  await user.click(screen.getByRole("button", { name: "Create incident" }));

  expect(await screen.findByText("The incident location must be inside Egypt")).toBeVisible();
  expect(screen.getByLabelText("What happened?")).toHaveValue("Robbery");
  expect(onClose).not.toHaveBeenCalled();
});
