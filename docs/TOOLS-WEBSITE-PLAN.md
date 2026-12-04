# Rawi tools on the web — one-page plan (for approval)

2026-12-04. Scope decision (Ahmed, 21:06): the audio reader and the tools suite live in ONE app and
ONE website. This page is the website half of that decision. Nothing here is built yet; approving it
approves the scope below, not a launch.

## What it is

A single Arabic-first website that runs the same tools as the app, entirely in the visitor's
browser. Files never leave the device: no upload, no server processing, no account, no tracking.
The site is static files (HTML + JS + WebAssembly), which keeps hosting on a free tier and makes
"local only" provable by opening the network tab.

## Tools (same list as the app)

- PDF: merge, split, compress-light, unlock, PDF to text, images to PDF.
- Arabic text: remove tashkeel, normalize alef/yaa, Arabic-Indic digits both ways, number to
  Arabic words, Hijri ↔ Gregorian date conversion.

## How it works

- The Arabic text tools and the Hijri math are already pure Kotlin in the app (`tools/TextTools.kt`);
  the site gets the same logic as hand-written JS (it is small, and the tests port with it).
- PDF work runs on PDF.js/pdf-lib (both free, Apache/MIT) compiled into the page; the app's
  PDFBox algorithms (the merge/split/unlock/compress recipes in `tools/PdfTools.kt`) carry over.
- Arabic UI from the start: RTL layout, Arabic labels, Egyptian-friendly wording, English as a
  secondary toggle. Works on a phone browser first, desktop second.

## What it deliberately does not do

- No accounts, no uploads, no server-side OCR, no paid APIs. If a tool cannot run in the browser,
  it is not on the list.
- No reader features. The reader stays in the app; the site can later say "the app reads books
  aloud" and link to the APK, nothing more.

## Cost and limits

- Static hosting on a free tier (GitHub Pages or Cloudflare Pages). Zero running cost.
- Big PDFs are limited by the visitor's device memory, same as the app.

## Decisions (Ahmed, 2026-12-04 night)

1. No domain purchase, ever. Free host subdomain only; Ahmed pays nothing.
2. Site name: neutral working name, kept as ONE config value so it can change in one place.
   Working name: "Rawi Tools" (راوي للأدوات).
