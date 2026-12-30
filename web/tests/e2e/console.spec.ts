import { expect, test, type Browser, type BrowserContextOptions, type Page } from "@playwright/test";
import { ACCOUNTS, Api, PASSWORD, type Account } from "./stack/client";

/** What people see and do, in real browsers. Everything outside the test stack is replaced: maps, routes, analytics. */

const ROUTE = { routes: [{ distance: 4200, duration: 540, geometry: { coordinates: [[31.238, 30.048], [31.237, 30.046], [31.2357, 30.0444]] } }] };

async function open(browser: Browser, account: Account, options: BrowserContextOptions & { blockLiveUpdates?: boolean } = {}): Promise<Page> {
  const { blockLiveUpdates, ...contextOptions } = options;
  const context = await browser.newContext(contextOptions);
  await context.route(/^https:\/\//, (route) => {
    const url = route.request().url();
    if (url.includes("openfreemap.org/styles")) return route.fulfill({ json: { version: 8, sources: {}, layers: [] } });
    if (url.includes("/route/v1/driving/")) return route.fulfill({ json: ROUTE });
    return route.abort();
  });
  if (blockLiveUpdates) await context.routeWebSocket(/\/ws$/, (socket) => socket.close());

  const page = await context.newPage();
  await page.goto("/login");
  await page.locator('input[type="email"]').fill(ACCOUNTS[account]);
  await page.locator('input[type="password"]').fill(PASSWORD);
  await page.locator('button[type="submit"]').click();
  await page.waitForURL((url) => !url.pathname.startsWith("/login"));
  return page;
}

const nameOf = async (account: Account) => {
  const me = await (await Api.as(account)).call<{ firstName: string; lastName: string }>("GET", "/api/auth/me");
  return `${me.firstName} ${me.lastName}`;
};

const fileReport = async (description: string) =>
  (await Api.as("omar")).call<{ id: number }>("POST", "/api/phone-reports", {
    category: "FIRE", description, callerName: null, callerPhone: null, latitude: 30.05, longitude: 31.24, address: "Ramses St", injuredCount: 0, clientRequestId: crypto.randomUUID(),
  });

/** Leaves nothing open for the next test. */
test.afterEach(async () => {
  const boss = await Api.as("superAdmin");
  for (const { id } of await boss.call<{ id: number }[]>("GET", "/api/incidents/active")) await boss.call("DELETE", `/api/incidents/${id}`);
});

test("a call taken by one dispatcher appears at once on a colleague's console, who can watch and then take over", async ({ browser }) => {
  const [sara, omar] = await Promise.all([open(browser, "sara"), open(browser, "omar")]);
  const [saraName, omarName] = await Promise.all([nameOf("sara"), nameOf("omar")]);
  await expect(sara.getByRole("status").filter({ hasText: "Live" })).toBeVisible();
  await expect(omar.getByRole("status").filter({ hasText: "Live" })).toBeVisible();

  await sara.getByRole("button", { name: "New phone report" }).click();
  const form = sara.getByRole("dialog", { name: "New phone report" });
  await form.getByLabel("Caller's number").fill("02 2345 6789");
  await form.getByText("Fire", { exact: true }).click();
  await form.getByLabel("What happened?").fill("Smoke from the third floor");
  await form.locator("canvas").click();
  await form.getByRole("button", { name: "Create incident" }).click();
  await expect(form).toBeHidden();
  await expect(sara.getByText("You are handling this incident")).toBeVisible();
  await expect(sara.getByRole("listitem").filter({ hasText: "Phone caller" })).toBeVisible();
  await sara.screenshot({ path: "test-results/console-en.png" });

  // Nobody touches Omar's console: the incident arrives by itself.
  await omar.getByRole("tab", { name: /All open \(1\)/ }).click({ timeout: 5_000 });
  await omar.getByRole("listitem").filter({ hasText: "Phone caller" }).click();
  await expect(omar.getByText(`${saraName} is handling this incident`)).toBeVisible();
  await expect(omar.getByRole("button", { name: /complete/i })).toHaveCount(0);

  await omar.getByRole("button", { name: "Take over" }).click();
  await omar.getByLabel(/Why are you taking over/).fill("Shift change");
  await omar.getByRole("button", { name: "Take over now" }).click();
  await expect(omar.getByText("You are handling this incident")).toBeVisible();
  await expect(sara.getByText(`${omarName} is handling this incident`)).toBeVisible();
  await expect(sara.getByText(`Took over from ${saraName}: Shift change`)).toBeVisible();
});

test("when live updates are blocked, the console says so and still shows new incidents", async ({ browser }) => {
  const page = await open(browser, "sara", { blockLiveUpdates: true });
  await expect(page.getByText("Backup mode")).toBeVisible({ timeout: 15_000 });

  await fileReport("Kitchen fire");
  await expect(page.getByRole("tab", { name: "All open (1)" })).toBeVisible({ timeout: 10_000 });
});

test("a crew sees the route from its station although it never shared a position", async ({ browser }) => {
  const [admin, sara, crew] = await Promise.all([Api.as("admin"), Api.as("sara"), Api.as("ambulance")]);
  const unit = (await admin.call<{ id: number; plateNumber: string }[]>("GET", "/api/units")).find(({ plateNumber }) => plateNumber === "AMB-1")!;
  await crew.send("POST", "/api/shifts/start", { unitId: unit.id });
  const incident = await sara.call<{ id: number }>("POST", "/api/phone-reports", {
    category: "MEDICAL", description: "Chest pain", callerName: "Hany", callerPhone: "0100000000", latitude: 30.0444, longitude: 31.2357, address: "Tahrir", injuredCount: 1, clientRequestId: crypto.randomUUID(),
  });
  await sara.call("POST", "/api/missions/assign-unit", { incidentId: incident.id, unitId: unit.id });

  const page = await open(browser, "ambulance");
  await page.getByRole("button", { name: /accept/i }).first().click();
  await expect(page.locator("canvas").first()).toBeVisible();
  await expect(page.getByText("Dashed line: approximate", { exact: false })).toHaveCount(0);
  await expect(page.getByText("From station", { exact: false })).toBeVisible();
  await expect(page.getByTitle("Your station")).toBeInViewport();
  await expect(page.getByText(/Reported by phone, taken by/)).toBeVisible();
  await page.screenshot({ path: "test-results/responder-en.png", fullPage: true });
});

test("the console works in Arabic, from right to left", async ({ browser }) => {
  await fileReport("حريق في مطبخ");
  const page = await open(browser, "sara");
  await page.request.post("/api/locale", { data: { locale: "ar" } });
  await page.reload();

  await expect(page.locator("html")).toHaveAttribute("dir", "rtl");
  await page.getByRole("tab", { name: /كل المفتوحة/ }).click();
  await page.getByRole("listitem").filter({ hasText: "متصل هاتفي" }).click();
  await expect(page.getByRole("button", { name: "بلاغ هاتفي جديد" })).toBeVisible();
  await expect(page.getByText("تم الإبلاغ هاتفيًا")).toBeVisible();
  await page.screenshot({ path: "test-results/console-ar.png" });
});

test("on a phone-sized screen the list and the incident take turns, with nothing cut off", async ({ browser }) => {
  await fileReport("Car on fire");
  const page = await open(browser, "sara", { viewport: { width: 390, height: 844 } });
  await page.getByRole("tab", { name: /All open/ }).click();
  await page.getByRole("listitem").first().click();
  await expect(page.getByRole("button", { name: "All incidents" })).toBeVisible();
  await page.screenshot({ path: "test-results/console-phone.png" });
  const map = (await page.getByTestId("live-map").boundingBox())!;
  const title = (await page.getByRole("heading", { name: /Incident #/ }).boundingBox())!;
  expect(map.y + map.height).toBeLessThanOrEqual(title.y);
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);

  await page.getByRole("button", { name: "All incidents" }).click();
  await expect(page.getByRole("tab", { name: /All open/ })).toBeVisible();
});

test("a citizen reports an emergency and watches its status change without refreshing", async ({ browser }) => {
  const context: BrowserContextOptions = { permissions: ["geolocation"], geolocation: { latitude: 30.0444, longitude: 31.2357 } };
  const page = await open(browser, "citizen", context);
  const citizen = await Api.as("citizen");
  const sara = await Api.as("sara");
  const reported = await citizen.call<{ id: number }>("POST", "/api/incidents", {
    category: "POLICE", textMessage: "Someone is breaking in", latitude: 30.0444, longitude: 31.2357, locationSource: "GPS", injuredCount: 0,
  });
  await page.goto("/emergency");
  await expect(page.getByText(new RegExp(`#${reported.id} · New`))).toBeVisible();

  await sara.call("POST", `/api/incidents/${reported.id}/complete`);
  await expect(page.getByText(new RegExp(`#${reported.id} · New`))).toBeHidden({ timeout: 5_000 });
});

test("pages that do not exist, and pages in someone else's frame, are handled properly", async ({ page, request }) => {
  await page.goto("/no-such-page");
  await expect(page.getByRole("heading", { name: "Page not found" })).toBeVisible();
  await expect(page.getByText(/122 \(police\)/)).toBeVisible();

  const headers = (await request.get("/login")).headers();
  expect(headers["x-frame-options"]).toBe("DENY");
  expect(headers["x-content-type-options"]).toBe("nosniff");
  expect(headers["content-security-policy"]).toContain("frame-ancestors 'none'");
  expect(headers["x-powered-by"]).toBeUndefined();
});
