import { act, screen, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import TripRoute from "@/components/Map/TripRoute";
import { ROUTE_RETRY_MS } from "@/hooks/missions/useDrivingRoute";
import { renderApp } from "../support/render";
import { server } from "../support/server";

const station = { latitude: 30.048, longitude: 31.238 };
const incident = { latitude: 30.0626, longitude: 31.2497 };

const route = {
  routes: [{ distance: 4600, duration: 600, geometry: { coordinates: [[31.238, 30.048], [31.24, 30.05], [31.2497, 30.0626]] } }],
};

let routersUp: boolean;

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  routersUp = true;
  const answer = () => (routersUp ? HttpResponse.json(route) : new HttpResponse(null, { status: 503 }));
  server.use(
    http.get("https://router.project-osrm.org/*", answer),
    http.get("https://routing.openstreetmap.de/*", answer),
  );
});

afterEach(() => vi.useRealTimers());

const line = () => screen.getByTestId("line").dataset;

test("draws the driving route as a solid line", async () => {
  renderApp(<TripRoute id="route" trip={{ from: station, to: incident }} color="#2563eb" />);
  await waitFor(() => expect(line().dashed).toBe("false"));
  expect(screen.getByTestId("route").dataset.points).toBe("4");
});

test("a unit parked at its station gets its route once the routing service recovers", async () => {
  routersUp = false;
  renderApp(<TripRoute id="route" trip={{ from: station, to: incident }} color="#2563eb" />);

  // Never an empty map: a dashed straight line stands in.
  await act(() => vi.advanceTimersByTimeAsync(3_000));
  expect(line().dashed).toBe("true");
  expect(screen.getByTestId("route").dataset.points).toBe("2");

  // Nothing about the unit changes -- it is parked, its location sharing paused.
  routersUp = true;
  await act(() => vi.advanceTimersByTimeAsync(ROUTE_RETRY_MS + 1_000));
  await waitFor(() => expect(line().dashed).toBe("false"));
});

test("a moving unit keeps its last route while the next one loads", async () => {
  const view = renderApp(<TripRoute id="route" trip={{ from: station, to: incident }} color="#2563eb" />);
  await waitFor(() => expect(line().dashed).toBe("false"));

  routersUp = false;
  view.rerender(<TripRoute id="route" trip={{ from: { latitude: 30.055, longitude: 31.24 }, to: incident }} color="#2563eb" />);
  expect(line().dashed).toBe("false");
});

test("an old route is never shown towards a new destination", async () => {
  const view = renderApp(<TripRoute id="route" trip={{ from: station, to: incident }} color="#2563eb" />);
  await waitFor(() => expect(line().dashed).toBe("false"));

  routersUp = false;
  view.rerender(<TripRoute id="route" trip={{ from: station, to: { latitude: 30.1, longitude: 31.3 } }} color="#2563eb" />);
  expect(line().dashed).toBe("true");
});
