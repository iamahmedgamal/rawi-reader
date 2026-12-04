// The app's OCR cleanup rules, ported for the browser (extract/Ocr.kt: NOISE_CONF, LINE_CONF).
// Tesseract.js returns lines with word confidences; these decide what is real prose and what is
// a speck of dust, a stamp or a flourish.
// Keep in lockstep with the Kotlin constants; web/test/ocr-rules.test.mjs pins the behaviour.

export const NOISE_CONF = 25;
export const LINE_CONF = 50;

const PAGE_LINE = /^[-–—\s]*(صفحة|ص|Page|page)?\s*[\d٠-٩]+(\s*(من|of|\/)\s*[\d٠-٩]+)?[-–—\s]*$/;

/** Drops words below the noise floor, then lines that are too short and unsure to be prose. */
export function cleanLines(lines) {
  const kept = [];
  for (const line of lines) {
    const words = (line.words || []).filter((w) => {
      const c = Number(w.confidence ?? 100);
      return String(w.text ?? "").trim() !== "" && !(c > 0 && c <= NOISE_CONF);
    });
    if (words.length === 0) continue;
    const avg = words.reduce((s, w) => s + Number(w.confidence ?? 100), 0) / words.length;
    if (words.length > 2 || avg >= LINE_CONF) kept.push(words.map((w) => String(w.text).trim()).join(" "));
  }
  return kept;
}

/** True for a bare page number, with or without the word "page" and in either digit kind. */
export function isPageLine(line) {
  return PAGE_LINE.test(line.trim());
}

/** Same normalization the app keys its dictionary by (ArabicFix.normalize + letters only). */
export function normalizeWord(w) {
  return String(w)
    .normalize("NFKC")
    .replace(/\u0640/g, "")
    .replace(/[\u064B-\u065F\u0670]/g, "")
    .replace(/[^\p{L}\p{N}]/gu, "");
}

const PUNCT = /[.،؟!:؛«»"'()\-]/;

/**
 * The app's watermark test, adapted for a single page: a line with no sentence punctuation, at
 * least four words, and mostly words the language does not contain is a speckle field read as
 * text ("لو ساس سوسس سس سي لل ل اه"), not prose. Real sentences carry punctuation or known words.
 */
export function looksLikeNoise(line, known) {
  if (!known || known.size === 0) return false;
  const toks = line.split(/\s+/).map(normalizeWord).filter((t) => t !== "");
  if (toks.length < 4) return false;
  if (PUNCT.test(line)) return false;
  const knownCount = toks.filter((t) => known.has(t)).length;
  const distinctKnown = new Set(toks.filter((t) => t.length >= 3 && known.has(t))).size;
  return knownCount * 2 < toks.length || distinctKnown < 3;
}

/** One page as a list of clean lines: noise words, page numbers and noise lines removed. */
export function pageLines(lines, known = null) {
  return cleanLines(lines)
    .filter((l) => !isPageLine(l))
    .filter((l) => !looksLikeNoise(l, known))
    .map((l) => l.replace(/\s+/g, " ").trim())
    .filter((l) => l !== "");
}

/** Full pass for one image: clean, drop page numbers and noise lines, normalize spacing. */
export function pageText(lines, known = null) {
  return pageLines(lines, known).join("\n");
}
