import { generateKeyPairSync } from "node:crypto";
import { FIREBASE_PROJECT } from "./env.mjs";

/** A well-formed key nobody knows and no service accepts: the Firebase SDKs insist on having one. */
export function createServiceAccount() {
  const { privateKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
    publicKeyEncoding: { type: "spki", format: "pem" },
  });
  return {
    type: "service_account",
    project_id: FIREBASE_PROJECT,
    private_key_id: "e2e",
    private_key: privateKey,
    client_email: `e2e@${FIREBASE_PROJECT}.iam.gserviceaccount.com`,
    client_id: "0",
    token_uri: "https://oauth2.googleapis.com/token",
  };
}
