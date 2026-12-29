#!/usr/bin/env python3
"""The Arabic copy rules from docs/ARABIC-COPY.md, as a check instead of a note.

Fails on: a key in one strings file and not the other, an empty value, Arabic copy that carries
shadda or harakat, and Latin letters inside an Arabic string that are not a format placeholder or an
allowed technical term. Run from the repo root or through tests/run-jvm.sh.
"""
import re
import sys

EN = 'app/src/main/res/values/strings.xml'
AR = 'app/src/main/res/values-ar/strings.xml'
HARAKAT = re.compile('[\u064B-\u0652\u0670]')
ALLOWED_LATIN = {'PDF', 'EPUB', 'OCR', 'TXT', 'DOCX', 'DOC', 'MB', 'KB', 'KEMETONE'}
# A licence attribution is the one kind of Arabic copy that must carry Latin words: the source list and the
# licence have to be named exactly as their authors name them, or the credit is not a credit. It is per key,
# not a general exemption, so any other string that starts speaking Latin still fails here.
LATIN_OK_KEYS = {'intro_credit'}
# Owner requires the product name to stay exactly Latin ReadVox in every locale. Only these
# known branded copy keys may carry that exact name, with LRI/PDI around it in Arabic sentences.
BRAND_KEYS = {'intro_title', 'intro_scan', 'intro_battery', 'voice_note', 'voice_neural_section', 'lib_scan_hint', 'play_store'}

def strings(path):
    """Strings and plural names for the key balance, plus every plural item for the copy rules.

    A plural is one key with several forms, and the number of forms belongs to the language: Arabic has
    one, two, few, many and other, English has one and other. Balancing on the form would make a correct
    Arabic file fail, so the balance is on the name and the copy rules run over every form.
    """
    text = open(path, encoding='utf-8').read()
    found = dict(re.findall(r'<string name="([^"]+)">(.*?)</string>', text, re.S))
    items = []
    for name, body in re.findall(r'<plurals name="([^"]+)">(.*?)</plurals>', text, re.S):
        forms = re.findall(r'<item quantity="([^"]+)">(.*?)</item>', body, re.S)
        found[name] = 'plurals:' + ','.join(q for q, _ in forms)
        items.extend((name, q, t) for q, t in forms)
    return found, items

bad = 0
def fail(msg):
    global bad
    print('FAIL ' + msg)
    bad += 1

en, en_items = strings(EN)
ar, ar_items = strings(AR)
for k in sorted(set(en) - set(ar)):
    fail(f'{k} is in the English file and not in the Arabic one')
for k in sorted(set(ar) - set(en)):
    fail(f'{k} is in the Arabic file and not in the English one')
if ar.get('app_name') != 'ReadVox' or en.get('app_name') != 'ReadVox':
    fail('app_name must be exactly ReadVox in both locales')
if ar.get('app_name_lab') != 'ReadVox Test' or en.get('app_name_lab') != 'ReadVox Test':
    fail('app_name_lab must be exactly ReadVox Test in both locales')
for k, v in ar.items():
    # a plural's "value" here is its list of forms, not copy: the forms themselves are checked below
    if v.startswith('plurals:'):
        continue
    if not v.strip():
        fail(f'{k} is empty')
    m = HARAKAT.search(v)
    if m:
        fail(f'{k} carries a harakat mark, and Arabic UI copy is unvocalized: {v[:60]}')
    latin = re.sub(r'%[0-9]*\$?[sd]', '', v)
    if (k, v) in {('app_name', 'ReadVox'), ('app_name_lab', 'ReadVox Test')}:
        latin = ''
    elif k in BRAND_KEYS:
        bracketed = r'\u2066ReadVox\u2069'
        if v.count(bracketed) != 1:
            fail(f'{k} requires one exact isolated Latin ReadVox name')
        latin = latin.replace(bracketed, '')
    for word in ([] if k in LATIN_OK_KEYS else re.findall(r'[A-Za-z]{2,}', latin)):
        if word.upper() not in ALLOWED_LATIN:
            fail(f'{k} has Latin text "{word}" inside Arabic copy')
for k, v in en.items():
    if not v.strip():
        fail(f'{k} is empty in the English file')
for items, label in ((en_items, 'English'),):
    for name, q, v in items:
        if not v.strip():
            fail(f'{name} [{q}] is empty in the {label} file')
    for name in {n for n, q, _ in items}:
        if not any(q == 'other' for n, q, _ in items if n == name):
            fail(f'{name} has no "other" form in the {label} file')
for items, label in ((ar_items, 'Arabic'),):
    for name, q, v in items:
        where = f'{name} [{q}]'
        if not v.strip():
            fail(f'{where} is empty in the {label} file')
        if HARAKAT.search(v):
            fail(f'{where} carries a harakat mark, and Arabic UI copy is unvocalized: {v[:60]}')
        latin = re.sub(r'%[0-9]*\$?[sd]', '', v)
        for word in ([] if name in LATIN_OK_KEYS else re.findall(r'[A-Za-z]{2,}', latin)):
            if word.upper() not in ALLOWED_LATIN:
                fail(f'{where} has Latin text "{word}" inside Arabic copy')
    names = {name for name, q, _ in items}
    for name in names:
        if not any(q == 'other' for n, q, _ in items if n == name):
            fail(f'{name} has no "other" form in the {label} file')

# every string the code asks for must exist, and a key nothing uses is worth knowing about
import glob, os
used = set()
for f in glob.glob('app/src/main/java/**/*.kt', recursive=True):
    src = open(f, encoding='utf-8').read()
    used |= set(re.findall(r'R\.string\.([A-Za-z0-9_]+)', src))
    used |= set(re.findall(r'R\.plurals\.([A-Za-z0-9_]+)', src))
for k in sorted(used - set(en)):
    fail(f'{k} is used in the code and missing from both strings files')
unused = sorted(set(en) - used)
if unused:
    print('note: defined and not used in Kotlin: ' + ', '.join(unused))

print(f'{len(en)} keys in each file, {len(used)} used in the code')
print('ALL PASS' if bad == 0 else f'{bad} FAILED')
sys.exit(1 if bad else 0)
