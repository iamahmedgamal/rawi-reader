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

import { readFileSync } from "node:fs";
import { looksLikeNoise } from "../js/ocr-rules.js";

const KNOWN = new Set(readFileSync(new URL("../data/ar-words.txt", import.meta.url), "utf8").split("\n").map((w) => w.trim()).filter(Boolean));

test("the dictionary ships and is a real word list", () => {
  assert.ok(KNOWN.size >= 10000, `size ${KNOWN.size}`);
  assert.ok(KNOWN.has("هذا") && KNOWN.has("الكتاب"));
});

test("a speckle-field line is noise, real prose is not", () => {
  // the exact garbage line Tesseract produced on a degraded page (measured 2026-12-04)
  assert.equal(looksLikeNoise("لو ساس سوسس سس سي لل ل اه", KNOWN), true);
  assert.equal(looksLikeNoise("الجار أغلق الباب بهدوء وعاد إلى كرسيه. وتذكر وعدا قديما كان قد نسيه وابتسم لنفسه", KNOWN), false);
  // no punctuation but real words: kept
  assert.equal(looksLikeNoise("وقال إن الغد يحمل الجديد", KNOWN), false);
  // punctuation anywhere marks a sentence, whatever the words
  assert.equal(looksLikeNoise("سس ساس سوسس سس سي لل ل اه.", KNOWN), false);
  // too short to judge
  assert.equal(looksLikeNoise("لو ساس سوسس", KNOWN), false);
});

test("pageText drops the noise line when a dictionary is given", () => {
  const lines = [
    line(w("رواية تجريبية كبيرة", 90), w("اختبار", 90), w("نص", 90), w("عربي", 90)),
    line(..."لو ساس سوسس سس سي لل ل اه".split(" ").map((t) => w(t, 70))),
  ];
  const withDict = pageText(lines, KNOWN);
  assert.ok(!withDict.includes("سوسس"), withDict);
  assert.ok(withDict.includes("رواية"), withDict);
  assert.equal(pageText(lines), withDict + "\nلو ساس سوسس سس سي لل ل اه");
});
