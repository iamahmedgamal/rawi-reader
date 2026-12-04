import { test } from "node:test";
import assert from "node:assert/strict";
import { cleanLines, isPageLine, pageText, NOISE_CONF } from "../js/ocr-rules.js";

const w = (text, confidence = 90) => ({ text, confidence });
const line = (...words) => ({ words });

test("words under the noise floor go", () => {
  const out = cleanLines([line(w("البيت", 90), w(".", 10), w("كبير", 80))]);
  assert.deepEqual(out, ["البيت كبير"]);
  assert.equal(NOISE_CONF, 25);
});

test("short unsure lines are dropped, short confident ones stay", () => {
  assert.deepEqual(cleanLines([line(w("نعم", 40), w("قال", 45))]), []);
  assert.deepEqual(cleanLines([line(w("نعم", 80), w("قال", 70))]), ["نعم قال"]);
});

test("long lines survive low average confidence", () => {
  const out = cleanLines([line(w("أ", 30), w("ب", 30), w("ج", 30))]);
  assert.deepEqual(out, ["أ ب ج"]);
});

test("page numbers are recognised", () => {
  assert.ok(isPageLine("12"));
  assert.ok(isPageLine("٤٨"));
  assert.ok(isPageLine("صفحة 7"));
  assert.ok(isPageLine("- 15 -"));
  assert.ok(!isPageLine("قال الرجل 12 مرة"));
});

test("pageText drops noise and page numbers", () => {
  const lines = [
    line(w("الجار أغلق الباب", 90), w("بهدوء", 88)),
    line(w("7", 95)),
    line(w("×", 12)),
    line(w("وعاد إلى كرسيه", 91), w("وتذكر", 87), w("وعدا", 85)),
  ];
  assert.equal(pageText(lines), "الجار أغلق الباب بهدوء\nوعاد إلى كرسيه وتذكر وعدا");
});
