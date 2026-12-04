import { test } from "node:test";
import assert from "node:assert/strict";
import { PDFDocument, StandardFonts } from "../vendor/pdf-lib.esm.js";
import { extractText, fixArabic, reverseLine } from "../js/pdf-text.js";

async function makePdf(lines) {
  const doc = await PDFDocument.create();
  const page = doc.addPage();
  const font = await doc.embedFont(StandardFonts.Helvetica);
  lines.forEach((t, i) => page.drawText(t, { x: 50, y: 700 - 20 * i, size: 12, font }));
  return doc.save();
}

test("extracts the text layer", async () => {
  const text = await extractText(await makePdf(["hello world", "second line here"]));
  assert.ok(text.includes("hello world"), text);
  assert.ok(text.includes("second line here"), text);
});

test("empty text layer comes back empty", async () => {
  const doc = await PDFDocument.create();
  doc.addPage();
  const text = await extractText(await doc.save());
  assert.equal(text.trim(), "");
});

test("latin text passes through the arabic fix untouched", () => {
  assert.equal(fixArabic("hello world 42"), "hello world 42");
});

test("visual-order presentation forms are reversed to logical order", () => {
  // "قال" in isolated/initial presentation forms, stored visually (reversed)
  const visual = "ﻝﺎﻗ";
  assert.equal(reverseLine(visual), "ﻗﺎﻝ");
  assert.equal(reverseLine("hello world"), "hello world"); // mostly Latin: untouched
});

test("mixed line keeps its latin run readable", () => {
  // visual-order Arabic around a latin run; the run must come back forward
  const out = reverseLine("ﻝﺎﻗ abc123 ﻪﻧإ");
  assert.ok(out.includes("abc123"), out);
});
