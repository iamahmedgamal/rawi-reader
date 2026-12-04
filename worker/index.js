// Rawi audio cache Worker (Cloudflare Workers + R2). Local only: no deploy, no account, free tier only.
// Contract mirrors the app: key = sha256(voice|settings|normalized_text), path audio/{voice}/{key[0:2]}/{key}.{ext}.
// The TTS provider key never leaves this Worker; the app only ever talks to these routes.
//
// Providers: `inworld` (Inworld TTS, OGG Opus, hard character caps) is the online voice. The provider
// list and its keys come from bindings; nothing is billed unless a paragraph is generated, and a
// paragraph is generated at most once because the R2 object is checked first.

const HARAKAT = /[\u064B-\u0652\u0670\u0640]/g;

export function normalize(text, dropDiacritics = true) {
  let t = String(text).replace(/[\u200F\u200E]/g, ' ');
  if (dropDiacritics) t = t.replace(HARAKAT, '');
  t = t.replace(/،/g, ',').replace(/؛/g, ';').replace(/؟/g, '?')
       .replace(/[‘’]/g, "'").replace(/[“”]/g, '"');
  return t.replace(/\s+/g, ' ').trim();
}

export async function keyOf(voice, settings, text, dropDiacritics = true) {
  const input = `${voice}|${settings}|${normalize(text, dropDiacritics)}`;
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(input));
  return [...new Uint8Array(digest)].map(b => b.toString(16).padStart(2, '0')).join('');
}

// language and model are part of the settings because they change the audio for the same voice/text.
export function settingsString(rate, pitch = 0, style = '', lang = '', model = '') {
  return `rate=${Number(rate).toFixed(2)};pitch=${Number(pitch).toFixed(2)};style=${style};lang=${lang};model=${model}`;
}

export const EXT_BY_PROVIDER = { inworld: 'ogg' };
export function extOf(provider) { return EXT_BY_PROVIDER[provider] ?? 'mp3'; }
export function contentTypeOf(ext) { return ext === 'ogg' ? 'audio/ogg' : 'audio/mpeg'; }

export function audioPath(voice, key, ext = 'mp3') {
  return `audio/${voice}/${key.slice(0, 2)}/${key}.${ext}`;
}

// Word timings live beside the audio and share its lifetime; absent for paragraphs cached before
// timings existed, which is why the route answers 404 instead of an empty body.
export function timingsPath(voice, key) {
  return `timings/${voice}/${key}.json`;
}

// Inworld request body. Pure so the shape is tested without a network call.
// 2000 UTF-16 units is the provider's per-request ceiling; paragraphs are ~240 chars, so a longer
// text is refused rather than split (splitting would need stream concatenation, which some players
// handle badly).
export const INWORLD_MAX_CHARS = 2000;
export function inworldBody(text, voice, provider = {}) {
  return {
    text,
    voiceId: voice,
    modelId: provider.model ?? 'inworld-tts-2',
    language: provider.lang ?? 'ar',
    audioConfig: { audioEncoding: 'OGG_OPUS', sampleRateHertz: 48000, bitRate: 64000 },
    timestampType: 'WORD',
  };
}

// Provider word alignments -> the shape the app parses (WordTimings.kt): milliseconds, three arrays.
// Inworld sends seconds as strings; anything unparsable is dropped rather than guessed, and an empty
// result returns null so the app falls back to its sentence highlight.
export function parseTimings(info) {
  const align = info && Array.isArray(info.wordAlignment) ? info.wordAlignment : null;
  if (!align) return null;
  const words = [], starts = [], ends = [];
  for (const w of align) {
    const s = Number(w && w.startTimeSeconds);
    if (!Number.isFinite(s)) continue;
    const e = Number(w && w.endTimeSeconds);
    words.push(String((w && w.word) ?? ''));
    starts.push(Math.round(s * 1000));
    ends.push(Number.isFinite(e) ? Math.round(e * 1000) : Math.round(s * 1000));
  }
  if (words.length === 0) return null;
  return { words, starts, ends };
}

const indexKey = (book) => `index/${book}.json`;
const usageKey = (day) => `usage/${day}.json`;
const MAX_PER_REQUEST = 5;
// Free credit is finite (~40k characters), so the daily ceiling is a hard stop, not a warning.
const DEFAULT_DAILY_CHAR_CAP = 20000;
// Per-user ceiling so one install cannot spend the shared daily credit. Cache hits cost nothing.
const DEFAULT_USER_DAILY_CHAR_CAP = 4000;
const userUsageKey = (day, who) => `usage/user/${day}/${who}.json`;

async function readIndex(env, book) {
  if (!book) return {};
  const obj = await env.AUDIO.get(indexKey(book));
  if (!obj) return {};
  try { return JSON.parse(await obj.text()); } catch { return {}; }
}

async function writeIndex(env, book, index) {
  if (!book) return;
  await env.AUDIO.put(indexKey(book), JSON.stringify(index), {
    httpMetadata: { contentType: 'application/json' },
  });
}

async function exists(env, path) {
  return (await env.AUDIO.get(path)) !== null;
}

function dayOf(env) {
  const now = env.NOW ? env.NOW() : Date.now();
  return new Date(now).toISOString().slice(0, 10);
}

async function readUsage(env, day) {
  const obj = await env.AUDIO.get(usageKey(day));
  if (!obj) return 0;
  try { return Number(JSON.parse(await obj.text()).chars) || 0; } catch { return 0; }
}

async function writeUsage(env, day, chars) {
  await env.AUDIO.put(usageKey(day), JSON.stringify({ day, chars }), {
    httpMetadata: { contentType: 'application/json' },
  });
}

// Who is asking, as a short opaque id. The app sends a random install id in the body; without it
// the connecting address is used, and without that everyone shares "anon". The raw value is never
// stored, only the first 16 hex chars of its SHA-256.
export async function userIdOf(body, request) {
  const given = typeof body?.client === 'string' && /^[A-Za-z0-9_-]{8,64}$/.test(body.client) ? body.client : '';
  const ip = request?.headers?.get?.('cf-connecting-ip') || '';
  const raw = given ? `c:${given}` : ip ? `ip:${ip}` : 'anon';
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(raw));
  return [...new Uint8Array(digest)].map(b => b.toString(16).padStart(2, '0')).join('').slice(0, 16);
}

async function readUserUsage(env, day, who) {
  const obj = await env.AUDIO.get(userUsageKey(day, who));
  if (!obj) return 0;
  try { return Number(JSON.parse(await obj.text()).chars) || 0; } catch { return 0; }
}

async function writeUserUsage(env, day, who, chars) {
  await env.AUDIO.put(userUsageKey(day, who), JSON.stringify({ day, chars }), {
    httpMetadata: { contentType: 'application/json' },
  });
}

// First cached file for this key, whichever provider extension it was generated with.
async function findExisting(env, voice, key, exts) {
  for (const ext of exts) {
    const path = audioPath(voice, key, ext);
    if (await exists(env, path)) return { path, ext };
  }
  return null;
}

function base64Bytes(b64) {
  if (!b64) return null;
  try {
    if (typeof atob === 'function') {
      const s = atob(b64);
      const out = new Uint8Array(s.length);
      for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
      return out;
    }
    if (typeof Buffer !== 'undefined') return new Uint8Array(Buffer.from(b64, 'base64'));
  } catch { return null; }
  return null;
}

// Production provider call. Tests inject env.TTS and never reach this.
async function callProvider(env, provider, { text, voice }) {
  if (provider.name !== 'inworld') return { status: 501 };
  if (!env.INWORLD_API_KEY) return { status: 401 };
  let res;
  try {
    res = await fetch('https://api.inworld.ai/tts/v1/voice', {
      method: 'POST',
      headers: {
        authorization: `Basic ${env.INWORLD_API_KEY}`,
        'content-type': 'application/json',
      },
      body: JSON.stringify(inworldBody(text, voice, provider)),
    });
  } catch {
    return { status: 503 };
  }
  if (res.status !== 200) return { status: res.status };
  let json;
  try { json = await res.json(); } catch { return { status: 502 }; }
  const body = base64Bytes(json.audioContent);
  if (!body) return { status: 502 };
  return {
    status: 200,
    body,
    chars: json.usage?.processedCharactersCount ?? text.length,
    timings: parseTimings(json.timestampInfo),
  };
}

// One provider attempt with the spec's pacing: 429 -> backoff 1/2/4/8 s, three attempts, then switch.
const BACKOFFS = [1000, 2000, 4000, 8000];

async function synthesize(env, providers, text, voice, settings) {
  for (const provider of providers) {
    for (let attempt = 1; attempt <= 3; attempt++) {
      let res;
      try {
        res = env.TTS
          ? await env.TTS(provider, { text, voice, settings })
          : await callProvider(env, provider, { text, voice, settings });
      } catch {
        res = { status: 503 };
      }
      if (res && res.status === 200 && res.body) {
        return { ok: true, body: res.body, provider: provider.name, chars: res.chars, timings: res.timings ?? null };
      }
      if (res && res.status === 429) {
        const wait = BACKOFFS[Math.min(attempt - 1, BACKOFFS.length - 1)];
        if (env.SLEEP) await env.SLEEP(wait);
        continue;
      }
      break; // a non-429 failure is not retried on the same provider
    }
  }
  return { ok: false };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === '/health') {
      return Response.json({ ok: true });
    }

    // GET /manifest?book=ID&page=N -> which paragraphs the cache already holds for that page
    if (url.pathname === '/manifest' && request.method === 'GET') {
      const book = url.searchParams.get('book');
      const page = url.searchParams.get('page');
      if (!book || page === null) return Response.json({ error: 'book and page required' }, { status: 400 });
      const index = await readIndex(env, book);
      const entries = index[page] || [];
      const paragraphs = [];
      for (const e of entries) {
        const ext = e.ext ?? 'mp3';
        paragraphs.push({ id: e.id, key: e.key, ext, present: await exists(env, audioPath(e.voice || 'v', e.key, ext)) });
      }
      return Response.json({ book, page, paragraphs });
    }

    // POST /enqueue {book?, page?, voice, provider?, settings?|rate/pitch/style/lang/model, paragraphs:[{id,text}]}
    if (url.pathname === '/enqueue' && request.method === 'POST') {
      let body;
      try { body = await request.json(); } catch { return Response.json({ error: 'bad json' }, { status: 400 }); }
      const { book, page, voice } = body;
      if (!voice || !Array.isArray(body.paragraphs) || body.paragraphs.length === 0) {
        return Response.json({ error: 'voice and paragraphs required' }, { status: 400 });
      }
      const settings = body.settings ?? settingsString(
        body.rate ?? 1, body.pitch ?? 0, body.style ?? '', body.lang ?? '', body.model ?? '');
      let providers = (env.PROVIDERS ?? []).filter(Boolean);
      if (body.provider) providers = providers.filter(p => p.name === body.provider);
      const index = await readIndex(env, book);
      const bucket = index[String(page ?? '')] || [];
      const results = [];

      const off = env.TTS_OFF === '1';
      const cap = Number(env.DAILY_CHAR_CAP ?? DEFAULT_DAILY_CHAR_CAP);
      const day = dayOf(env);
      let used = await readUsage(env, day);
      const who = await userIdOf(body, request);
      const userCap = Number(env.USER_DAILY_CHAR_CAP ?? DEFAULT_USER_DAILY_CHAR_CAP);
      let userUsed = await readUserUsage(env, day, who);
      const exts = [...new Set(providers.map(p => extOf(p.name)).concat('mp3'))];

      for (const p of body.paragraphs.slice(0, MAX_PER_REQUEST)) {
        const key = await keyOf(voice, settings, p.text);
        const found = await findExisting(env, voice, key, exts);
        let ext = found ? found.ext : extOf(providers[0]?.name);
        let status = found ? 'cached' : 'missing';
        if (!found) {
          if (off) {
            status = 'off';                      // the switch wins over everything
          } else if (p.text.length > INWORLD_MAX_CHARS) {
            status = 'too_long';                 // never split: see INWORLD_MAX_CHARS
          } else if (userUsed + p.text.length > userCap) {
            status = 'user_capped';              // this install's share for today is spent; others unaffected
          } else if (used + p.text.length > cap) {
            status = 'capped';                   // daily ceiling: stop, do not spend the last credit
          } else {
            const out = await synthesize(env, providers, p.text, voice, settings);
            if (out.ok) {
              ext = extOf(out.provider);
              await env.AUDIO.put(audioPath(voice, key, ext), out.body, {
                httpMetadata: { contentType: contentTypeOf(ext) },
              });
              if (out.timings) {
                await env.AUDIO.put(timingsPath(voice, key), JSON.stringify(out.timings), {
                  httpMetadata: { contentType: 'application/json' },
                });
              }
              used += out.chars ?? p.text.length;
              userUsed += out.chars ?? p.text.length;
              await writeUsage(env, day, used);
              await writeUserUsage(env, day, who, userUsed);
              status = 'generated';
            } else {
              status = 'failed';
            }
          }
        }
        if (status === 'cached' || status === 'generated') {
          const entry = { id: p.id, key, voice, ext };
          const at = bucket.findIndex(x => x.id === p.id);
          if (at >= 0) bucket[at] = entry; else bucket.push(entry);
        }
        results.push({ id: p.id, key, ext, status });
      }
      if (book) {
        index[String(page ?? '')] = bucket;
        await writeIndex(env, book, index);
      }
      return Response.json({ results, used, cap, userUsed, userCap });
    }

    // GET /timings?voice=..&key=.. -> stored word timings for one paragraph, 404 when absent
    if (url.pathname === '/timings' && request.method === 'GET') {
      const voice = url.searchParams.get('voice');
      const key = url.searchParams.get('key');
      if (!voice || !key) return Response.json({ error: 'voice and key required' }, { status: 400 });
      const obj = await env.AUDIO.get(timingsPath(voice, key));
      if (!obj) return new Response('not found', { status: 404 });
      return new Response(obj.body, {
        headers: { 'content-type': 'application/json', 'cache-control': 'public, max-age=31536000, immutable' },
      });
    }

    // GET /audio/{voice}/{aa}/{key}.{ext} -> bytes from R2 (no Worker-side transformation)
    if (url.pathname.startsWith('/audio/') && request.method === 'GET') {
      const path = url.pathname.slice(1);
      const obj = await env.AUDIO.get(path);
      if (!obj) return new Response('not found', { status: 404 });
      const ext = path.slice(path.lastIndexOf('.') + 1);
      return new Response(obj.body, {
        headers: {
          'content-type': obj.httpMetadata?.contentType ?? contentTypeOf(ext),
          'cache-control': 'public, max-age=31536000, immutable',
        },
      });
    }

    return new Response('not found', { status: 404 });
  },
};
