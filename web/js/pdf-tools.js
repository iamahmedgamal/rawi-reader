// In-browser PDF tools on pdf-lib (Apache-2.0, vendored at web/vendor/pdf-lib.esm.js).
// A port of the app's tools/PdfTools.kt: bytes in, bytes out, no uploads.
// Not a port: text-layer extraction and user-password unlock need PDF.js; tracked in web/README.md.

import { PDFDocument } from "../vendor/pdf-lib.esm.js";

export class PdfError extends Error {}

async function open(bytes, ignoreEncryption = false) {
  try {
    return await PDFDocument.load(bytes, { ignoreEncryption });
  } catch (e) {
    throw new PdfError("cannot open this PDF");
  }
}

export async function pageCount(pdf) {
  // owner-restricted files still open here: the count is for the split dialog, not a promise to save
  const doc = await open(pdf, true);
  return doc.getPageCount();
}

/** One PDF out of many, in the order given. */
export async function merge(pdfs) {
  if (pdfs.length === 0) throw new PdfError("nothing to merge");
  const target = await PDFDocument.create();
  for (const bytes of pdfs) {
    const src = await open(bytes);
    const pages = await target.copyPages(src, src.getPageIndices());
    for (const p of pages) target.addPage(p);
  }
  return target.save();
}

/** "1-3, 5, 8-9" (either digit kind) into 1-based inclusive ranges, checked against max. */
export function parseRanges(s, max) {
  const western = [...s].map((c) => {
    const i = "٠١٢٣٤٥٦٧٨٩".indexOf(c);
    if (i >= 0) return String(i);
    const j = "۰۱۲۳۴۵۶۷۸۹".indexOf(c);
    return j >= 0 ? String(j) : c;
  }).join("");
  const out = [];
  for (const tok of western.split(/[,،]/)) {
    const t = tok.trim();
    if (t === "") continue;
    const dash = t.indexOf("-");
    let a, b;
    if (dash < 0) { a = b = parseInt(t, 10); }
    else { a = parseInt(t.slice(0, dash), 10); b = parseInt(t.slice(dash + 1), 10); }
    if (!Number.isInteger(a) || !Number.isInteger(b)) throw new PdfError("bad pages: " + t);
    if (a < 1 || b > max || a > b) throw new PdfError(`range ${t} is outside 1..${max}`);
    out.push([a, b]);
  }
  if (out.length === 0) throw new PdfError("no pages given");
  return out;
}

/** Pulls page ranges out, one new PDF per range. Pages are 1-based, ranges inclusive. */
export async function split(pdf, ranges) {
  const src = await open(pdf, true);
  const n = src.getPageCount();
  const out = [];
  for (const [a, b] of ranges) {
    if (a < 1 || b > n || a > b) throw new PdfError(`range ${a}-${b} is outside this PDF's ${n} pages`);
    const part = await PDFDocument.create();
    const pages = await part.copyPages(src, Array.from({ length: b - a + 1 }, (_, i) => a - 1 + i));
    for (const p of pages) part.addPage(p);
    out.push(await part.save());
  }
  return out;
}

/**
 * Removes the lock from an owner-restricted PDF (the common case: opens fine, printing/copying
 * barred). A PDF with a real user password cannot be opened by pdf-lib; PDF.js is the plan.
 */
export async function unlock(pdf) {
  const doc = await open(pdf, true);
  return doc.save();
}

/** A4 in points. */
export const A4 = { w: 595.28, h: 841.89 };

/** Scale w x h to fit inside maxW x maxH, keeping the aspect ratio. Returns [w, h, x, y] centered. */
export function fitInto(w, h, maxW, maxH) {
  const s = Math.min(maxW / w, maxH / h);
  const nw = w * s, nh = h * s;
  return [nw, nh, (maxW - nw) / 2, (maxH - nh) / 2];
}

const isJpeg = (b) => b[0] === 0xff && b[1] === 0xd8;
const isPng = (b) => b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47;

/** One A4 page per image (JPEG or PNG, embedded losslessly), centered and scaled to fit. */
export async function imagesToPdf(images) {
  if (images.length === 0) throw new PdfError("no images given");
  const doc = await PDFDocument.create();
  for (let i = 0; i < images.length; i++) {
    const bytes = images[i];
    let img;
    try {
      img = isJpeg(bytes) ? await doc.embedJpg(bytes)
        : isPng(bytes) ? await doc.embedPng(bytes)
        : (() => { throw new PdfError(`image ${i + 1} cannot be read`); })();
    } catch (e) {
      throw e instanceof PdfError ? e : new PdfError(`image ${i + 1} cannot be read`);
    }
    const page = doc.addPage([A4.w, A4.h]);
    const [w, h, x, y] = fitInto(img.width, img.height, A4.w, A4.h);
    page.drawImage(img, { x, y, width: w, height: h });
  }
  return doc.save();
}

/**
 * Light compression, no quality loss: re-saves with object streams and drops title/metadata.
 * Images are not re-encoded, so a PDF that is mostly pictures barely shrinks; the page says so.
 */
export async function compressLight(pdf) {
  const doc = await open(pdf);
  doc.setTitle(""); doc.setAuthor(""); doc.setSubject("");
  doc.setKeywords([]); doc.setProducer(""); doc.setCreator("");
  return doc.save({ useObjectStreams: true });
}
