import { expect, test, type Page } from "@playwright/test";
import { open } from "./stack/browser";
import { Api, type Account } from "./stack/client";

/** Every page on a small phone: nothing may stick out of the screen. */

const PHONE = { viewport: { width: 360, height: 740 }, isMobile: true, hasTouch: true };

const PAGES: [Account, string[]][] = [
  ["superAdmin", ["/admin", "/admin/facilities", "/admin/units", "/admin/incidents", "/admin/devices", "/admin/applications", "/admin/legal", "/admin/guidance", "/admin/first-aid", "/account"]],
  ["sara", ["/dispatch", "/notifications"]],
  ["ambulance", ["/responder"]],
  ["hospital", ["/hospital"]],
  ["citizen", ["/emergency", "/", "/first-aid", "/about", "/support", "/terms", "/status"]],
];

/** What reaches past the edge of the screen, except inside a strip that is meant to scroll sideways. */
const sticksOut = (page: Page) =>
  page.evaluate(() => {
    const width = document.documentElement.clientWidth;
    const scrolls = (element: Element | null): boolean =>
      !!element && element !== document.body && (["auto", "scroll"].includes(getComputedStyle(element).overflowX) || scrolls(element.parentElement));
    const found = [...document.querySelectorAll<HTMLElement>("main button, main a, main input, main select, main p, main h1, main td, main table")]
      .filter((element) => {
        const box = element.getBoundingClientRect();
        return box.width > 1 && box.height > 1 && (box.right > width + 1 || box.left < -1) && !element.closest(".maplibregl-map") && !scrolls(element.parentElement);
      })
      .map((element) => `${element.tagName} "${element.innerText.slice(0, 40)}"`);
    if (document.documentElement.scrollWidth > width) found.push(`the page itself is ${document.documentElement.scrollWidth}px wide`);
    return found;
  });

for (const [account, paths] of PAGES) {
  test(`every page of ${account} fits a phone`, async ({ browser }) => {
    const page = await open(browser, account, PHONE);
    for (const path of paths) {
      await page.goto(path);
      await expect(page.locator("main").first()).toBeVisible();
      await page.waitForLoadState("networkidle");
      expect(await sticksOut(page), path).toEqual([]);
    }
  });
}

test("an admin takes a phone report from the incidents tab, on a phone", async ({ browser }) => {
  const page = await open(browser, "superAdmin", PHONE);
  await page.goto("/admin/incidents");
  await page.getByRole("button", { name: "New phone report" }).click();
  const form = page.getByRole("dialog", { name: "New phone report" });
  await form.getByLabel("Caller's number").fill("02 2345 6789");
  await form.getByText("Police", { exact: true }).click();
  await form.getByLabel("What happened?").fill("Two cars blocking the bridge");
  await form.locator("canvas").click();
  await form.getByRole("button", { name: "Create incident" }).click();
  await expect(form).toBeHidden();

  // The new incident opens by itself, and takes turns with the list.
  await expect(page.getByRole("heading", { name: /Incident #/ })).toBeVisible();
  await page.getByRole("button", { name: "All incidents" }).click();
  await expect(page.getByRole("button", { name: "New phone report" })).toBeVisible();

  const boss = await Api.as("superAdmin");
  for (const { id } of await boss.call<{ id: number }[]>("GET", "/api/incidents/active")) await boss.call("DELETE", `/api/incidents/${id}`);
});
