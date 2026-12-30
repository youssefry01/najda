import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterAll, afterEach, beforeAll, vi } from "vitest";
import { server } from "./support/server";

// No test may reach Firebase: a signed-in user is a fixed token.
vi.mock("@/lib/firebase/client", () => ({
  firebaseAuth: { currentUser: { uid: "uid-1", getIdToken: async () => "test-token" } },
}));

// Maps need WebGL, which jsdom has not. Tests see each marker and each line's data instead.
vi.mock("maplibre-gl", () => ({ setWorkerUrl: () => {}, getRTLTextPluginStatus: () => "loaded", setRTLTextPlugin: () => {} }));
vi.mock("react-map-gl/maplibre", async () => await import("./support/map"));

// jsdom knows the dialog element but not how to open it.
HTMLDialogElement.prototype.showModal = function showModal() { this.open = true; };
HTMLDialogElement.prototype.close = function close() { this.open = false; };

beforeAll(() => server.listen({ onUnhandledFrame: "error" }));
afterEach(() => {
  cleanup();
  server.resetHandlers();
});
afterAll(() => server.close());
