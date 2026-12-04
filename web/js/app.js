import { SITE_NAME, SITE_NAME_AR } from "./config.js";
import {
  removeTashkeel, normalizeLetters, digitsToEastern, digitsToWestern,
  numberToWords, gregorianToHijri, hijriToGregorian,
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
  const h = gregorianToHijri(num("dy"), num("dm"), num("dd"));
  dout.textContent = `${h.y}/${h.m}/${h.d} هـ`;
});
document.getElementById("togreg").addEventListener("click", () => {
  const g = hijriToGregorian(num("dy"), num("dm"), num("dd"));
  dout.textContent = `${g.y}/${g.m}/${g.d} م`;
});

// ---- PDF tools ----

import * as P from "./pdf-tools.js";
import { extractText } from "./pdf-text.js";

const pfile = document.getElementById("pfile");
const pout = document.getElementById("pout");
let pendingOp = null;

function save(bytes, name) {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([bytes], { type: "application/pdf" }));
  a.download = name;
  a.click();
  URL.revokeObjectURL(a.href);
}

const say = (t) => { pout.textContent = t; };

for (const btn of document.querySelectorAll("button[data-pdf]")) {
  btn.addEventListener("click", () => {
    pendingOp = btn.dataset.pdf;
    pfile.accept = pendingOp === "images" ? "image/*" : "application/pdf";
    pfile.multiple = pendingOp === "merge" || pendingOp === "images";
    pfile.value = "";
    pfile.click();
  });
}

pfile.addEventListener("change", async () => {
  const files = [...pfile.files];
  if (files.length === 0 || !pendingOp) return;
  try {
    say("جار العمل…");
    const read = (f) => f.arrayBuffer().then((b) => new Uint8Array(b));
    if (pendingOp === "merge") {
      save(await P.merge(await Promise.all(files.map(read))), "merged.pdf");
      say("تم الدمج");
    } else if (pendingOp === "split") {
      const bytes = await read(files[0]);
      const rs = P.parseRanges(document.getElementById("ranges").value, await P.pageCount(bytes));
      const parts = await P.split(bytes, rs);
      parts.forEach((p, i) => save(p, `pages-${rs[i][0]}-${rs[i][1]}.pdf`));
      say(`تم التقسيم إلى ${parts.length} ملف`);
    } else if (pendingOp === "unlock") {
      save(await P.unlock(await read(files[0])), "unlocked.pdf");
      say("تم فك القفل");
    } else if (pendingOp === "images") {
      save(await P.imagesToPdf(await Promise.all(files.map(read))), "images.pdf");
      say("تم إنشاء PDF");
    } else if (pendingOp === "text") {
      const text = await extractText(await read(files[0]));
      const a = document.createElement("a");
      a.href = URL.createObjectURL(new Blob([text], { type: "text/plain;charset=utf-8" }));
      a.download = "text.txt";
      a.click();
      URL.revokeObjectURL(a.href);
      say(text.length > 0 ? `تم الاستخراج (${text.length} حرف)` : "لا توجد طبقة نص في هذا الملف");
    } else if (pendingOp === "compress") {
      const bytes = await read(files[0]);
      const slim = await P.compressLight(bytes);
      save(slim, "smaller.pdf");
      say(`${Math.round(bytes.length / 1024)} ك.ب ← ${Math.round(slim.length / 1024)} ك.ب`);
    }
  } catch (e) {
    say("فشل: " + (e.message || e));
  }
});
