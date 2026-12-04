import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { dropWatermarks, isWatermarkLine, positionClass, sameLine, key } from "../js/ocr-pages.js";

const KNOWN = new Set(readFileSync(new URL("../data/ar-words.txt", import.meta.url), "utf8").split("\n").map((w) => w.trim()).filter(Boolean));

const BODY = [
  "الجار أغلق الباب بهدوء وعاد إلى كرسيه. وتذكر وعدا قديما كان قد نسيه وابتسم لنفسه وقال إن الغد يحمل الجديد.",
  "الصياد وضع الكتاب على الطاولة أمامه وابتسم. وسمع صوتا خافتا قادما من الغرفة المجاورة ثم نام ولم يستيقظ إلا على صوت الديك.",
];

test("a link, handle or copyright line is furniture on its own", () => {
  assert.ok(isWatermarkLine("t.me/AdamLibrary"));
  assert.ok(isWatermarkLine("© جميع الحقوق محفوظة"));
  assert.ok(!isWatermarkLine("الجار أغلق الباب بهدوء وعاد إلى كرسيه."));
});

test("a running header at the top of every page is dropped", () => {
  const pages = [0, 1, 2, 3, 4].map(() => ["رواية تجريبية كبيرة", ...BODY].join("\n"));
  const out = dropWatermarks(pages, KNOWN);
  for (const p of out) {
    assert.ok(!p.includes("رواية تجريبية"), p);
    assert.ok(p.includes("الجار أغلق الباب"), p);
  }
});

test("a garbled footer that repeats is dropped", () => {
  const junk = "لا نانا نا نان نان نانا لا لا";
  const pages = [0, 1, 2, 3].map(() => [...BODY, junk].join("\n"));
  const out = dropWatermarks(pages, KNOWN);
  for (const p of out) assert.ok(!p.includes("نانا"), p);
});

test("a repeated real footnote at the bottom is kept", () => {
  const note = "ملاحظة المؤلف عن هذه الطبعة من الكتاب";
  const pages = [0, 1, 2, 3].map(() => [...BODY, note].join("\n"));
  const out = dropWatermarks(pages, KNOWN);
  for (const p of out) assert.ok(p.includes("ملاحظة المؤلف"), p);
});

test("a line that does not repeat survives", () => {
  const pages = [BODY[0], BODY[1]];
  const out = dropWatermarks(pages, KNOWN);
  assert.deepEqual(out, pages);
});

test("same-line matching tolerates OCR wobble", () => {
  assert.ok(sameLine(["لا", "نانا", "نا", "نان"], ["لا", "لآلا", "نانا", "نا", "نان"]));
  assert.ok(!sameLine(["الجار", "أغلق", "الباب"], ["الصياد", "وضع", "الكتاب"]));
});

test("position classes: top, near top, near bottom, bottom, middle", () => {
  assert.equal(positionClass(0, 5), 0);
  assert.equal(positionClass(1, 5), 1);
  assert.equal(positionClass(2, 5), 4);
  assert.equal(positionClass(3, 5), 2);
  assert.equal(positionClass(4, 5), 3);
});

test("key drops diacritics and punctuation", () => {
  assert.equal(key("بِسْمِ اللَّهِ،"), "بسمالله");
});
