import type { Browser, BrowserContextOptions, Page } from "@playwright/test";
import { ACCOUNTS, PASSWORD, type Account } from "./client";

const ROUTE = { routes: [{ distance: 4200, duration: 540, geometry: { coordinates: [[31.238, 30.048], [31.237, 30.046], [31.2357, 30.0444]] } }] };

/** A browser signed in as this account. Everything outside the test stack is replaced: maps, routes, analytics. */
export async function open(browser: Browser, account: Account, options: BrowserContextOptions & { blockLiveUpdates?: boolean } = {}): Promise<Page> {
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
