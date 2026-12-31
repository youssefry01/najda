/** Empties the test database and starts the packaged backend on it. Build it first: `cd backend && ./mvnw package`. */
import { spawn } from "node:child_process";
import { mkdtempSync, readdirSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, resolve } from "node:path";
import pg from "pg";
import { DATABASE, backendEnv } from "./env.mjs";
import { createServiceAccount } from "./service-account.mjs";

if (!DATABASE.name.endsWith("_e2e")) throw new Error("Refusing to empty a database that is not a test database");

const admin = new pg.Client({ ...DATABASE, database: "postgres" });
await admin.connect();
await admin.query(`DROP DATABASE IF EXISTS ${DATABASE.name} WITH (FORCE)`);
await admin.query(`CREATE DATABASE ${DATABASE.name}`);
await admin.end();

const target = resolve(import.meta.dirname, "../../../../backend/target");
const jar = readdirSync(target).find((file) => file.endsWith(".jar"));
if (!jar) throw new Error("backend/target has no jar: run ./mvnw package -DskipTests in backend first");

// Started from an empty folder: the backend reads a `.env` file from wherever it runs.
const folder = mkdtempSync(join(tmpdir(), "najda-e2e-"));
const serviceAccountPath = join(folder, "service-account.json");
writeFileSync(serviceAccountPath, JSON.stringify(createServiceAccount()));

const { PATH, SystemRoot, TEMP, TMP, JAVA_HOME, HOME } = process.env;
const backend = spawn("java", ["-Xmx384m", "-jar", join(target, jar)], {
  cwd: folder,
  env: { PATH, SystemRoot, TEMP, TMP, JAVA_HOME, HOME, ...backendEnv(serviceAccountPath) },
  stdio: "inherit",
});
backend.on("exit", (code) => process.exit(code ?? 1));
for (const signal of ["SIGINT", "SIGTERM"]) process.on(signal, () => backend.kill());
