import { Client, ReconnectionTimeMode, type StompConfig, type StompSubscription } from "@stomp/stompjs";
import { WS_URL } from "@/lib/config/backend";
import { firebaseAuth } from "@/lib/firebase/client";

type Listener = () => void;

interface TopicEntry {
  listeners: Set<Listener>;
  subscription: StompSubscription | null;
}

/**
 * - `connecting`: the socket is being opened, nothing is known yet.
 * - `live`: changes arrive the moment they happen.
 * - `backup`: the socket cannot be used (blocked by an extension, a VPN or the network, or the server is waking up),
 *   so screens are refreshed over normal requests every few seconds instead.
 */
export type LiveStatus = "connecting" | "live" | "backup";

/** How long the connection is kept after the last listener leaves (page changes re-subscribe at once). */
const IDLE_DISCONNECT_MS = 10_000;

/** A tab that was hidden at least this long may have missed events: catch up when it is shown again. */
const STALE_AFTER_HIDDEN_MS = 30_000;

/** Without a connection for this long, backup mode takes over. */
export const BACKUP_AFTER_MS = 6_000;

/** How often screens refresh in backup mode. */
export const BACKUP_REFRESH_MS = 5_000;

interface HubOptions {
  createClient: (config: StompConfig) => Client;
  /** The signed-in user's ID token. The server only accepts connections that carry one. */
  getToken: () => Promise<string | null>;
}

/**
 * One shared, self-healing live-update connection for the whole page.
 *
 *  - Messages carry no data, only "this topic changed": listeners refetch over REST, where access is checked.
 *  - ONE socket, and one STOMP subscription per topic, fanned out to every interested listener.
 *  - Heartbeats both ways: a dead socket is detected within ~20 s and reopened; every subscription is restored.
 *  - Whenever there is no working socket, every listener is called on a timer, so nothing ever stays stale.
 */
export class LiveHub {
  private client: Client | null = null;
  private readonly topics = new Map<string, TopicEntry>();
  private readonly statusListeners = new Set<Listener>();
  private status: LiveStatus = "connecting";
  private hasConnected = false;
  private idleTimer: ReturnType<typeof setTimeout> | null = null;
  private backupDelay: ReturnType<typeof setTimeout> | null = null;
  private backupTimer: ReturnType<typeof setInterval> | null = null;
  private hiddenAt: number | null = null;
  private browserListenersAttached = false;

  constructor(private readonly options: HubOptions) {}

  /** Calls `listener` whenever something on `topic` changed or may have been missed. Returns the unsubscribe function. */
  subscribe(topic: string, listener: Listener): () => void {
    this.cancelIdleDisconnect();

    let entry = this.topics.get(topic);
    if (!entry) {
      entry = { listeners: new Set(), subscription: null };
      this.topics.set(topic, entry);
    }
    entry.listeners.add(listener);

    this.ensureClient();
    if (this.client?.connected) this.attach(topic, entry);

    return () => {
      entry.listeners.delete(listener);
      if (entry.listeners.size === 0) {
        entry.subscription?.unsubscribe();
        this.topics.delete(topic);
      }
      this.scheduleIdleDisconnectIfUnused();
    };
  }

  getStatus = (): LiveStatus => this.status;

  onStatusChange = (listener: Listener): (() => void) => {
    this.statusListeners.add(listener);
    return () => this.statusListeners.delete(listener);
  };

  /** Drops the connection and opens a new one: the person signed in has changed, and with them what may be heard. */
  reset() {
    this.close();
    if (this.topics.size > 0) this.ensureClient();
  }

  private attach(topic: string, entry: TopicEntry) {
    if (entry.subscription || !this.client?.connected) return;
    entry.subscription = this.client.subscribe(topic, () => entry.listeners.forEach((listener) => listener()));
  }

  private ensureClient() {
    if (this.client) return;

    const client = this.options.createClient({
      brokerURL: WS_URL,
      reconnectDelay: 3_000,
      maxReconnectDelay: 30_000,
      reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
      heartbeatIncoming: 10_000,
      heartbeatOutgoing: 10_000,
      connectionTimeout: 10_000,
    });

    // Asked for before every (re)connect: an ID token lives one hour, a console stays open all day.
    client.beforeConnect = async () => {
      const token = await this.options.getToken().catch(() => null);
      client.connectHeaders = token ? { Authorization: `Bearer ${token}` } : {};
    };

    client.onConnect = () => {
      const mayHaveMissedEvents = this.hasConnected || this.backupTimer !== null;
      this.stopBackup();
      this.setStatus("live");
      // A new socket starts with no subscriptions: restore every topic that is still wanted.
      for (const [topic, entry] of this.topics) {
        entry.subscription = null;
        this.attach(topic, entry);
      }
      if (mayHaveMissedEvents) this.notifyAll();
      this.hasConnected = true;
    };

    client.onWebSocketClose = () => {
      if (this.client !== client) return; // closed on purpose
      for (const entry of this.topics.values()) entry.subscription = null;
      this.scheduleBackup();
    };

    this.client = client;
    this.setStatus("connecting");
    this.scheduleBackup();
    client.activate();
    this.attachBrowserListeners();
  }

  private scheduleBackup() {
    if (this.backupDelay || this.backupTimer) return;
    this.backupDelay = setTimeout(() => {
      this.backupDelay = null;
      this.setStatus("backup");
      this.notifyAll();
      this.backupTimer = setInterval(() => {
        if (document.visibilityState !== "hidden") this.notifyAll();
      }, BACKUP_REFRESH_MS);
    }, BACKUP_AFTER_MS);
  }

  private stopBackup() {
    if (this.backupDelay) clearTimeout(this.backupDelay);
    if (this.backupTimer) clearInterval(this.backupTimer);
    this.backupDelay = null;
    this.backupTimer = null;
  }

  private notifyAll() {
    for (const entry of this.topics.values()) entry.listeners.forEach((listener) => listener());
  }

  private setStatus(status: LiveStatus) {
    if (this.status === status) return;
    this.status = status;
    this.statusListeners.forEach((listener) => listener());
  }

  private attachBrowserListeners() {
    if (this.browserListenersAttached || typeof window === "undefined") return;
    this.browserListenersAttached = true;

    document.addEventListener("visibilitychange", () => {
      if (document.visibilityState === "hidden") {
        this.hiddenAt = Date.now();
        return;
      }
      const hiddenFor = this.hiddenAt ? Date.now() - this.hiddenAt : 0;
      this.hiddenAt = null;
      if (hiddenFor > STALE_AFTER_HIDDEN_MS && this.client) {
        // Timers were throttled while hidden: assume events were missed.
        this.notifyAll();
        if (!this.client.connected) this.reset();
      }
    });

    // The network came back: do not wait for the next retry tick.
    window.addEventListener("online", () => {
      if (this.client && !this.client.connected) this.reset();
    });
  }

  private close() {
    this.stopBackup();
    const client = this.client;
    this.client = null;
    this.hasConnected = false;
    for (const entry of this.topics.values()) entry.subscription = null;
    void client?.deactivate();
  }

  private scheduleIdleDisconnectIfUnused() {
    if (this.topics.size > 0 || this.idleTimer) return;
    this.idleTimer = setTimeout(() => {
      this.idleTimer = null;
      if (this.topics.size === 0) this.close();
    }, IDLE_DISCONNECT_MS);
  }

  private cancelIdleDisconnect() {
    if (!this.idleTimer) return;
    clearTimeout(this.idleTimer);
    this.idleTimer = null;
  }
}

export const liveHub = new LiveHub({
  createClient: (config) => new Client(config),
  getToken: async () => (await firebaseAuth.currentUser?.getIdToken()) ?? null,
});
