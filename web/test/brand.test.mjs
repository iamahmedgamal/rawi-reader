import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { SITE_NAME, SITE_NAME_AR } from '../js/config.js';
test('provisional brand agrees between tools config and offline HTML fallback', () => {
  assert.equal(SITE_NAME, 'ReadVoxa Tools');
  assert.equal(SITE_NAME_AR, 'ريد فوكسا للأدوات');
  const html = readFileSync(new URL('../index.html', import.meta.url), 'utf8');
  assert.ok(html.includes('<title id="title">' + SITE_NAME_AR + '</title>'));
  assert.ok(html.includes('<h1 id="brand">' + SITE_NAME_AR + '</h1>'));
});
