import { expect, test } from "vitest";
import ar from "@/messages/ar.json";
import en from "@/messages/en.json";

type Messages = { [key: string]: string | Messages };

const flatten = (messages: Messages, prefix = ""): [string, string][] =>
  Object.entries(messages).flatMap(([key, value]) =>
    typeof value === "string" ? [[prefix + key, value]] : flatten(value, `${prefix}${key}.`),
  );

const placeholders = (text: string) => [...new Set([...text.matchAll(/\{(\w+)\s*[,}]/g)].map((match) => match[1]))].sort();

const english = new Map(flatten(en as Messages));
const arabic = new Map(flatten(ar as Messages));

test("English and Arabic have exactly the same texts", () => {
  expect([...arabic.keys()].sort()).toEqual([...english.keys()].sort());
});

test("no text is empty", () => {
  expect([...english, ...arabic].filter(([, text]) => !text.trim())).toEqual([]);
});

test("every text uses the same placeholders in both languages", () => {
  const different = [...english].filter(([key, text]) =>
    placeholders(text).join() !== placeholders(arabic.get(key) ?? "").join());
  expect(different.map(([key]) => key)).toEqual([]);
});
