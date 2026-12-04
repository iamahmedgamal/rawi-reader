// PDF text-layer extraction on PDF.js (Apache-2.0, vendored legacy build), for the browser.
// Mirrors what the app does in tools/PdfTools.kt + extract/ArabicFix.kt: text out, visual-order
// Arabic (presentation forms) repaired. PDF.js renders but cannot SAVE, so password-locked PDFs
// can be READ here with a password but not re-saved unlocked; unlock stays pdf-lib's job.

import * as pdfjs from "../vendor/pdf.min.mjs";

pdfjs.GlobalWorkerOptions.workerSrc = new URL("../vendor/pdf.worker.min.mjs", import.meta.url).href;

const ARABIC = /[؀-ۿݐ-ݿﭐ-﷿ﹰ-﻿]/;

function arabicRatio(line) {
  if (line.length === 0) return 0;
  let n = 0;
  for (const c of line) if (ARABIC.test(c)) n++;
  return n / line.length;
}

const hasPresentationForms = (s) => /[ﭐ-﷿ﹰ-﻿]/.test(s);

const LTR_RUN = /[A-Za-z0-9][A-Za-z0-9.,:/%-]*/g;

/** Port of ArabicFix.reverseLine: flip a visual-order Arabic line, keeping Latin runs readable. */
export function reverseLine(line) {
  if (arabicRatio(line) < 0.5) return line;
  const rev = [...line].reverse().join("");
  return rev.replace(LTR_RUN, (m) => [...m].reverse().join(""));
}

/** Port of ArabicFix.fix: NFKC-normalize, drop tashkeel, reverse visual-order lines. */
export function fixArabic(raw) {
  const norm = raw.normalize("NFKC").replace(/[ـ\u064B-\u065F\u0670]/g, "");
  if (!hasPresentationForms(raw)) return norm;
  return norm.split("\n").map(reverseLine).join("\n");
}

/**
 * Renders up to [maxPages] pages to canvases (browser only: PDF.js needs a real canvas).
 * This is the path for scanned PDFs that have no text layer: canvas -> OCR.
 */
export async function renderPages(bytes, maxPages = 10, scale = 2) {
  const doc = await pdfjs.getDocument({ data: bytes }).promise;
  try {
    const out = [];
    for (let p = 1; p <= Math.min(doc.numPages, maxPages); p++) {
      const page = await doc.getPage(p);
      const vp = page.getViewport({ scale });
      const canvas = document.createElement("canvas");
      canvas.width = Math.floor(vp.width);
      canvas.height = Math.floor(vp.height);
      await page.render({ canvasContext: canvas.getContext("2d"), viewport: vp }).promise;
      out.push(canvas);
    }
    return out;
  } finally {
    doc.destroy();
  }
}

/** The whole text layer of a PDF. [password] opens user-password files (read only, see header). */
export async function extractText(bytes, password = "") {
  const doc = await pdfjs.getDocument({ data: bytes, password }).promise;
  try {
    const out = [];
    for (let p = 1; p <= doc.numPages; p++) {
      const page = await doc.getPage(p);
      const content = await page.getTextContent();
      const lines = [];
      let line = "";
      for (const item of content.items) {
        line += item.str;
        if (item.hasEOL) { lines.push(line); line = ""; }
      }
      if (line !== "") lines.push(line);
      out.push(lines.join("\n"));
    }
    return fixArabic(out.join("\n\n"));
  } finally {
    doc.destroy();
  }
}
