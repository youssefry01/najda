import { defineConfig } from "@playwright/test";
import { FIREBASE_PROJECT, URLS } from "./tests/e2e/stack/env.mjs";

const firebaseTools = process.env.E2E_FIREBASE_TOOLS ?? "npx --yes firebase-tools@15";

/** The whole system, for real: browser -> web app -> backend -> PostgreSQL. See README, "Tests". */
export default defineConfig({
  testDir: "tests/e2e",
  globalSetup: "./tests/e2e/setup.ts",
  // One database and a handful of accounts on shift: the tests share them, so they take turns.
  workers: 1,
  timeout: 60_000,
  expect: { timeout: 10_000 },
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: URLS.web,
    channel: "chrome",
    viewport: { width: 1440, height: 900 },
    locale: "en-US",
    timezoneId: "Africa/Cairo",
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  webServer: [
    {
      command: `${firebaseTools} emulators:start --only auth --project ${FIREBASE_PROJECT} --config tests/e2e/stack/firebase.json`,
      url: URLS.firebase,
      timeout: 120_000,
      reuseExistingServer: !process.env.CI,
    },
    {
      command: "node tests/e2e/stack/backend.mjs",
      url: `${URLS.backend}/api/health`,
      timeout: 120_000,
      reuseExistingServer: !process.env.CI,
    },
    {
      command: "node tests/e2e/stack/web.mjs",
      url: `${URLS.web}/login`,
      timeout: 300_000,
      reuseExistingServer: !process.env.CI,
    },
  ],
});
