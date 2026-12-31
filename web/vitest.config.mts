import react from "@vitejs/plugin-react";
import { fileURLToPath } from "node:url";
import { defineConfig } from "vitest/config";

export default defineConfig({
  plugins: [react()],
  resolve: { alias: { "@": fileURLToPath(new URL(".", import.meta.url)) } },
  test: {
    environment: "jsdom",
    setupFiles: ["./tests/setup.ts"],
    include: ["tests/unit/**/*.test.{ts,tsx}"],
    restoreMocks: true,
    env: {
      TZ: "Africa/Cairo",
      NEXT_PUBLIC_API_BASE_URL: "http://api.test",
      NEXT_PUBLIC_WS_URL: "ws://api.test/ws",
    },
  },
});
