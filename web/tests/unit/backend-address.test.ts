import { expect, test } from "vitest";
import { cleanUrl } from "@/lib/config/backend";

test.each([
  ["https://api.example.com/", "https://api.example.com"],
  ["https://api.example.com", "https://api.example.com"],
  ["wss://api.example.com//ws", "wss://api.example.com/ws"],
  [" http://localhost:8080// ", "http://localhost:8080"],
  [undefined, ""],
])("%s is used as %s", (configured, used) => {
  expect(cleanUrl(configured)).toBe(used);
});
