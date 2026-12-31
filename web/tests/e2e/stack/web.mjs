/** Builds and starts the web app against the test stack. E2E_SKIP_BUILD=1 reuses the last test build. */
import { spawnSync, spawn } from "node:child_process";
import { resolve } from "node:path";
import { webEnv } from "./env.mjs";
import { createServiceAccount } from "./service-account.mjs";

const cwd = resolve(import.meta.dirname, "../../..");
const next = resolve(cwd, "node_modules/next/dist/bin/next");
const env = { ...process.env, ...webEnv, FIREBASE_PRIVATE_KEY: createServiceAccount().private_key };

if (process.env.E2E_SKIP_BUILD !== "1") {
  const build = spawnSync(process.execPath, [next, "build"], { cwd, env, stdio: "inherit" });
  if (build.status !== 0) process.exit(build.status ?? 1);
}
// Vercel refuses to require() an ES module, which plain Node allows: a package that needs it only breaks once deployed.
const vercelRules = ["--no-experimental-require-module"];
const server = spawn(process.execPath, [...vercelRules, next, "start", "-p", webEnv.PORT], { cwd, env, stdio: "inherit" });
server.on("exit", (code) => process.exit(code ?? 1));
for (const signal of ["SIGINT", "SIGTERM"]) process.on(signal, () => server.kill());
