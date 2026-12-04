// Worker tests. Local only: node --test, a mock R2 and an injected TTS, so nothing is billed,
// no account is touched and no request leaves the machine.
import test from 'node:test';
import assert from 'node:assert/strict';
import worker, {
  normalize, keyOf, settingsString, extOf, contentTypeOf, audioPath, timingsPath,
  inworldBody, parseTimings, INWORLD_MAX_CHARS, userIdOf,
} from './index.js';

// --- mocks ---------------------------------------------------------------------------------

function mockR2() {
  const store = new Map();
  return {
    store,
    async put(key, value, opts = {}) {
      store.set(key, { value, opts });
    },
    async get(key) {
      const e = store.get(key);
      if (!e) return null;
      const v = e.value;
      const text = () => (typeof v === 'string' ? v : new TextDecoder().decode(v));
      return { httpMetadata: e.opts.httpMetadata, body: v, text, json: async () => JSON.parse(text()) };
    },
  };
}

const SETTINGS = settingsString(1, 0, '', 'ar', 'inworld-tts-2');
const VOICE = 'ar-1';

function envWith(over = {}) {
  const calls = [];
  const sleeps = [];
  const env = {
    AUDIO: mockR2(),
    PROVIDERS: [{ name: 'inworld', lang: 'ar', model: 'inworld-tts-2' }],
    NOW: () => Date.UTC(2026, 11, 4, 6, 0, 0),
    SLEEP: async (ms) => { sleeps.push(ms); },
    TTS: async (provider, { text }) => {
      calls.push({ provider: provider.name, text });
      return {
        status: 200,
        body: new Uint8Array([1, 2, 3, 4]),
        chars: text.length,
        timings: { words: ['a'], starts: [0], ends: [120] },
      };
    },
    ...over,
  };
  env.calls = calls;
  env.sleeps = sleeps;
  return env;
}

function req(path, method = 'GET', body) {
  const init = { method, headers: { 'content-type': 'application/json' } };
  if (body !== undefined) init.body = typeof body === 'string' ? body : JSON.stringify(body);
  return new Request(`https://w.example${path}`, init);
}

const enqueue = (env, body) => worker.fetch(req('/enqueue', 'POST', body), env);
const para = (id, text) => ({ id, text });

// --- keys and settings ---------------------------------------------------------------------

test('key parity vector matches the app', async () => {
  const k = await keyOf(VOICE, 'rate=1.00;pitch=0.00;style=;lang=ar;model=inworld-tts-2', 'نص عربي بسيط');
  assert.equal(k, '23467cc6879bc708f2f89e8cb5bdf13e412b475a2e06c129c571fe0d3f9f17a4');
});

test('diacritics and tatweel do not change the key', async () => {
  const a = await keyOf(VOICE, SETTINGS, 'نص عربي بسيط');
  const b = await keyOf(VOICE, SETTINGS, 'نصٌ عربـي بســيط');
  assert.equal(a, b);
});

test('normalize folds Arabic punctuation and quotes', () => {
  assert.equal(normalize('مرحبا، كيف؟'), 'مرحبا, كيف?');
  assert.equal(normalize('«x»  y'), '«x» y');
  assert.equal(normalize('a “b” ‘c’'), 'a "b" \'c\'');
  assert.equal(normalize('  many   spaces\n\there '), 'many spaces here');
});

test('settings string is fixed-format and locale-free', () => {
  assert.equal(settingsString(1), 'rate=1.00;pitch=0.00;style=;lang=;model=');
  assert.equal(settingsString(0.8, -0.5, 'calm', 'arz', 'inworld-tts-2'),
    'rate=0.80;pitch=-0.50;style=calm;lang=arz;model=inworld-tts-2');
});

test('ext and content type follow the provider', () => {
  assert.equal(extOf('inworld'), 'ogg');
  assert.equal(extOf('anything-else'), 'mp3');
  assert.equal(contentTypeOf('ogg'), 'audio/ogg');
  assert.equal(contentTypeOf('mp3'), 'audio/mpeg');
});

test('audio path is sharded by the first two key characters', () => {
  assert.equal(audioPath(VOICE, 'abcdef', 'ogg'), `audio/${VOICE}/ab/abcdef.ogg`);
  assert.equal(audioPath(VOICE, 'abcdef'), `audio/${VOICE}/ab/abcdef.mp3`);
  assert.equal(timingsPath(VOICE, 'abcdef'), `timings/${VOICE}/abcdef.json`);
});

// --- provider request shape ----------------------------------------------------------------

test('inworld body asks for WORD timings and opus 48k', () => {
  const b = inworldBody('مرحبا', VOICE, { lang: 'ar', model: 'inworld-tts-2' });
  assert.equal(b.text, 'مرحبا');
  assert.equal(b.voiceId, VOICE);
  assert.equal(b.modelId, 'inworld-tts-2');
  assert.equal(b.language, 'ar');
  assert.equal(b.timestampType, 'WORD');
  assert.deepEqual(b.audioConfig, { audioEncoding: 'OGG_OPUS', sampleRateHertz: 48000, bitRate: 64000 });
  assert.equal(INWORLD_MAX_CHARS, 2000);
});

test('parseTimings converts seconds to milliseconds', () => {
  const t = parseTimings({ wordAlignment: [
    { word: 'one', startTimeSeconds: '0.000', endTimeSeconds: '0.240' },
    { word: 'two', startTimeSeconds: '0.240', endTimeSeconds: '0.510' },
  ] });
  assert.deepEqual(t, { words: ['one', 'two'], starts: [0, 240], ends: [240, 510] });
});

test('parseTimings drops junk and returns null when nothing is usable', () => {
  const t = parseTimings({ wordAlignment: [
    { word: 'ok', startTimeSeconds: '1.5' },
    { word: 'bad', startTimeSeconds: 'nope' },
  ] });
  assert.deepEqual(t, { words: ['ok'], starts: [1500], ends: [1500] });
  assert.equal(parseTimings({ wordAlignment: [] }), null);
  assert.equal(parseTimings({}), null);
  assert.equal(parseTimings(null), null);
});

// --- enqueue ------------------------------------------------------------------------------

test('enqueue generates, stores audio and stores timings beside it', async () => {
  const env = envWith();
  const res = await enqueue(env, { book: 'b1', page: 1, voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص عربي بسيط')] });
  assert.equal(res.status, 200);
  const body = await res.json();
  const r = body.results[0];
  assert.equal(r.status, 'generated');
  assert.equal(r.ext, 'ogg');
  assert.equal(r.key, '23467cc6879bc708f2f89e8cb5bdf13e412b475a2e06c129c571fe0d3f9f17a4');
  assert.ok(env.AUDIO.store.has(audioPath(VOICE, r.key, 'ogg')));

  const t = await worker.fetch(req(`/timings?voice=${VOICE}&key=${r.key}`), env);
  assert.equal(t.status, 200);
  assert.deepEqual(await t.json(), { words: ['a'], starts: [0], ends: [120] });
});

test('timings route 404s when the paragraph has none', async () => {
  const env = envWith();
  const res = await worker.fetch(req(`/timings?voice=${VOICE}&key=deadbeef`), env);
  assert.equal(res.status, 404);
  const bad = await worker.fetch(req('/timings?voice=' + VOICE), env);
  assert.equal(bad.status, 400);
});

test('a cached paragraph is not generated again', async () => {
  const env = envWith();
  const key = await keyOf(VOICE, SETTINGS, 'نص عربي بسيط');
  await env.AUDIO.put(audioPath(VOICE, key, 'ogg'), new Uint8Array([9]));
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص عربي بسيط')] })).json();
  assert.equal(body.results[0].status, 'cached');
  assert.equal(env.calls.length, 0);
});

test('off switch wins over everything and calls no provider', async () => {
  const env = envWith({ TTS_OFF: '1' });
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص')] })).json();
  assert.equal(body.results[0].status, 'off');
  assert.equal(env.calls.length, 0);
  assert.equal(env.AUDIO.store.size, 0);
});

test('text over the provider ceiling is refused, never split', async () => {
  const env = envWith();
  const long = 'ا'.repeat(INWORLD_MAX_CHARS + 1);
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', long)] })).json();
  assert.equal(body.results[0].status, 'too_long');
  assert.equal(env.calls.length, 0);
});

test('daily character cap stops generation and reports usage', async () => {
  const env = envWith({ DAILY_CHAR_CAP: '10' });
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص عربي بسيط')] })).json();
  assert.equal(body.results[0].status, 'capped');
  assert.equal(body.cap, 10);
  assert.equal(body.used, 0);
  assert.equal(env.calls.length, 0);
});

test('usage is recorded per day', async () => {
  const env = envWith();
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص عربي بسيط')] })).json();
  assert.equal(body.used, 'نص عربي بسيط'.length);
  const usage = JSON.parse(env.AUDIO.store.get('usage/2026-12-04.json').value);
  assert.equal(usage.chars, 'نص عربي بسيط'.length);
});

test('429 backs off 1s, 2s, 4s then gives up on that provider', async () => {
  let n = 0;
  const env = envWith({
    TTS: async () => { n++; return { status: 429 }; },
  });
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص')] })).json();
  assert.equal(body.results[0].status, 'failed');
  assert.equal(n, 3);
  assert.deepEqual(env.sleeps, [1000, 2000, 4000]);
});

test('a non-429 failure moves to the next provider', async () => {
  const seen = [];
  const env = envWith({
    PROVIDERS: [{ name: 'inworld', lang: 'ar' }, { name: 'backup', lang: 'ar' }],
    TTS: async (provider) => {
      seen.push(provider.name);
      return provider.name === 'inworld' ? { status: 500 } : { status: 200, body: new Uint8Array([7]), chars: 3 };
    },
  });
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص')] })).json();
  assert.equal(body.results[0].status, 'generated');
  assert.equal(body.results[0].ext, 'mp3');
  assert.deepEqual(seen, ['inworld', 'backup']);
});

test('at most five paragraphs are handled per request', async () => {
  const env = envWith();
  const paragraphs = Array.from({ length: 6 }, (_, i) => para(`p${i}`, `نص ${i}`));
  const body = await (await enqueue(env, { voice: VOICE, settings: SETTINGS, paragraphs })).json();
  assert.equal(body.results.length, 5);
  assert.equal(env.calls.length, 5);
});

test('enqueue rejects bad json and missing voice', async () => {
  const env = envWith();
  assert.equal((await enqueue(env, 'not json')).status, 400);
  assert.equal((await enqueue(env, { paragraphs: [para('p1', 'x')] })).status, 400);
  assert.equal((await enqueue(env, { voice: VOICE, paragraphs: [] })).status, 400);
});

// --- manifest and audio -------------------------------------------------------------------

test('manifest reports which paragraphs are present', async () => {
  const env = envWith();
  await enqueue(env, { book: 'b1', page: 2, voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', 'نص')] });
  const res = await worker.fetch(req('/manifest?book=b1&page=2'), env);
  const body = await res.json();
  assert.equal(body.paragraphs.length, 1);
  assert.equal(body.paragraphs[0].id, 'p1');
  assert.equal(body.paragraphs[0].present, true);
  const other = await (await worker.fetch(req('/manifest?book=b1&page=3'), env)).json();
  assert.deepEqual(other.paragraphs, []);
});

test('manifest requires book and page', async () => {
  const env = envWith();
  assert.equal((await worker.fetch(req('/manifest?book=b1'), env)).status, 400);
});

test('audio route serves stored bytes with a long cache header', async () => {
  const env = envWith();
  const key = await keyOf(VOICE, SETTINGS, 'نص');
  const path = audioPath(VOICE, key, 'ogg');
  await env.AUDIO.put(path, new Uint8Array([5, 6]), { httpMetadata: { contentType: 'audio/ogg' } });
  const res = await worker.fetch(req(`/${path}`), env);
  assert.equal(res.status, 200);
  assert.equal(res.headers.get('content-type'), 'audio/ogg');
  assert.match(res.headers.get('cache-control'), /immutable/);
  assert.equal((await worker.fetch(req(`/audio/${VOICE}/zz/none.ogg`), env)).status, 404);
});

test('health and unknown routes', async () => {
  const env = envWith();
  assert.deepEqual(await (await worker.fetch(req('/health'), env)).json(), { ok: true });
  assert.equal((await worker.fetch(req('/nope'), env)).status, 404);
});

// --- per-user daily limit ---------------------------------------------------------------------

const TEXT_A = 'نص عربي بسيط';      // 12 chars
const TEXT_B = 'جملة ثانية مختلفة';  // different text, so it is not a cache hit

test('a user over their daily share is refused, others are not', async () => {
  const env = envWith({ USER_DAILY_CHAR_CAP: '20' });
  const a1 = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] })).json();
  assert.equal(a1.results[0].status, 'generated');
  assert.equal(a1.userUsed, TEXT_A.length);
  assert.equal(a1.userCap, 20);
  const a2 = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p2', TEXT_B)] })).json();
  assert.equal(a2.results[0].status, 'user_capped');
  assert.equal(env.calls.length, 1);
  const b1 = await (await enqueue(env, { client: 'install-bbbbbbbb', voice: VOICE, settings: SETTINGS, paragraphs: [para('p2', TEXT_B)] })).json();
  assert.equal(b1.results[0].status, 'generated');
  assert.equal(env.calls.length, 2);
});

test('cache hits cost the user nothing', async () => {
  const env = envWith({ USER_DAILY_CHAR_CAP: '15' });
  await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] });
  const again = await (await enqueue(env, { client: 'install-cccccccc', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] })).json();
  assert.equal(again.results[0].status, 'cached');
  assert.equal(again.userUsed, 0);
  const capped = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] })).json();
  assert.equal(capped.results[0].status, 'cached'); // a capped user still plays what is already stored
});

test('the user allowance resets on the next UTC day', async () => {
  let now = Date.UTC(2026, 11, 4, 6, 0, 0);
  const env = envWith({ USER_DAILY_CHAR_CAP: '20', NOW: () => now });
  await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] });
  const blocked = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p2', TEXT_B)] })).json();
  assert.equal(blocked.results[0].status, 'user_capped');
  now = Date.UTC(2026, 11, 5, 0, 5, 0);
  const next = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p2', TEXT_B)] })).json();
  assert.equal(next.results[0].status, 'generated');
  assert.equal(next.userUsed, TEXT_B.length);
});

test('user usage is stored under a hash, never the raw id', async () => {
  const env = envWith();
  await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] });
  const keys = [...env.AUDIO.store.keys()].filter(k => k.startsWith('usage/user/'));
  assert.equal(keys.length, 1);
  assert.match(keys[0], /^usage\/user\/2026-12-04\/[0-9a-f]{16}\.json$/);
  assert.ok(!keys[0].includes('install-aaaaaaaa'));
});

test('default user cap is 4000 characters and is overridable', async () => {
  const env = envWith();
  const body = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] })).json();
  assert.equal(body.userCap, 4000);
});

test('user id: valid client id, fallback to address, then anon', async () => {
  const withIp = new Request('https://w.example/enqueue', { headers: { 'cf-connecting-ip': '203.0.113.9' } });
  const none = new Request('https://w.example/enqueue');
  const a = await userIdOf({ client: 'install-aaaaaaaa' }, withIp);
  const b = await userIdOf({ client: 'install-bbbbbbbb' }, withIp);
  const ip = await userIdOf({}, withIp);
  const bad = await userIdOf({ client: 'bad id!' }, withIp);
  const anon = await userIdOf({}, none);
  assert.match(a, /^[0-9a-f]{16}$/);
  assert.notEqual(a, b);
  assert.equal(bad, ip);          // an invalid id falls back to the address
  assert.notEqual(ip, anon);
  assert.equal(anon, await userIdOf(undefined, undefined));
});

test('a refused user does not block the global counters', async () => {
  const env = envWith({ USER_DAILY_CHAR_CAP: '5' });
  const body = await (await enqueue(env, { client: 'install-aaaaaaaa', voice: VOICE, settings: SETTINGS, paragraphs: [para('p1', TEXT_A)] })).json();
  assert.equal(body.results[0].status, 'user_capped');
  assert.equal(body.used, 0);
  assert.equal(env.AUDIO.store.has('usage/2026-12-04.json'), false);
});
