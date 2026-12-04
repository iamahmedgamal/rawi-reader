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

/** Full pass for one image: clean, drop page numbers, normalize spacing. */
export function pageText(lines) {
  return cleanLines(lines)
    .filter((l) => !isPageLine(l))
    .map((l) => l.replace(/\s+/g, " ").trim())
    .filter((l) => l !== "")
    .join("\n");
}
