import type { Client, StompConfig } from "@stomp/stompjs";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { BACKUP_AFTER_MS, BACKUP_REFRESH_MS, LiveHub } from "@/lib/ws/hub";

/** Stands in for the socket: the test decides when it opens, drops or delivers a message. */
class FakeClient {
  connected = false;
  connectHeaders: Record<string, string> = {};
  beforeConnect: () => Promise<void> = async () => {};
  onConnect: () => void = () => {};
  onWebSocketClose: () => void = () => {};
  handlers = new Map<string, () => void>();
  activate = vi.fn();
  deactivate = vi.fn(async () => { this.connected = false; });

  constructor(readonly config: StompConfig) {}

  subscribe(topic: string, handler: () => void) {
    this.handlers.set(topic, handler);
    return { unsubscribe: () => this.handlers.delete(topic) };
  }
  async open() {
    await this.beforeConnect();
    this.connected = true;
    this.onConnect();
  }
  drop() {
    this.connected = false;
    this.handlers.clear();
    this.onWebSocketClose();
  }
}

let clients: FakeClient[];
let token: string | null;
let hub: LiveHub;

beforeEach(() => {
  vi.useFakeTimers();
  clients = [];
  token = "token-1";
  hub = new LiveHub({
    createClient: (config) => {
      const client = new FakeClient(config);
      clients.push(client);
      return client as unknown as Client;
    },
    getToken: async () => token,
  });
});

afterEach(() => vi.useRealTimers());

test("the connection proves who is signed in, with a fresh token every time", async () => {
  hub.subscribe("/topic/incidents", vi.fn());
  await clients[0].open();
  expect(clients[0].connectHeaders).toEqual({ Authorization: "Bearer token-1" });

  token = "token-2";
  clients[0].drop();
  await clients[0].open();
  expect(clients[0].connectHeaders).toEqual({ Authorization: "Bearer token-2" });
});

test("a change is heard at once while live, by every listener, over one subscription", async () => {
  const first = vi.fn();
  const second = vi.fn();
  hub.subscribe("/topic/incidents", first);
  hub.subscribe("/topic/incidents", second);
  await clients[0].open();
  expect(hub.getStatus()).toBe("live");

  clients[0].handlers.get("/topic/incidents")!();
  expect(first).toHaveBeenCalledTimes(1);
  expect(second).toHaveBeenCalledTimes(1);
  expect(clients).toHaveLength(1);
});

test("when the socket is blocked, screens refresh every few seconds instead", () => {
  const refresh = vi.fn();
  hub.subscribe("/topic/incidents", refresh);

  vi.advanceTimersByTime(BACKUP_AFTER_MS);
  expect(hub.getStatus()).toBe("backup");
  expect(refresh).toHaveBeenCalledTimes(1);

  vi.advanceTimersByTime(BACKUP_REFRESH_MS * 3);
  expect(refresh).toHaveBeenCalledTimes(4);
});

test("backup mode ends as soon as the socket opens, after one catch-up", async () => {
  const refresh = vi.fn();
  hub.subscribe("/topic/incidents", refresh);
  vi.advanceTimersByTime(BACKUP_AFTER_MS);
  refresh.mockClear();

  await clients[0].open();
  expect(hub.getStatus()).toBe("live");
  expect(refresh).toHaveBeenCalledTimes(1);

  vi.advanceTimersByTime(BACKUP_REFRESH_MS * 5);
  expect(refresh).toHaveBeenCalledTimes(1);
});

test("a short drop restores the subscription and catches up without showing backup mode", async () => {
  const refresh = vi.fn();
  hub.subscribe("/topic/units", refresh);
  await clients[0].open();
  clients[0].drop();
  vi.advanceTimersByTime(BACKUP_AFTER_MS / 2);
  await clients[0].open();

  expect(hub.getStatus()).toBe("live");
  expect(refresh).toHaveBeenCalledTimes(1);
  expect(clients[0].handlers.has("/topic/units")).toBe(true);
});

test("a different person signing in gets a new connection", async () => {
  hub.subscribe("/topic/incidents", vi.fn());
  await clients[0].open();
  hub.reset();

  expect(clients[0].deactivate).toHaveBeenCalled();
  expect(clients).toHaveLength(2);
  await clients[1].open();
  expect(clients[1].handlers.has("/topic/incidents")).toBe(true);
});

test("the socket closes once nobody listens any more", async () => {
  const stop = hub.subscribe("/topic/incidents", vi.fn());
  await clients[0].open();
  stop();
  vi.advanceTimersByTime(20_000);
  expect(clients[0].deactivate).toHaveBeenCalled();
});
