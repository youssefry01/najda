import { expect, test } from "@playwright/test";
import { Api, preparePassword, signUpOnce, tokenOf } from "./stack/client";
import { URLS } from "./stack/env.mjs";

/** An attack on the test stack: many made-up people sign up at once, all from this computer. */

const register = async (email: string) => {
  const response = await fetch(`${URLS.backend}/api/auth/register/citizen`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${await tokenOf(email)}` },
    body: JSON.stringify({ firstName: "Bot", lastName: "Net", email: "victim@example.com" }),
  });
  return response.status;
};
const count = (statuses: number[], status: number) => statuses.filter((one) => one === status).length;

test("bots cannot sign up in bulk, and the people already working notice nothing", async () => {
  const wave = Date.now();
  const bots = Array.from({ length: 40 }, (_, number) => `bot-${wave}-${number}@example.com`);
  await Promise.all(bots.map(signUpOnce));
  const boss = await Api.as("superAdmin");

  // Without a proven email: not one account, however often they try.
  const unproven = await Promise.all(bots.slice(0, 10).map(register));
  expect(count(unproven, 403)).toBe(10);

  // Even with one, a single address runs into its limit.
  await Promise.all(bots.slice(10).map(preparePassword));
  const proven = await Promise.all(bots.slice(10).map(register));
  expect(count(proven, 201)).toBeLessThanOrEqual(10);
  expect(count(proven, 429)).toBeGreaterThanOrEqual(20);

  const sara = await Api.as("sara");
  await sara.call("GET", "/api/incidents/active");
  await sara.call("PUT", "/api/dispatchers/online");

  // Nobody got an account in someone else's name.
  const exists = await fetch(`${URLS.backend}/api/auth/email-exists?email=victim@example.com`);
  expect(await exists.json()).toEqual({ exists: false });

  const { content } = await boss.call<{ content: { id: number; email: string }[] }>("GET", `/api/users?search=bot-${wave}&size=50`);
  expect(content.length).toBe(count(proven, 201));
});
