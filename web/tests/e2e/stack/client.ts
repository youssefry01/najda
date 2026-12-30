import { request, type APIRequestContext, type APIResponse } from "@playwright/test";
import { FIREBASE_PROJECT, URLS } from "./env.mjs";

export const PASSWORD = "Test-password-1";

/** The demo accounts the backend creates (SystemUserInitializer), plus one citizen made by the setup. */
export const ACCOUNTS = {
  superAdmin: "superadmin1@najda.com",
  admin: "admin1@najda.com",
  sara: "dispatcher1@najda.com",
  omar: "dispatcher2@najda.com",
  ambulance: "ambulance1@najda.com",
  secondAmbulance: "ambulance2@najda.com",
  police: "police1@najda.com",
  hospital: "hospital1@najda.com",
  citizen: "citizen@example.com",
} as const;

export type Account = keyof typeof ACCOUNTS;

const identity = `${URLS.firebase}/identitytoolkit.googleapis.com/v1`;

async function firebase(path: string, body: unknown, asOwner = false) {
  const response = await fetch(`${identity}/${path}${path.includes("?") ? "" : "?key=e2e"}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", ...(asOwner ? { Authorization: "Bearer owner" } : {}) },
    body: JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`Firebase emulator ${path}: ${await response.text()}`);
  return response.json();
}

async function accountsOf(email: string): Promise<{ localId: string }[]> {
  const { users } = await firebase(`projects/${FIREBASE_PROJECT}/accounts:lookup`, { email: [email] }, true);
  return users ?? [];
}

/** Gives an account the shared test password and a verified email. */
export async function preparePassword(email: string) {
  const [account] = await accountsOf(email);
  await firebase(
    `projects/${FIREBASE_PROJECT}/accounts:update`,
    { localId: account.localId, password: PASSWORD, emailVerified: true },
    true,
  );
}

/** The local Firebase may outlive the database between runs, so the account can already be there. */
export async function signUpOnce(email: string) {
  if ((await accountsOf(email)).length === 0) {
    await firebase("accounts:signUp", { email, password: PASSWORD, returnSecureToken: true });
  }
}

export async function tokenOf(email: string): Promise<string> {
  const { idToken } = await firebase("accounts:signInWithPassword", { email, password: PASSWORD, returnSecureToken: true });
  return idToken;
}

/** The backend as one signed-in person sees it. */
export class Api {
  private constructor(private readonly context: APIRequestContext) {}

  static async as(account: Account): Promise<Api> {
    const token = await tokenOf(ACCOUNTS[account]);
    return new Api(await request.newContext({ baseURL: URLS.backend, extraHTTPHeaders: { Authorization: `Bearer ${token}` } }));
  }

  /** Sends a request whatever the answer: for checking refusals. */
  send(method: string, path: string, data?: unknown): Promise<APIResponse> {
    return this.context.fetch(path, { method, data });
  }

  /** Sends a request that has to succeed, and returns its answer. */
  async call<T = Record<string, unknown>>(method: string, path: string, data?: unknown): Promise<T> {
    const response = await this.send(method, path, data);
    const text = await response.text();
    if (!response.ok()) throw new Error(`${method} ${path} -> ${response.status()} ${text}`);
    return (text ? JSON.parse(text) : undefined) as T;
  }
}
