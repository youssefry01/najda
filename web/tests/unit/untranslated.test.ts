import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import ts from "typescript";
import { expect, test } from "vitest";

/** Names that are the same in every language, and the last-resort page, which shows both languages itself. */
const NAMES = ["NAJDA", "App Store", "Google Play", "&copy;", "Enter"];
const SKIPPED_FILES = ["global-error.tsx"];
const TEXT_ATTRIBUTES = new Set(["placeholder", "title", "aria-label", "label", "alt"]);

function textsIn(file: string): string[] {
  const source = ts.createSourceFile(file, readFileSync(file, "utf8"), ts.ScriptTarget.Latest, true, ts.ScriptKind.TSX);
  const found: string[] = [];
  const visit = (node: ts.Node) => {
    if (ts.isJsxText(node)) found.push(node.text);
    if (ts.isJsxAttribute(node) && TEXT_ATTRIBUTES.has(node.name.getText()) && node.initializer && ts.isStringLiteral(node.initializer)) {
      found.push(node.initializer.text);
    }
    ts.forEachChild(node, visit);
  };
  visit(source);
  return found.map((text) => text.trim().replace(/\s+/g, " ")).filter((text) => /[A-Za-z]{3,}/.test(text) && !NAMES.includes(text));
}

test("every text on screen comes from the translations", () => {
  const files = ["app", "components"].flatMap((folder) =>
    readdirSync(folder, { recursive: true, encoding: "utf8" }).filter((file) => file.endsWith(".tsx")).map((file) => join(folder, file)));
  const untranslated = files
    .filter((file) => !SKIPPED_FILES.some((skipped) => file.endsWith(skipped)))
    .flatMap((file) => textsIn(file).map((text) => `${file}: ${text}`));
  expect(untranslated).toEqual([]);
});
