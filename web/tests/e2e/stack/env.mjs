/**
 * The end-to-end stack: its own ports, its own database, a local Firebase. Every value the app reads is set here
 * explicitly, so nobody's real `.env` files, accounts or data can ever be used by a test.
 */
export const PORTS = { firebase: 9099, backend: 8090, web: 3100 };

export const URLS = {
  firebase: `http://127.0.0.1:${PORTS.firebase}`,
  backend: `http://localhost:${PORTS.backend}`,
  web: `http://localhost:${PORTS.web}`,
};

/** `demo-` projects never leave the machine: the Firebase tools refuse to contact the real service for them. */
export const FIREBASE_PROJECT = "demo-najda";

export const DATABASE = {
  host: process.env.E2E_DB_HOST ?? "127.0.0.1",
  port: Number(process.env.E2E_DB_PORT ?? 5433),
  name: "najda_e2e",
  user: process.env.E2E_DB_USER ?? "postgres",
  password: process.env.E2E_DB_PASSWORD ?? "postgres",
};

const notUsed = "not-used-in-tests";

export const backendEnv = (serviceAccountPath) => ({
  SPRING_PROFILES_ACTIVE: "prod",
  SERVER_PORT: String(PORTS.backend),
  SPRING_DATASOURCE_URL: `jdbc:postgresql://${DATABASE.host}:${DATABASE.port}/${DATABASE.name}`,
  SPRING_DATASOURCE_USERNAME: DATABASE.user,
  SPRING_DATASOURCE_PASSWORD: DATABASE.password,
  CORS_ALLOWED_ORIGINS: URLS.web,
  WEB_BASE_URL: URLS.web,
  FIREBASE_SERVICE_ACCOUNT_PATH: serviceAccountPath,
  FIREBASE_AUTH_EMULATOR_HOST: `127.0.0.1:${PORTS.firebase}`,
  GOOGLE_CLOUD_PROJECT: FIREBASE_PROJECT,
  TEXT_ENCRYPTION_KEY: Buffer.alloc(32, 7).toString("base64"),
  OTP_HMAC_SECRET: "e2e-only-secret-e2e-only-secret-e2e",
  DEVICE_KEY_MASTER: "e2e-only-device-key-e2e-only-device-key",
  SUPER_ADMIN_FIREBASE_UID: "",
  SUPER_ADMIN_EMAIL: "",
  BREVO_API_KEY: notUsed,
  MAIL_FROM_EMAIL: "noreply@example.com",
  SUPABASE_URL: "http://127.0.0.1:1",
  SUPABASE_SERVICE_ROLE_KEY: notUsed,
  SUPABASE_STORAGE_BUCKET: "test",
  OPENROUTER_API_KEY: notUsed,
  OPENROUTER_MODEL: notUsed,
  AI_ENABLED: "false",
  AI_TRIAGE_ENABLED: "false",
  AI_MEDIA_ENABLED: "false",
  PUSH_ENABLED: "false",
  FACILITY_SEED_ENABLED: "false",
  KYC_REQUIRED: "false",
  APP_RELEASE_REPOSITORY: "example/example",
});

export const webEnv = {
  PORT: String(PORTS.web),
  NEXT_PUBLIC_API_BASE_URL: URLS.backend,
  NEXT_PUBLIC_WS_URL: `${URLS.backend.replace("http", "ws")}/ws`,
  NEXT_PUBLIC_FIREBASE_API_KEY: "e2e",
  NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN: "localhost",
  NEXT_PUBLIC_FIREBASE_PROJECT_ID: FIREBASE_PROJECT,
  NEXT_PUBLIC_FIREBASE_MESSAGING_SENDER_ID: "0",
  NEXT_PUBLIC_FIREBASE_APP_ID: "e2e",
  NEXT_PUBLIC_FIREBASE_VAPID_KEY: "",
  NEXT_PUBLIC_FIREBASE_AUTH_EMULATOR_URL: URLS.firebase,
  NEXT_PUBLIC_EMAILJS_SERVICE_ID: "",
  NEXT_PUBLIC_EMAILJS_TEMPLATE_ID: "",
  NEXT_PUBLIC_EMAILJS_PUBLIC_KEY: "",
  FIREBASE_AUTH_EMULATOR_HOST: `127.0.0.1:${PORTS.firebase}`,
  FIREBASE_CLIENT_EMAIL: `e2e@${FIREBASE_PROJECT}.iam.gserviceaccount.com`,
};
