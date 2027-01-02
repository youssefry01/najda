import { expect, test } from "@playwright/test";
import { open } from "./stack/browser";
import { Api } from "./stack/client";
import { URLS } from "./stack/env.mjs";

/** The "Learn first aid" section: managed by admins in one tab, open to everyone, signed in or not. */

interface Section { version: number; content: { videos: object[]; partners: object[] } }

test("an admin adds a centre and everyone sees it, until it is hidden", async ({ browser, page }) => {
  const admin = await Api.as("superAdmin");
  const before = await admin.call<Section>("GET", "/api/first-aid/all");

  try {
    const editor = await open(browser, "superAdmin");
    await editor.goto("/admin/first-aid");
    await editor.getByRole("button", { name: "Add a centre" }).click();
    const centre = editor.getByRole("listitem").filter({ hasText: "New centre" });
    for (const [group, text] of [["Name", "Lifeline Training"], ["City", "Giza"], ["About the courses", "Basic first aid, one day."], ["Offer for NAJDA users (optional)", "15% off with code NAJDA15"]]) {
      const fields = editor.getByRole("group", { name: group, exact: true }).getByRole("textbox");
      await fields.nth(0).fill(text);
      await fields.nth(1).fill(text);
    }
    await expect(editor.getByRole("button", { name: "Save", exact: true })).toBeDisabled(); // no way to reach the centre yet
    await editor.getByLabel("Website", { exact: true }).fill("https://lifeline.example");
    await editor.getByLabel("Last day of the offer (optional)").fill("2099-12-31");
    await editor.getByRole("button", { name: "Save", exact: true }).click();
    await expect(editor.getByText("Unsaved changes")).toBeHidden();
    await expect(centre).toHaveCount(0);

    // A visitor without an account.
    await page.goto("/first-aid");
    await expect(page.getByRole("heading", { name: "Lifeline Training" })).toBeVisible();
    await expect(page.getByText("15% off with code NAJDA15")).toBeVisible();
    await expect(page.getByRole("link", { name: "Website" })).toHaveAttribute("href", "https://lifeline.example");
    await expect(page.getByRole("button", { name: /^Play: / })).toHaveCount(3);

    await editor.getByRole("button", { name: "Hide from the page" }).last().click();
    await editor.getByRole("button", { name: "Save", exact: true }).click();
    await expect(editor.getByText("Unsaved changes")).toBeHidden();
    await page.reload();
    await expect(page.getByRole("button", { name: /^Play: / })).toHaveCount(3);
    await expect(page.getByText("Lifeline Training")).toHaveCount(0);
  } finally {
    const now = await admin.call<Section>("GET", "/api/first-aid/all");
    await admin.call("PUT", "/api/first-aid", { baseVersion: now.version, content: before.content });
  }
});

test("only admins may open or change the editor's version", async () => {
  expect((await fetch(`${URLS.backend}/api/first-aid`)).status).toBe(200);
  expect((await fetch(`${URLS.backend}/api/first-aid/all`)).ok).toBe(false);
  const citizen = await Api.as("citizen");
  expect((await citizen.send("GET", "/api/first-aid/all")).status()).toBe(403);
  expect((await citizen.send("PUT", "/api/first-aid", { baseVersion: 1, content: { videos: [], partners: [] } })).status()).toBe(403);
});
