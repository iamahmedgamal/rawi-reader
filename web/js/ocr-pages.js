// Running headers, footers and watermarks across pages, ported from extract/PageFlow.kt
// (dropWatermarks + its helpers). Pure: strings in, strings out, so node tests cover it.
// This is what a single page cannot see: a line that repeats is page furniture, unless it is real
// prose that happens to repeat (a fixed footnote, a refrain) - that one is rescued by the dictionary.

import { normalizeWord } from "./ocr-rules.js";

export const EDGE_MAX = 80;

const LINK = /(t\.me\/|telegram|https?:\/\/|www\.|wa\.me\/|bit\.ly\/|instagram\.com|facebook\.com|twitter\.com|x\.com\/|youtube\.com|@[A-Za-z0-9_.]{3,})/i;
const COPY = /(©|®|™|copyright|all rights reserved|جميع الحقوق|حقوق النشر|حقوق الطبع)/i;

/** The same key the app uses: letters and digits only, diacritics dropped. */
export function key(line) {
  return normalizeWord(line).toLowerCase();
}

/** A line that is furniture on its own, without needing to repeat: a link, a handle, a copyright mark. */
export function isWatermarkLine(line) {
  const t = line.trim();
  if (t === "" || t.length > EDGE_MAX) return false;
  return LINK.test(t) || COPY.test(t);
}

export function lineTokens(line) {
  return line.split(/\s+/).map(key).filter((t) => t !== "");
}

/** Two short lines are the same line seen twice, allowing OCR wobble. */
export function sameLine(a, b) {
  if (a.length === 0 || b.length === 0) return false;
  const sa = new Set(a), sb = new Set(b);
  if (Math.abs(sa.size - sb.size) > 2) return false;
  const shared = [...sa].filter((t) => sb.has(t)).length;
  const union = sa.size + sb.size - shared;
  if (union > 12) return false;
  return union > 0 && shared >= 2 && shared / union >= 0.45;
}

/** Where a line sits on its page: a running footer keeps its place, real prose moves around. */
export function positionClass(index, count) {
  if (index === 0) return 0;
  if (index >= count - 1) return 3;
  if (index === 1) return 1;
  if (index >= count - 2) return 2;
  return 4;
}

/**
 * Drops running headers, footers and watermarks from a batch of pages.
 * A short line recurring on at least 3 pages (or 40% of a longer batch) is furniture, except a
 * bottom/middle line that reads as real prose: 3+ distinct known words of 3+ letters and at least
 * half its words known. The top edge never rescues - a repeated top line is a running header.
 */
export function dropWatermarks(pages, known = new Set()) {
  if (pages.length === 0) return pages;
  const lines = pages.map((pg) => pg.split("\n").map((l) => l.trim()).filter((l) => l !== ""));
  const need = Math.max(3, Math.floor((pages.length * 2 + 4) / 5));

  const clusters = [];
  const perPage = [];
  lines.forEach((ls, pi) => {
    const row = [];
    ls.forEach((l, li) => {
      const toks = l.length <= EDGE_MAX ? lineTokens(l) : [];
      if (toks.length === 0) { row.push(null); return; }
      const where = positionClass(li, ls.length);
      let hit = clusters.find((c) => c.where === where && c.readings.some((r) => sameLine(r, toks)));
      if (!hit) { hit = { where, readings: [], pagesSeen: new Set() }; clusters.push(hit); }
      if (hit.readings.length < 12) hit.readings.push(toks);
      hit.pagesSeen.add(pi);
      row.push(hit);
    });
    perPage.push(row);
  });

  const rescued = (c) => c.where >= 2 && known.size > 0 && c.readings.some((toks) => {
    const real = toks.filter((t) => t.length >= 3 && known.has(t));
    return new Set(real).size >= 3 && real.length * 2 >= toks.length;
  });

  return lines.map((ls, pi) =>
    ls.filter((l, li) => {
      const c = perPage[pi][li];
      return !(isWatermarkLine(l) || (c !== null && c.pagesSeen.size >= need && !rescued(c)));
    }).join("\n"));
}
