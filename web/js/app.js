import { SITE_NAME, SITE_NAME_AR } from "./config.js";
import {
  removeTashkeel, normalizeLetters, digitsToEastern, digitsToWestern,
  numberToWords, gregorianToHijri, hijriToGregorian, validGregorian, validHijri,
} from "./text-tools.js";

document.getElementById("title").textContent = SITE_NAME_AR;
document.getElementById("brand").textContent = SITE_NAME_AR;
document.getElementById("foot").textContent = SITE_NAME + " — كل المعالجة محلية على جهازك.";

const tin = document.getElementById("tin");
const tout = document.getElementById("tout");

const OPS = {
  tashkeel: (s) => removeTashkeel(s),
  tatweel: (s) => removeTashkeel(s, true),
  normalize: normalizeLetters,
  east: digitsToEastern,
  west: digitsToWestern,
  words: (s) => {
    const n = Number(digitsToWestern(s).trim());
    return Number.isFinite(n) && s.trim() !== "" ? numberToWords(n) : s;
  },
};

for (const btn of document.querySelectorAll("button[data-op]")) {
  btn.addEventListener("click", () => { tout.textContent = OPS[btn.dataset.op](tin.value); });
}

const num = (id) => Number(digitsToWestern(document.getElementById(id).value).trim());
const dout = document.getElementById("dout");

document.getElementById("tohijri").addEventListener("click", () => {
  const [y, m, d] = [num("dy"), num("dm"), num("dd")];
  if (!validGregorian(y, m, d)) { dout.textContent = "تاريخ ميلادي غير صحيح"; return; }
  const h = gregorianToHijri(y, m, d);
  dout.textContent = `${h.y}/${h.m}/${h.d} هـ`;
});
document.getElementById("togreg").addEventListener("click", () => {
  const [y, m, d] = [num("dy"), num("dm"), num("dd")];
  if (!validHijri(y, m, d)) { dout.textContent = "تاريخ هجري غير صحيح"; return; }
  const g = hijriToGregorian(y, m, d);
  dout.textContent = `${g.y}/${g.m}/${g.d} م`;
});

// ---- PDF tools ----

import * as P from "./pdf-tools.js";
import { extractText } from "./pdf-text.js";

const pfile = document.getElementById("pfile");
const pout = document.getElementById("pout");
let pendingOp = null;

function save(bytes, name) {
  const url = URL.createObjectURL(new Blob([bytes], { type: "application/pdf" }));
  const a = document.createElement("a");
  a.href = url;
  a.download = name;
  a.click();
  // revoke late: revoking on the same tick can cancel the download in some browsers
  setTimeout(() => URL.revokeObjectURL(url), 30000);
}

const say = (t) => { pout.textContent = t; };

for (const btn of document.querySelectorAll("button[data-pdf]")) {
  btn.addEventListener("click", () => {
    pendingOp = btn.dataset.pdf;
    ocrOp = null; // one file input serves both sections; the last click decides
    pfile.accept = pendingOp === "images" ? "image/*" : "application/pdf";
    pfile.multiple = pendingOp === "merge" || pendingOp === "images";
    pfile.value = "";
    pfile.click();
  });
}

pfile.addEventListener("change", async () => {
  const files = [...pfile.files];
  const op = pendingOp;
  pendingOp = null;
  if (files.length === 0 || !op) return;
  try {
    say("جار العمل…");
    const read = (f) => f.arrayBuffer().then((b) => new Uint8Array(b));
    if (op === "merge") {
      save(await P.merge(await Promise.all(files.map(read))), "merged.pdf");
      say("تم الدمج");
    } else if (op === "split") {
      const bytes = await read(files[0]);
      const rs = P.parseRanges(document.getElementById("ranges").value, await P.pageCount(bytes));
      const parts = await P.split(bytes, rs);
      parts.forEach((p, i) => save(p, `pages-${rs[i][0]}-${rs[i][1]}.pdf`));
      say(`تم التقسيم إلى ${parts.length} ملف` + (parts.length > 1 ? " — اسمح للمتصفح بتنزيل عدة ملفات" : ""));
    } else if (op === "unlock") {
      save(await P.unlock(await read(files[0])), "unlocked.pdf");
      say("تم فك القفل");
    } else if (op === "images") {
      save(await P.imagesToPdf(await Promise.all(files.map(read))), "images.pdf");
      say("تم إنشاء PDF");
    } else if (op === "text") {
      const text = await extractText(await read(files[0]));
      const a = document.createElement("a");
      a.href = URL.createObjectURL(new Blob([text], { type: "text/plain;charset=utf-8" }));
      a.download = "text.txt";
      a.click();
      URL.revokeObjectURL(a.href);
      say(text.length > 0 ? `تم الاستخراج (${text.length} حرف)` : "لا توجد طبقة نص في هذا الملف");
    } else if (op === "compress") {
      const bytes = await read(files[0]);
      const slim = await P.compressLight(bytes);
      save(slim, "smaller.pdf");
      say(`${Math.round(bytes.length / 1024)} ك.ب ← ${Math.round(slim.length / 1024)} ك.ب`);
    }
  } catch (e) {
    say("فشل: " + (e.message || e));
  }
});

// ---- OCR (Tesseract.js from a CDN, cleanup rules from ocr-rules.js) ----

import { pageLines } from "./ocr-rules.js";
import { dropWatermarks } from "./ocr-pages.js";
import { renderPages } from "./pdf-text.js";

const oout = document.getElementById("oout");
let tesseractLoaded = null;

function loadTesseract() {
  if (tesseractLoaded) return tesseractLoaded;
  tesseractLoaded = new Promise((resolve, reject) => {
    const s = document.createElement("script");
    s.src = "https://cdn.jsdelivr.net/npm/tesseract.js@5.1.1/dist/tesseract.min.js";
    s.onload = () => resolve(window.Tesseract);
    s.onerror = () => reject(new Error("tesseract.js could not load"));
    document.head.appendChild(s);
  });
  return tesseractLoaded;
}

let knownWords = null;
async function loadKnownWords() {
  if (knownWords) return knownWords;
  try {
    const res = await fetch("data/ar-words.txt");
    const text = await res.text();
    knownWords = new Set(text.split("\n").map((w) => w.trim()).filter(Boolean));
  } catch (e) {
    knownWords = new Set(); // no dictionary: the rules degrade to confidence only
  }
  return knownWords;
}

let ocrOp = null;
const ofile = document.getElementById("pfile");

for (const btn of document.querySelectorAll("button[data-ocr]")) {
  btn.addEventListener("click", () => {
    ocrOp = btn.dataset.ocr;
    pendingOp = null;
    ofile.accept = ocrOp === "pdf" ? "application/pdf" : "image/*";
    ofile.multiple = false;
    ofile.value = "";
    ofile.click();
  });
}

ofile.addEventListener("change", async () => {
  const op = ocrOp;
  ocrOp = null;
  if (!op || ofile.files.length === 0) return;
  try {
    oout.textContent = "جار تحميل النموذج…";
    const T = await loadTesseract();
    const file = ofile.files[0];
    let sources;
    if (op === "pdf") {
      const bytes = new Uint8Array(await file.arrayBuffer());
      sources = await renderPages(bytes, 10, 2);
    } else {
      sources = [file];
    }
    const known = await loadKnownWords();
    const pages = [];
    for (let i = 0; i < sources.length; i++) {
      const { data } = await T.recognize(sources[i], "ara", {
        logger: (m) => { oout.textContent = `صفحة ${i + 1}/${sources.length} — ${m.status} ${Math.round((m.progress || 0) * 100)}%`; },
      });
      pages.push(pageLines(data.lines || [], known));
    }
    // across pages: running headers, footers and watermarks go; real repeated prose stays
    const cleaned = sources.length > 1 ? dropWatermarks(pages.map((ls) => ls.join("\n")), known) : pages.map((ls) => ls.join("\n"));
    oout.textContent = cleaned.filter((t) => t !== "").join("\n\n") || "(لا نص)";
    document.getElementById("oactions").style.display = "flex";
  } catch (e) {
    oout.textContent = "فشل: " + (e.message || e);
  }
});

document.getElementById("ocopy").addEventListener("click", async () => {
  try { await navigator.clipboard.writeText(oout.textContent); } catch (e) { /* clipboard blocked: the text is selectable anyway */ }
});
document.getElementById("osave").addEventListener("click", () => {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([oout.textContent], { type: "text/plain;charset=utf-8" }));
  a.download = "ocr.txt";
  a.click();
  URL.revokeObjectURL(a.href);
});
