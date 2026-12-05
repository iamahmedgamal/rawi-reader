# -*- coding: utf-8 -*-
# Concept images for the two screens Codex's second pile redesigns: the reading screen and the library,
# each in light and dark. Rendered by headless Chrome so the Arabic is shaped and laid out properly.
import pathlib

LIGHT = dict(
    bg="#FAF6EF", surface="#FAF6EF", card="#F3ECE1", on="#1F1B16", dim="rgba(31,27,22,.55)",
    dimmer="rgba(31,27,22,.38)", primary="#B4532A", onPrimary="#FFFFFF",
    chip="#EDE4D3", line="rgba(31,27,22,.12)", bar="#E6DCCB",
)
DARK = dict(
    bg="#17130F", surface="#17130F", card="#221C16", on="#E9E1D6", dim="rgba(233,225,214,.58)",
    dimmer="rgba(233,225,214,.34)", primary="#E8A07A", onPrimary="#3A1A08",
    chip="#3A3128", line="rgba(233,225,214,.14)", bar="#2A231B",
)

def css(c):
    return f"""
    * {{ box-sizing: border-box; margin: 0; padding: 0; }}
    html, body {{ width: 390px; height: 844px; }}
    body {{
      background: {c['bg']}; color: {c['on']};
      font-family: 'Noto Sans Arabic', 'Noto Naskh Arabic', sans-serif;
      direction: rtl; -webkit-font-smoothing: antialiased;
      display: flex; flex-direction: column; overflow: hidden;
    }}
    .bar {{ display: flex; align-items: center; gap: 10px; padding: 14px 16px 8px; }}
    .icon {{ width: 24px; height: 24px; display: grid; place-items: center; color: {c['on']}; opacity: .9; }}
    .icon svg {{ width: 22px; height: 22px; stroke: currentColor; fill: none; stroke-width: 2;
                 stroke-linecap: round; stroke-linejoin: round; }}
    .title {{ font-size: 17px; font-weight: 600; }}
    .sub {{ font-size: 13px; color: {c['dim']}; }}
    .grow {{ flex: 1; }}
    .progress {{ height: 3px; background: {c['bar']}; margin: 0 16px; border-radius: 2px; }}
    .progress > i {{ display: block; height: 3px; width: 42%; background: {c['primary']}; border-radius: 2px; }}
    """

READING_BODY = """
  <div class="bar">
    <div class="icon">{back}</div>
    <div><div class="title">{book}</div><div class="sub">{chap}</div></div>
    <div class="grow"></div>
    <div class="pct">٤٢٪</div>
  </div>
  <div class="progress"><i></i></div>
  <div class="text">
    <p class="prev">وكان يجلس كل مساء على المقعد نفسه، ينتظر أن يمرّ به أحد فيسأله عن يومه.</p>
    <p class="prev">ولم يكن يعرف أن الوقت الذي يمرّ أمامه هو العمر كله، لا ساعة ولا ساعتين.</p>
    <p class="cur">ثم جاء <b>الصباح</b> كما جاء غيره، إلا أن شيئًا فيه كان مختلفًا، شيئًا لا يستطيع أن يسمّيه.</p>
  </div>
  <div class="grow"></div>
  <div class="row">
    <div class="chip"><span dir="ltr">١٫٠×</span></div>
    <div class="grow"></div>
    <div class="chip ghost">قبل النوم</div>
  </div>
  <div class="controls">
    <div class="ctl small">{next}</div>
    <div class="ctl play">{play}</div>
    <div class="ctl small">{prev2}</div>
  </div>
"""

READING_CSS = """
  .pct { font-size: 13px; color: {dim}; }
  .text { padding: 26px 22px 0; }
  .text p { line-height: 2.05; }
  .prev { font-size: 16px; color: {dimmer}; margin-bottom: 14px; }
  .cur { font-size: 22px; font-weight: 500; line-height: 1.95; }
  .cur b { color: {primary}; font-weight: 700; }
  .row { display: flex; align-items: center; padding: 0 22px 6px; gap: 10px; }
  .chip { background: transparent; border: 1px solid {line}; color: {on}; font-size: 15px;
          padding: 9px 16px; border-radius: 20px; font-weight: 500; opacity: .85; }
  .chip.ghost { color: {dim}; }
  .controls { display: flex; align-items: center; justify-content: center; gap: 30px; padding: 14px 0 34px; }
  .ctl { display: grid; place-items: center; border-radius: 999px; color: {on}; }
  .ctl.small { width: 56px; height: 56px; }
  .ctl.play { width: 72px; height: 72px; background: {primary}; color: {onPrimary}; }
  .ctl svg { width: 34px; height: 34px; }
  .ctl.play svg { width: 38px; height: 38px; }
"""

LIB_CSS = """
  .add { display: flex; align-items: center; justify-content: center; gap: 8px;
         background: {primary}; color: {onPrimary}; font-size: 16px; font-weight: 600;
         padding: 15px 0; border-radius: 14px; margin: 6px 16px 20px; }
  .add svg { width: 20px; height: 20px; stroke: currentColor; fill: none; stroke-width: 2.4;
             stroke-linecap: round; }
  .h { font-size: 15px; font-weight: 600; color: {on}; padding: 0 16px 10px; }
  .now { display: flex; gap: 12px; align-items: center; background: {card}; border-radius: 16px;
         padding: 12px; margin: 0 16px 22px; }
  .cover { border-radius: 8px; flex: 0 0 auto; position: relative; overflow: hidden; }
  .cover .t { position: absolute; inset: 0; display: grid; place-items: center; text-align: center;
              color: rgba(255,255,255,.94); font-size: 12px; font-weight: 700; padding: 8px;
              line-height: 1.6; }
  .now .cover { width: 56px; height: 78px; }
  .now .cover .t { font-size: 10.5px; }
  .now .meta { flex: 1; }
  .now .n { font-size: 15px; font-weight: 600; }
  .now .s { font-size: 12.5px; color: {dim}; margin-top: 4px; }
  .now .go { background: {chip}; color: {on}; font-size: 13px; font-weight: 600; padding: 9px 14px;
             border-radius: 20px; }
  .grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 14px 12px; padding: 0 16px; }
  .cell .cover { width: 100%; aspect-ratio: 2/3; }
  .cell .row2 { display: flex; align-items: center; gap: 2px; margin-top: 7px; }
  .cell .n { font-size: 12.5px; font-weight: 500; flex: 1; line-height: 1.5; }
  .cell .s { font-size: 11.5px; color: {dim}; margin-top: 2px; }
  .dots { color: {dim}; font-size: 16px; line-height: 1; padding: 2px 0 2px 2px; }
  .c1 { background: linear-gradient(160deg,#8C4A2F,#5A2E1D); }
  .c2 { background: linear-gradient(160deg,#3F5A4C,#22332B); }
  .c3 { background: linear-gradient(160deg,#7A6A3C,#4A3F22); }
  .c4 { background: linear-gradient(160deg,#4A3B5A,#2B2236); }
  .c5 { background: linear-gradient(160deg,#8A3B3B,#4E2020); }
  .c6 { background: linear-gradient(160deg,#2F4A5A,#1C2C36); }
"""

LIB_BODY = """
  <div class="bar"><div class="title">المكتبة</div><div class="grow"></div>
    <div class="icon">{search}</div><div class="icon">{dots}</div></div>
  <div class="add">{plus}<span>أضف كتاب</span></div>
  <div class="h">بتقرأ دلوقتي</div>
  <div class="now">
    <div class="cover c1"><div class="t">الأيام</div></div>
    <div class="meta"><div class="n">الأيام</div><div class="s">الفصل ٣ · ٤٢٪</div></div>
    <div class="go">كمّل</div>
  </div>
  <div class="h">كل الكتب</div>
  <div class="grid">
    <div class="cell"><div class="cover c2"><div class="t">مقدمة ابن خلدون</div></div>
      <div class="row2"><div class="n">مقدمة ابن خلدون</div><div class="dots">⋮</div></div>
      <div class="s">لم تبدأ</div></div>
    <div class="cell"><div class="cover c3"><div class="t">حكايات مصرية</div></div>
      <div class="row2"><div class="n">حكايات مصرية</div><div class="dots">⋮</div></div>
      <div class="s">الفصل ٧ · ٦٨٪</div></div>
    <div class="cell"><div class="cover c4"><div class="t">رسائل إلى ابنتي</div></div>
      <div class="row2"><div class="n">رسائل إلى ابنتي</div><div class="dots">⋮</div></div>
      <div class="s">لم تبدأ</div></div>
    <div class="cell"><div class="cover c5"><div class="t">الرحلة</div></div>
      <div class="row2"><div class="n">الرحلة</div><div class="dots">⋮</div></div>
      <div class="s">خلصتها</div></div>
    <div class="cell"><div class="cover c6"><div class="t">كلام الليل</div></div>
      <div class="row2"><div class="n">كلام الليل</div><div class="dots">⋮</div></div>
      <div class="s">الفصل ٢ · ١٥٪</div></div>
    <div class="cell"><div class="cover c1"><div class="t">سيرة مدينة</div></div>
      <div class="row2"><div class="n">سيرة مدينة</div><div class="dots">⋮</div></div>
      <div class="s">لم تبدأ</div></div>
  </div>
"""


SHEET_CSS = """
  .scrim { position: absolute; top: 64px; right: 0; left: 0; bottom: 0; background: rgba(0,0,0,.42); }
  .sheet { position: absolute; inset: auto 0 0 0; background: {card}; border-radius: 22px 22px 0 0;
           padding: 10px 0 26px; }
  .handle { width: 36px; height: 4px; border-radius: 2px; background: {line}; margin: 0 auto 12px; }
  .sh { font-size: 16px; font-weight: 600; padding: 0 20px 8px; }
  .opt { display: flex; align-items: center; gap: 14px; padding: 15px 20px; }
  .opt .ic { width: 42px; height: 42px; border-radius: 12px; display: grid; place-items: center;
             background: {chip}; color: {on}; flex: 0 0 auto; }
  .opt .ic svg { width: 21px; height: 21px; stroke: currentColor; fill: none; stroke-width: 1.9;
                 stroke-linecap: round; stroke-linejoin: round; }
  .opt .tx { flex: 1; }
  .opt .n { font-size: 15px; font-weight: 600; }
  .opt .d { font-size: 12.5px; color: {dim}; margin-top: 3px; }
  .opt + .opt { border-top: 1px solid {line}; }
  .wrap { position: relative; height: 844px; }
"""

SHEET_BODY = """
  <div class="wrap">
    <div class="bar"><div class="title">المكتبة</div><div class="grow"></div>
      <div class="icon">{search}</div></div>
    <div class="scrim"></div>
    <div class="sheet">
      <div class="handle"></div>
      <div class="sh">أضف كتاب</div>
      <div class="opt"><div class="ic">{file}</div><div class="tx"><div class="n">من ملف</div>
        <div class="d">ملف PDF أو EPUB أو وورد</div></div></div>
      <div class="opt"><div class="ic">{link}</div><div class="tx"><div class="n">من رابط</div>
        <div class="d">صفحة أو مقال من النت</div></div></div>
      <div class="opt"><div class="ic">{paste}</div><div class="tx"><div class="n">نص ملصوق</div>
        <div class="d">الكلام اللي في الحافظة</div></div></div>
    </div>
  </div>
"""

ICONS = dict(
    back='<svg viewBox="0 0 24 24"><path d="M9 6l6 6-6 6"/></svg>',   # mirrored: points right in RTL
    search='<svg viewBox="0 0 24 24"><circle cx="11" cy="11" r="7"/><path d="M20 20l-3.5-3.5"/></svg>',
    dots='<svg viewBox="0 0 24 24"><circle cx="12" cy="5" r="1.4"/><circle cx="12" cy="12" r="1.4"/><circle cx="12" cy="19" r="1.4"/></svg>',
    next='<svg viewBox="0 0 24 24"><path d="M15 6l-6 6 6 6" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    prev2='<svg viewBox="0 0 24 24"><path d="M9 6l6 6-6 6" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    play='<svg viewBox="0 0 24 24"><path d="M18 5l-12 7 12 7z" fill="currentColor" stroke="none"/></svg>',
    plus='<svg viewBox="0 0 24 24"><path d="M12 5v14M5 12h14"/></svg>',
    file='<svg viewBox="0 0 24 24"><path d="M14 3H7a2 2 0 00-2 2v14a2 2 0 002 2h10a2 2 0 002-2V8z"/><path d="M14 3v5h5"/></svg>',
    link='<svg viewBox="0 0 24 24"><path d="M10 13a5 5 0 007 0l2-2a5 5 0 00-7-7l-1 1"/><path d="M14 11a5 5 0 00-7 0l-2 2a5 5 0 007 7l1-1"/></svg>',
    paste='<svg viewBox="0 0 24 24"><rect x="7" y="4" width="10" height="4" rx="1"/><path d="M9 4H6a2 2 0 00-2 2v13a2 2 0 002 2h12a2 2 0 002-2V6a2 2 0 00-2-2h-3"/></svg>',
)

import re

def fill(text, mapping):
    # only {name} placeholders, so CSS blocks and their punctuation are left alone
    return re.sub(r'\{([A-Za-z_0-9]+)\}', lambda m: str(mapping.get(m.group(1), m.group(0))), text)

LABELS = dict(book='الأيام', chap='الفصل ٣ من ١٢')

def page(c, body, extra_css, title):
    style = fill(css(c) + extra_css, c)
    html = fill(body, {**ICONS, **LABELS})
    return f"""<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><title>{title}</title>
<style>{style}</style></head><body>{html}</body></html>"""

out = pathlib.Path.home() / 'concepts'
(out / 'reading-light.html').write_text(page(LIGHT, READING_BODY, READING_CSS, 'reading light'), encoding='utf-8')
(out / 'reading-dark.html').write_text(page(DARK, READING_BODY, READING_CSS, 'reading dark'), encoding='utf-8')
(out / 'library-light.html').write_text(page(LIGHT, LIB_BODY, LIB_CSS, 'library light'), encoding='utf-8')
(out / 'library-dark.html').write_text(page(DARK, LIB_BODY, LIB_CSS, 'library dark'), encoding='utf-8')
for name, c in (('sheet-light', LIGHT), ('sheet-dark', DARK)):
    (out / (name + '.html')).write_text(page(c, SHEET_BODY, SHEET_CSS, name), encoding='utf-8')
print('wrote 6 pages')
