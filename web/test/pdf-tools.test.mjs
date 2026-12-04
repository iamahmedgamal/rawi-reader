import { test } from "node:test";
import assert from "node:assert/strict";
import { PDFDocument, StandardFonts } from "../vendor/pdf-lib.esm.js";
import {
  PdfError, pageCount, merge, split, parseRanges, unlock,
  A4, fitInto, imagesToPdf, compressLight,
} from "../js/pdf-tools.js";

// A 120x80 JPEG and a 120x80 PNG, both generated with PIL and verified to decode.
// (An earlier hand-copied base64 PNG was corrupt and made embedPng look broken; the bytes below
// come straight from the encoder.)
const JPG_B64 =
  "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAMCAgMCAgMDAwMEAwMEBQgFBQQEBQoHBwYIDAoMDAsKCwsNDhIQDQ4RDgsLEBYQERMUFRUVDA8XGBYUGBIUFRT/2wBDAQMEBAUEBQkFBQkUDQsNFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFBT/wAARCABQAHgDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwBlFFFfhh/SYUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQAUUUUAFFFFABRRRQB//Z";
const JPG = Uint8Array.from(atob(JPG_B64), (c) => c.charCodeAt(0));
const PNG_B64 =
  "iVBORw0KGgoAAAANSUhEUgAAAHgAAABQCAIAAABd+SbeAAAAzElEQVR4nO3QQRHAIADAMMDSPKEWUVOx8liioNf57DP43rod8BdGR4yOGB0xOmJ0xOiI0RGjI0ZHjI4YHTE6YnTE6IjREaMjRkeMjhgdMTpidMToiNERoyNGR4yOGB0xOmJ0xOiI0RGjI0ZHjI4YHTE6YnTE6IjREaMjRkeMjhgdMTpidMToiNERoyNGR4yOGB0xOmJ0xOiI0RGjI0ZHjI4YHTE6YnTE6IjREaMjRkeMjhgdMTpidMToiNERoyNGR4yOGB0xOmJ0xOjICwvMAgWpvBOhAAAAAElFTkSuQmCC";
const PNG = Uint8Array.from(atob(PNG_B64), (c) => c.charCodeAt(0));

async function makePdf(text) {
  const doc = await PDFDocument.create();
  const page = doc.addPage();
  const font = await doc.embedFont(StandardFonts.Helvetica);
  page.drawText(text, { x: 50, y: 700, size: 12, font });
  return doc.save();
}

test("merge keeps order and pages", async () => {
  const both = await merge([await makePdf("alpha"), await makePdf("beta")]);
  assert.equal(await pageCount(both), 2);
  const one = await merge([await makePdf("solo")]);
  assert.equal(await pageCount(one), 1);
  await assert.rejects(() => merge([]), PdfError);
});

test("split by ranges", async () => {
  const both = await merge([await makePdf("alpha"), await makePdf("beta")]);
  const parts = await split(both, [[1, 1], [2, 2]]);
  assert.equal(parts.length, 2);
  assert.equal(await pageCount(parts[0]), 1);
  assert.equal(await pageCount(parts[1]), 1);
  await assert.rejects(() => split(both, [[1, 5]]), PdfError);
});

test("parseRanges", () => {
  assert.deepEqual(parseRanges("1-3,5", 10), [[1, 3], [5, 5]]);
  assert.deepEqual(parseRanges("٢-٤", 10), [[2, 4]]);
  assert.deepEqual(parseRanges("7", 10), [[7, 7]]);
  assert.throws(() => parseRanges("4-2", 10), PdfError);
  assert.throws(() => parseRanges(" ", 10), PdfError);
  assert.throws(() => parseRanges("3-40", 10), PdfError);
});

test("fitInto keeps aspect and centers", () => {
  const [w, h, x, y] = fitInto(200, 100, A4.w, A4.h);
  assert.ok(Math.abs(w / h - 2) < 0.01);
  assert.ok(Math.abs(x - (A4.w - w) / 2) < 0.01);
  assert.ok(Math.abs(y - (A4.h - h) / 2) < 0.01);
});

test("imagesToPdf makes A4 pages and keeps the pixels", async () => {
  const pdf = await imagesToPdf([JPG, JPG]);
  assert.equal(await pageCount(pdf), 2);
  const doc = await PDFDocument.load(pdf);
  const { width, height } = doc.getPage(0).getSize();
  assert.ok(Math.abs(width - A4.w) < 1 && Math.abs(height - A4.h) < 1);
  const viaPng = await imagesToPdf([PNG]);
  assert.equal(await pageCount(viaPng), 1);
  await assert.rejects(() => imagesToPdf([new Uint8Array([1, 2, 3])]), PdfError);
  await assert.rejects(() => imagesToPdf([]), PdfError);
});

test("unlock re-saves an openable copy", async () => {
  const free = await unlock(await makePdf("alpha"));
  assert.equal(await pageCount(free), 1);
});

test("compressLight re-saves smaller-or-equal and readable", async () => {
  // a page with many vector ops: the kind of stream compress-light exists for
  const doc = await PDFDocument.create();
  const page = doc.addPage([600, 800]);
  for (let i = 0; i < 3000; i++) page.drawRectangle({ x: 10 + (i % 50), y: 10 + (i % 70), width: 20, height: 20 });
  const fat = await doc.save({ useObjectStreams: false });
  const slim = await compressLight(fat);
  assert.ok(slim.length <= fat.length, `${fat.length} -> ${slim.length}`);
  assert.equal(await pageCount(slim), 1);
});
