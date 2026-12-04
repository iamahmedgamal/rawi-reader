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
