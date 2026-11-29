// Pages for search engines, rendered on the server (the app itself is a
// client-side SPA that crawlers see as an empty shell):
//   /accordi-chitarra/<chord>      chord dictionary (diagrams, notes, tips)   · /en/guitar-chords/<chord>
//   /accordi/<artist>/<song>       a song's harmony: key, capo, chords per section, easy version
//                                  (no lyrics: those belong to their authors) · /en/chords/<artist>/<song>
//   /accordatore /metronomo /trasporre-accordi /corsi/<id>                  · /en/tuner …
//   /sitemap.xml /robots.txt
// Song pages are created when someone opens a song in the app (saveSongPage).
import courseData from '../lib/courses.json';
import { chordIntervals, chordNotes, detectKey, formatChord, formatKey, parseChord, parseKey, prefersFlats, shapeDifficulty, simplifyChord, transposeChord, type Chord } from '../lib/music';
import { pianoNotes, TUNINGS, voicings, type Voicing } from '../lib/voicings';
import { importText, parseChordPro, type Section } from '../lib/chordpro';
import { changesPerLine, chordsDifficulty } from '../lib/difficulty';
import type { FetchedSong } from '../lib/sources';

export type Lang = 'it' | 'en';
export const ORIGIN = 'https://chords.justapps.it';

export interface SeoKV {
  get(key: string, type: 'json'): Promise<any>;
  put(key: string, value: string, opts?: { expirationTtl?: number }): Promise<void>;
  list(opts: { prefix: string; cursor?: string; limit?: number }): Promise<{ keys: { name: string }[]; list_complete: boolean; cursor?: string }>;
}

// ------------------------------------------------------------------ names

const esc = (s: string) => s.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);

export function slugify(s: string): string {
  return s
    .normalize('NFKD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/&/g, ' and ')
    .replace(/['’`]/g, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 60)
    .replace(/-+$/, '');
}

const FLAT_PCS = new Set([3, 8, 10]);
const ROOT_SLUG: Record<Lang, string[]> = {
  it: ['do', 'do-diesis', 're', 'mi-bemolle', 'mi', 'fa', 'fa-diesis', 'sol', 'la-bemolle', 'la', 'si-bemolle', 'si'],
  en: ['c', 'c-sharp', 'd', 'e-flat', 'e', 'f', 'f-sharp', 'g', 'a-flat', 'a', 'b-flat', 'b'],
};
const ROOT_LONG: Record<Lang, string[]> = {
  it: ['Do', 'Do diesis', 'Re', 'Mi bemolle', 'Mi', 'Fa', 'Fa diesis', 'Sol', 'La bemolle', 'La', 'Si bemolle', 'Si'],
  en: ['C', 'C sharp', 'D', 'E flat', 'E', 'F', 'F sharp', 'G', 'A flat', 'A', 'B flat', 'B'],
};

interface Quality {
  s: string;
  slug: Record<Lang, string>;
  name: Record<Lang, string>;
}
export const QUALITIES: Quality[] = [
  { s: '', slug: { it: 'maggiore', en: 'major' }, name: { it: 'maggiore', en: 'major' } },
  { s: 'm', slug: { it: 'minore', en: 'minor' }, name: { it: 'minore', en: 'minor' } },
  { s: '7', slug: { it: 'settima', en: '7' }, name: { it: 'settima', en: 'seventh' } },
  { s: 'm7', slug: { it: 'minore-settima', en: 'minor-7' }, name: { it: 'minore settima', en: 'minor seventh' } },
  { s: 'maj7', slug: { it: 'settima-maggiore', en: 'major-7' }, name: { it: 'settima maggiore', en: 'major seventh' } },
  { s: 'sus2', slug: { it: 'sus2', en: 'sus2' }, name: { it: 'sus2 (seconda sospesa)', en: 'sus2 (suspended second)' } },
  { s: 'sus4', slug: { it: 'sus4', en: 'sus4' }, name: { it: 'sus4 (quarta sospesa)', en: 'sus4 (suspended fourth)' } },
  { s: '7sus4', slug: { it: '7sus4', en: '7sus4' }, name: { it: 'settima sus4', en: 'seventh sus4' } },
  { s: 'add9', slug: { it: 'add9', en: 'add9' }, name: { it: 'add9 (nona aggiunta)', en: 'add9 (added ninth)' } },
  { s: '6', slug: { it: 'sesta', en: '6' }, name: { it: 'sesta', en: 'sixth' } },
  { s: 'm6', slug: { it: 'minore-sesta', en: 'minor-6' }, name: { it: 'minore sesta', en: 'minor sixth' } },
  { s: '9', slug: { it: 'nona', en: '9' }, name: { it: 'nona', en: 'ninth' } },
  { s: 'm9', slug: { it: 'minore-nona', en: 'minor-9' }, name: { it: 'minore nona', en: 'minor ninth' } },
  { s: 'dim', slug: { it: 'diminuito', en: 'diminished' }, name: { it: 'diminuito', en: 'diminished' } },
  { s: 'dim7', slug: { it: 'diminuito-settima', en: 'diminished-7' }, name: { it: 'settima diminuita', en: 'diminished seventh' } },
  { s: 'm7b5', slug: { it: 'semidiminuito', en: 'half-diminished' }, name: { it: 'semidiminuito (m7b5)', en: 'half-diminished (m7b5)' } },
  { s: 'aug', slug: { it: 'aumentato', en: 'augmented' }, name: { it: 'aumentato', en: 'augmented' } },
  { s: '5', slug: { it: 'quinta', en: '5' }, name: { it: 'power chord (quinta)', en: 'power chord (fifth)' } },
];

const flats = (c: Chord) => FLAT_PCS.has(c.root);
/** "Cm" / "Dom": the symbol in the page's notation. */
export const sym = (c: Chord, lang: Lang, f = flats(c)) => formatChord(c, lang, f);
const longName = (c: Chord, lang: Lang) => {
  const q = QUALITIES.find((x) => x.s === c.suffix);
  return `${ROOT_LONG[lang][c.root]}${q ? ' ' + q.name[lang] : c.suffix}`;
};
export const chordSlug = (c: Chord, lang: Lang) => {
  const q = QUALITIES.find((x) => x.s === c.suffix);
  return q && c.bass === undefined ? `${ROOT_SLUG[lang][c.root]}-${q.slug[lang]}` : null;
};
function chordFromSlug(slug: string, lang: Lang): Chord | null {
  for (let pc = 11; pc >= 0; pc--) {
    const r = ROOT_SLUG[lang][pc];
    if (!slug.startsWith(r + '-')) continue;
    const q = QUALITIES.find((x) => x.slug[lang] === slug.slice(r.length + 1));
    if (q) return { root: pc, suffix: q.s };
  }
  return null;
}
const DICT: Record<Lang, string> = { it: '/accordi-chitarra', en: '/en/guitar-chords' };
const SONGS: Record<Lang, string> = { it: '/accordi', en: '/en/chords' };
const chordHref = (c: Chord, lang: Lang) => {
  const s = chordSlug(c, lang);
  return s ? `${DICT[lang]}/${s}` : null;
};
/** A chord symbol, linked to its dictionary page when there is one. */
const chordLink = (c: Chord, lang: Lang, label = sym(c, lang)) => {
  const h = chordHref({ ...c, bass: undefined }, lang);
  return h && c.bass === undefined ? `<a href="${h}">${esc(label)}</a>` : esc(label);
};

// --------------------------------------------------------------- diagrams

export function fretSvg(v: Voicing, strings: number, label = ''): string {
  const frets = 4;
  const w = 16 * (strings - 1);
  const h = 18 * frets;
  const x0 = 14;
  const y0 = 16;
  const col = (i: number) => x0 + i * 16;
  const out: string[] = [];
  out.push(`<svg class="fret" viewBox="0 0 ${w + 28} ${h + 24}" width="${(w + 28) * 1.4}" height="${(h + 24) * 1.4}" role="img" aria-label="${esc(label)}">`);
  out.push(v.base === 1 ? `<rect x="${x0}" y="${y0 - 3}" width="${w}" height="3" fill="currentColor"/>` : `<text x="${x0 - 4}" y="${y0 + 12}" text-anchor="end" font-size="10" fill="currentColor">${v.base}</text>`);
  for (let i = 0; i <= frets; i++) out.push(`<line x1="${x0}" x2="${x0 + w}" y1="${y0 + i * 18}" y2="${y0 + i * 18}" stroke="currentColor" stroke-opacity=".35"/>`);
  for (let i = 0; i < strings; i++) out.push(`<line x1="${col(i)}" x2="${col(i)}" y1="${y0}" y2="${y0 + h}" stroke="currentColor" stroke-opacity=".6"/>`);
  if (v.barre) out.push(`<rect x="${col(v.barre.from) - 6}" y="${y0 + (v.barre.fret - v.base) * 18 + 3}" width="${col(v.barre.to) - col(v.barre.from) + 12}" height="12" rx="6" class="dot"/>`);
  v.frets.forEach((f, i) => {
    if (f < 0) out.push(`<text x="${col(i)}" y="${y0 - 6}" text-anchor="middle" font-size="10" fill="currentColor">×</text>`);
    else if (f === 0) out.push(`<circle cx="${col(i)}" cy="${y0 - 9}" r="4" fill="none" stroke="currentColor" stroke-width="1.4"/>`);
    else out.push(`<circle cx="${col(i)}" cy="${y0 + (f - v.base) * 18 + 9}" r="6" class="dot"/>`);
  });
  out.push('</svg>');
  return out.join('');
}

function pianoSvg(c: Chord, label: string): string {
  const { notes, bass } = pianoNotes(c);
  const on = new Set(notes);
  const low = 48;
  const black = (m: number) => [1, 3, 6, 8, 10].includes(m % 12);
  const whites: number[] = [];
  for (let m = low; m < low + 36; m++) if (!black(m)) whites.push(m);
  const W = 11;
  const fill = (m: number, b: boolean) => (on.has(m) ? 'var(--accent)' : m === bass ? 'var(--accent-soft)' : b ? 'var(--fg)' : 'var(--key)');
  const keys = whites.map((m, i) => `<rect x="${i * W}" y="0" width="${W}" height="56" fill="${fill(m, false)}" stroke="var(--line)"/>`);
  for (let m = low; m < low + 36; m++) if (black(m)) keys.push(`<rect x="${whites.indexOf(m - 1) * W + W * 0.68}" y="0" width="${W * 0.64}" height="34" fill="${fill(m, true)}"/>`);
  return `<svg class="piano" viewBox="0 0 ${whites.length * W} 56" width="${whites.length * W * 1.2}" height="${56 * 1.2}" role="img" aria-label="${esc(label)}">${keys.join('')}</svg>`;
}

/** "x32010", low string first. */
const fretText = (v: Voicing) => v.frets.map((f) => (f < 0 ? 'x' : String(f))).join(v.frets.some((f) => f > 9) ? '-' : '');

function chordCard(c: Chord, lang: Lang, link = true): string {
  const v = voicings(c, TUNINGS.standard, 1)[0];
  const name = sym(c, lang);
  const title = link ? chordLink(c, lang, name) : esc(name);
  return `<figure class="card"><figcaption>${title}</figcaption>${v ? fretSvg(v, 6, `${name}: ${fretText(v)}`) : ''}<small>${v ? fretText(v) : ''}</small></figure>`;
}

// ----------------------------------------------------------------- layout

const CSS = `
@font-face{font-family:'Dela Gothic One';src:url(/fonts/dela-gothic-one-latin.woff2) format('woff2');font-display:swap}
:root{--bg:#f5f5f7;--card:#fff;--fg:#1d1d1f;--muted:#6e6e73;--line:#d2d2d7;--accent:#ff5a1f;--accent-soft:#ffc9b3;--key:#fff}
@media (prefers-color-scheme:dark){:root{--bg:#0f0f10;--card:#1c1c1e;--fg:#f5f5f7;--muted:#a1a1a6;--line:#38383a;--accent-soft:#7a3218;--key:#e5e5ea}}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);font:16px/1.55 Inter,system-ui,-apple-system,'Segoe UI',Roboto,sans-serif}
a{color:var(--accent);text-decoration:none}a:hover{text-decoration:underline}
header,main,footer{max-width:960px;margin:0 auto;padding:0 16px}
header{display:flex;flex-wrap:wrap;gap:6px 18px;align-items:center;padding-top:14px;padding-bottom:14px}
header .brand{display:flex;gap:8px;align-items:center;font-weight:800;color:var(--fg);font-size:18px;margin-right:auto}
header nav{display:flex;flex-wrap:wrap;gap:4px 16px;font-size:15px}header nav a{color:var(--fg)}
.btn{display:inline-block;background:var(--accent);color:#fff;border-radius:999px;padding:10px 18px;font-weight:700}.btn:hover{text-decoration:none;opacity:.9}
.btn.ghost{background:transparent;color:var(--accent);border:1.5px solid var(--accent)}
h1{font-size:clamp(28px,5vw,40px);line-height:1.15;letter-spacing:-.5px;margin:18px 0 8px}h2{font-size:22px;margin:32px 0 10px}h3{font-size:17px;margin:18px 0 6px}
.lead{color:var(--muted);font-size:18px;margin:0 0 16px}
.facts{display:flex;flex-wrap:wrap;gap:8px;margin:14px 0;padding:0;list-style:none}.facts li{background:var(--card);border:1px solid var(--line);border-radius:12px;padding:8px 12px}.facts b{display:block;font-size:12px;color:var(--muted);font-weight:600}
.cards{display:flex;flex-wrap:wrap;gap:10px}.card{margin:0;background:var(--card);border:1px solid var(--line);border-radius:14px;padding:10px 12px;text-align:center;min-width:110px}
.card figcaption{font-weight:800;font-size:18px}.card small{display:block;color:var(--muted);font-family:ui-monospace,Menlo,monospace}
svg .dot{fill:var(--accent)}svg.fret{color:var(--fg)}
.prog{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:12px 14px;margin:8px 0}.prog b{display:block;font-size:13px;color:var(--muted)}
.prog span{display:inline-block;font-weight:700;font-size:18px;margin:2px 10px 2px 0}.prog i{color:var(--muted);font-style:normal}
.cta{display:flex;flex-wrap:wrap;gap:10px;margin:20px 0}
table{border-collapse:collapse;width:100%;background:var(--card);border-radius:12px;overflow:hidden;font-size:15px}td,th{border-bottom:1px solid var(--line);padding:7px 10px;text-align:left}th{font-size:13px;color:var(--muted)}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:6px 14px;padding:0;list-style:none}
.wide{overflow-x:auto}
textarea{width:100%;min-height:160px;font:15px/1.5 ui-monospace,Menlo,monospace;background:var(--card);color:var(--fg);border:1px solid var(--line);border-radius:12px;padding:10px}
.row{display:flex;flex-wrap:wrap;gap:10px;align-items:center;margin:10px 0}select,button{font:inherit;padding:8px 12px;border-radius:10px;border:1px solid var(--line);background:var(--card);color:var(--fg)}
pre.out{white-space:pre-wrap;background:var(--card);border:1px solid var(--line);border-radius:12px;padding:10px;min-height:60px;font:15px/1.5 ui-monospace,Menlo,monospace}
.crumbs{font-size:14px;color:var(--muted);margin-top:6px}.crumbs a{color:var(--muted)}
footer{color:var(--muted);font-size:14px;padding-top:36px;padding-bottom:36px}.ticly{font-family:'Dela Gothic One',sans-serif;font-weight:400}
`;

const NAV: Record<Lang, [string, string][]> = {
  it: [['/accordi', 'Canzoni'], ['/accordi-chitarra', 'Accordi'], ['/accordatore', 'Accordatore'], ['/metronomo', 'Metronomo'], ['/trasporre-accordi', 'Trasporre'], ['/corsi', 'Corsi']],
  en: [['/en/chords', 'Songs'], ['/en/guitar-chords', 'Chords'], ['/en/tuner', 'Tuner'], ['/en/metronome', 'Metronome'], ['/en/transpose-chords', 'Transpose'], ['/en/courses', 'Courses']],
};

interface PageOpts {
  lang: Lang;
  path: string;
  alt?: Partial<Record<Lang, string>>;
  title: string;
  desc: string;
  body: string;
  crumbs?: [string, string][];
  ld?: object[];
  script?: string;
}

export function page(o: PageOpts): string {
  const alt = { ...o.alt, [o.lang]: o.path } as Partial<Record<Lang, string>>;
  const links = (['it', 'en'] as Lang[]).filter((l) => alt[l]).map((l) => `<link rel="alternate" hreflang="${l}" href="${ORIGIN}${alt[l]}">`);
  if (alt.it) links.push(`<link rel="alternate" hreflang="x-default" href="${ORIGIN}${alt.it}">`);
  const crumbs = o.crumbs?.length
    ? `<div class="crumbs">${o.crumbs.map(([h, t], i) => (i === o.crumbs!.length - 1 ? esc(t) : `<a href="${h}">${esc(t)}</a>`)).join(' › ')}</div>`
    : '';
  const ld = [...(o.ld ?? [])];
  if (o.crumbs?.length) ld.push({ '@context': 'https://schema.org', '@type': 'BreadcrumbList', itemListElement: o.crumbs.map(([h, t], i) => ({ '@type': 'ListItem', position: i + 1, name: t, item: ORIGIN + h })) });
  const other = o.lang === 'it' ? alt.en : alt.it;
  return `<!doctype html>
<html lang="${o.lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(o.title)}</title>
<meta name="description" content="${esc(o.desc)}">
<link rel="canonical" href="${ORIGIN}${o.path}">
${links.join('\n')}
<meta property="og:type" content="website">
<meta property="og:site_name" content="Just Chords">
<meta property="og:title" content="${esc(o.title)}">
<meta property="og:description" content="${esc(o.desc)}">
<meta property="og:url" content="${ORIGIN}${o.path}">
<meta property="og:image" content="${ORIGIN}/icons/icon-512.png">
<meta property="og:locale" content="${o.lang === 'it' ? 'it_IT' : 'en_US'}">
<meta name="theme-color" content="#f5f5f7" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#0f0f10" media="(prefers-color-scheme: dark)">
<link rel="icon" href="/favicon.ico?v=2" sizes="48x48">
<link rel="icon" href="/favicon.svg?v=2" type="image/svg+xml">
<link rel="apple-touch-icon" href="/icons/icon-180.png?v=2">
<style>${CSS}</style>
${ld.map((x) => `<script type="application/ld+json">${JSON.stringify(x).replace(/</g, '\\u003c')}</script>`).join('\n')}
</head>
<body>
<header><a class="brand" href="/"><img src="/favicon.svg?v=2" alt="" width="28" height="28">Just Chords</a><nav>${NAV[o.lang].map(([h, t]) => `<a href="${h}">${t}</a>`).join('')}${other ? `<a href="${other}" hreflang="${o.lang === 'it' ? 'en' : 'it'}">${o.lang === 'it' ? 'EN' : 'IT'}</a>` : ''}</nav></header>
<main>${crumbs}${o.body}</main>
<footer><a href="https://www.ticly.it">Just × <span class="ticly">ticly</span></a> · Just Chords · <a href="https://www.justapps.it">JustApps</a> · <a href="/#/privacy">Privacy</a> · <a href="/#/terms">${o.lang === 'it' ? 'Termini' : 'Terms'}</a> · info@ticly.it</footer>
${o.script ? `<script>${o.script}</script>` : ''}
</body>
</html>`;
}

const appCta = (lang: Lang, href = '/', label?: string) =>
  `<a class="btn" href="${href}">${esc(label ?? (lang === 'it' ? 'Apri Just Chords' : 'Open Just Chords'))}</a><a class="btn ghost" href="https://github.com/justapps-it/just-chords/releases/latest">${lang === 'it' ? 'App Android' : 'Android app'}</a>`;

// ------------------------------------------------------- chord dictionary

const INTERVAL: Record<Lang, string[]> = {
  it: ['fondamentale', 'nona minore', 'nona', 'terza minore', 'terza maggiore', 'quarta', 'quinta diminuita', 'quinta giusta', 'quinta aumentata', 'sesta', 'settima minore', 'settima maggiore'],
  en: ['root', 'flat ninth', 'ninth', 'minor third', 'major third', 'fourth', 'diminished fifth', 'perfect fifth', 'augmented fifth', 'sixth', 'minor seventh', 'major seventh'],
};

function intervalName(c: Chord, i: number, lang: Lang) {
  if (c.suffix === 'dim7' && i === 9) return lang === 'it' ? 'settima diminuita' : 'diminished seventh';
  if (/sus2|add9|^9|m9/.test(c.suffix) && i === 2) return lang === 'it' ? (c.suffix === 'sus2' ? 'seconda' : 'nona') : c.suffix === 'sus2' ? 'second' : 'ninth';
  return INTERVAL[lang][i];
}

function list(items: string[], lang: Lang) {
  if (items.length < 2) return items.join('');
  return items.slice(0, -1).join(', ') + (lang === 'it' ? ' e ' : ' and ') + items[items.length - 1];
}

function capoTrick(c: Chord): { capo: number; shape: Chord } | null {
  if (shapeDifficulty(c) === 0) return null;
  for (let capo = 1; capo <= 7; capo++) {
    const shape = transposeChord(c, -capo);
    if (shapeDifficulty(shape) === 0) return { capo, shape };
  }
  return null;
}

export function chordPage(slug: string, lang: Lang): string | null {
  const c = chordFromSlug(slug, lang);
  if (!c) return null;
  const other: Lang = lang === 'it' ? 'en' : 'it';
  const name = sym(c, lang);
  const en = sym(c, 'en');
  const both = lang === 'it' && en !== name ? `${name} / ${en}` : name;
  const long = longName(c, lang);
  const notes = chordNotes(c).map((pc) => (lang === 'it' ? ROOT_LONG.it[pc] : ROOT_LONG.en[pc]).replace(' diesis', '#').replace(' bemolle', 'b').replace(' sharp', '#').replace(' flat', 'b'));
  const ints = chordIntervals(c).map((i) => intervalName(c, i, lang));
  const g = voicings(c, TUNINGS.standard, 4);
  const u = voicings(c, TUNINGS.ukulele, 2);
  const first = g[0];
  const trick = capoTrick(c);
  const simple = simplifyChord(c);
  const isSimple = formatChord(simple) === formatChord(c);
  const sameRoot = QUALITIES.filter((q) => q.s !== c.suffix).map((q) => ({ root: c.root, suffix: q.s }));
  const near = [transposeChord(c, -1), transposeChord(c, 1), transposeChord(c, -2), transposeChord(c, 2)];
  const key = { tonic: c.root, minor: /^m(?!aj)/.test(c.suffix) };
  const family = key.minor
    ? [{ root: c.root, suffix: 'm' }, { root: (c.root + 3) % 12, suffix: '' }, { root: (c.root + 5) % 12, suffix: 'm' }, { root: (c.root + 7) % 12, suffix: 'm' }, { root: (c.root + 8) % 12, suffix: '' }, { root: (c.root + 10) % 12, suffix: '' }]
    : [{ root: c.root, suffix: '' }, { root: (c.root + 2) % 12, suffix: 'm' }, { root: (c.root + 4) % 12, suffix: 'm' }, { root: (c.root + 5) % 12, suffix: '' }, { root: (c.root + 7) % 12, suffix: '' }, { root: (c.root + 9) % 12, suffix: 'm' }];
  const T = lang === 'it';
  const pos = (v: Voicing, i: number) =>
    T
      ? i === 0 ? 'La più facile' : v.barre ? `Barrè al ${v.barre.fret}° tasto` : v.base > 1 ? `Dal ${v.base}° tasto` : 'In prima posizione'
      : i === 0 ? 'Easiest' : v.barre ? `Barre at fret ${v.barre.fret}` : v.base > 1 ? `From fret ${v.base}` : 'Open position';
  const how = first
    ? T
      ? `Sulla chitarra, dalla sesta corda (Mi basso) alla prima: <b>${fretText(first)}</b> (x = corda da non suonare, 0 = corda a vuoto).${first.barre ? ` Serve un barrè al ${first.barre.fret}° tasto.` : ''}`
      : `On guitar, from the sixth string (low E) to the first: <b>${fretText(first)}</b> (x = don’t play that string, 0 = open string).${first.barre ? ` It needs a barre at fret ${first.barre.fret}.` : ''}`
    : '';
  const faq = [
    {
      q: T ? `Come si fa l’accordo di ${long} sulla chitarra?` : `How do you play ${long} on guitar?`,
      a: how.replace(/<[^>]+>/g, ''),
    },
    {
      q: T ? `Quali note ci sono nell’accordo di ${long}?` : `What notes are in the ${long} chord?`,
      a: T ? `${both} è formato da ${list(notes, lang)} (${list(ints, lang)}).` : `${both} is made of ${list(notes, lang)} (${list(ints, lang)}).`,
    },
  ];
  if (trick)
    faq.push({
      q: T ? `C’è un modo più facile per suonare ${name}?` : `Is there an easier way to play ${name}?`,
      a: T
        ? `Sì: metti il capotasto al ${trick.capo}° tasto e suona la forma di ${sym(trick.shape, lang)}.`
        : `Yes: put a capo on fret ${trick.capo} and play the ${sym(trick.shape, lang)} shape.`,
    });
  const body = `
<h1>${T ? `Accordo ${esc(long)} (${esc(both)})` : `${esc(long)} chord (${esc(name)})`}</h1>
<p class="lead">${T ? `Come si suona ${esc(name)} su chitarra, ukulele e pianoforte: diagrammi, note e posizioni.` : `How to play ${esc(name)} on guitar, ukulele and piano: diagrams, notes and positions.`}</p>
<ul class="facts"><li><b>${T ? 'Note' : 'Notes'}</b>${esc(notes.join(' – '))}</li><li><b>${T ? 'Intervalli' : 'Intervals'}</b>${esc(ints.join(', '))}</li>${first ? `<li><b>${T ? 'Chitarra' : 'Guitar'}</b>${fretText(first)}</li>` : ''}</ul>
<h2>${T ? `${esc(name)} sulla chitarra` : `${esc(name)} on guitar`}</h2>
<p>${how}</p>
<div class="cards">${g.map((v, i) => `<figure class="card"><figcaption>${esc(pos(v, i))}</figcaption>${fretSvg(v, 6, `${name}: ${fretText(v)}`)}<small>${fretText(v)}</small></figure>`).join('')}</div>
${trick ? `<h3>${T ? 'Il trucco del capotasto' : 'The capo trick'}</h3><p>${T ? `Se ${esc(name)} è difficile, metti il capotasto al <b>${trick.capo}° tasto</b> e suona la forma di ${chordLink(trick.shape, lang)}: il suono è lo stesso.` : `If ${esc(name)} is hard, put a capo on <b>fret ${trick.capo}</b> and play the ${chordLink(trick.shape, lang)} shape: it sounds the same.`}</p>` : ''}
${!isSimple ? `<p>${T ? `Versione semplificata: ${chordLink(simple, lang)} (stessa base, senza le note aggiunte).` : `Simplified version: ${chordLink(simple, lang)} (same base, without the added notes).`}</p>` : ''}
${u.length ? `<h2>${T ? `${esc(name)} sull’ukulele` : `${esc(name)} on ukulele`}</h2><div class="cards">${u.map((v) => `<figure class="card"><figcaption>${esc(name)}</figcaption>${fretSvg(v, 4, `${name} ukulele: ${fretText(v)}`)}<small>${fretText(v)}</small></figure>`).join('')}</div>` : ''}
<h2>${T ? `${esc(name)} sul pianoforte` : `${esc(name)} on piano`}</h2>
<p>${pianoSvg(c, `${name} piano`)}</p>
<p>${T ? `Suona insieme ${list(notes, lang)}.` : `Play ${list(notes, lang)} together.`}</p>
<h2>${T ? `Accordi che vanno con ${esc(name)}` : `Chords that go with ${esc(name)}`}</h2>
<p>${T ? `Nella tonalità di ${esc(ROOT_LONG.it[c.root])} ${key.minor ? 'minore' : 'maggiore'} trovi anche:` : `In the key of ${esc(ROOT_LONG.en[c.root])} ${key.minor ? 'minor' : 'major'} you also find:`}</p>
<div class="cards">${family.map((x) => chordCard(x, lang)).join('')}</div>
<h2>${T ? 'Altri accordi' : 'More chords'}</h2>
<ul class="grid">${[...sameRoot, ...near].map((x) => `<li>${chordLink(x, lang, longName(x, lang))}</li>`).join('')}</ul>
<h2>${T ? 'Domande frequenti' : 'FAQ'}</h2>
${faq.map((f) => `<h3>${esc(f.q)}</h3><p>${esc(f.a)}</p>`).join('')}
<div class="cta">${appCta(lang, '/#/chords', T ? 'Tutti gli accordi nell’app' : 'All chords in the app')}</div>`;
  return page({
    lang,
    path: `${DICT[lang]}/${slug}`,
    alt: { [other]: `${DICT[other]}/${chordSlug(c, other)}` },
    title: T ? `Accordo ${long} (${both}) chitarra: diagrammi e posizioni | Just Chords` : `${long} chord (${name}) guitar: diagrams and fingerings | Just Chords`,
    desc: T
      ? `Come fare l’accordo di ${long} (${both}) su chitarra, ukulele e pianoforte: ${first ? fretText(first) + ', ' : ''}note ${list(notes, lang)}, diagrammi, barrè e capotasto.`
      : `How to play the ${long} chord (${name}) on guitar, ukulele and piano: ${first ? fretText(first) + ', ' : ''}notes ${list(notes, lang)}, diagrams, barre and capo.`,
    crumbs: [['/', 'Just Chords'], [DICT[lang], T ? 'Accordi per chitarra' : 'Guitar chords'], [`${DICT[lang]}/${slug}`, name]],
    ld: [{ '@context': 'https://schema.org', '@type': 'FAQPage', mainEntity: faq.map((f) => ({ '@type': 'Question', name: f.q, acceptedAnswer: { '@type': 'Answer', text: f.a } })) }],
    body,
  });
}

export function dictionaryIndex(lang: Lang): string {
  const T = lang === 'it';
  const rows = ROOT_LONG[lang].map((_, pc) => `<tr><th>${esc(ROOT_LONG[lang][pc])}</th>${QUALITIES.map((q) => `<td>${chordLink({ root: pc, suffix: q.s }, lang)}</td>`).join('')}</tr>`);
  const body = `
<h1>${T ? 'Accordi per chitarra' : 'Guitar chords'}</h1>
<p class="lead">${T ? 'Tutti gli accordi con diagrammi per chitarra, ukulele e pianoforte: maggiori, minori, settime, sus, diminuiti e aumentati, in notazione italiana (Do Re Mi) e inglese (C D E).' : 'Every chord with guitar, ukulele and piano diagrams: major, minor, sevenths, sus, diminished and augmented.'}</p>
<h2>${T ? 'Gli accordi per iniziare' : 'Chords to start with'}</h2>
<div class="cards">${['Em', 'Am', 'C', 'G', 'D', 'E', 'A', 'Dm', 'F'].map((s) => chordCard(parseChord(s)!, lang)).join('')}</div>
<h2>${T ? 'Tutti gli accordi' : 'All chords'}</h2>
<div class="wide"><table><tr><th></th>${QUALITIES.map((q) => `<th>${esc(q.s || (T ? 'magg.' : 'maj'))}</th>`).join('')}</tr>${rows.join('')}</table></div>
<div class="cta">${appCta(lang)}</div>`;
  return page({
    lang,
    path: DICT[lang],
    alt: { [lang === 'it' ? 'en' : 'it']: DICT[lang === 'it' ? 'en' : 'it'] },
    title: T ? 'Accordi per chitarra: tutti i diagrammi (Do Re Mi e C D E) | Just Chords' : 'Guitar chords: every chord diagram | Just Chords',
    desc: T ? 'Dizionario degli accordi per chitarra, ukulele e pianoforte con diagrammi, note, barrè e trucchi del capotasto. Notazione italiana e inglese.' : 'Chord dictionary for guitar, ukulele and piano with diagrams, notes, barre shapes and capo tricks.',
    crumbs: [['/', 'Just Chords'], [DICT[lang], T ? 'Accordi per chitarra' : 'Guitar chords']],
    body,
  });
}

// ----------------------------------------------------------------- songs

export interface SongPage {
  t: string;
  a: string;
  src: string;
  source: string;
  key?: string;
  /** Capo of the source arrangement. */
  capo: number;
  /** Capo that makes the shapes easiest. */
  best: number;
  level: 1 | 2 | 3;
  score: number;
  sections: { n: string; k: Section['kind']; c: string[] }[];
  at: number;
}

const KIND: Record<Lang, Record<Section['kind'], string>> = {
  it: { verse: 'Strofa', chorus: 'Ritornello', bridge: 'Bridge', tab: 'Tab', other: 'Parte' },
  en: { verse: 'Verse', chorus: 'Chorus', bridge: 'Bridge', tab: 'Tab', other: 'Part' },
};

/** The harmony of a fetched song: chords per section, without the words. */
export function songSummary(s: FetchedSong, now = Date.now()): SongPage | null {
  const parsed = parseChordPro(importText(s.text, { title: s.title, artist: s.artist, url: s.url }));
  const all: Chord[] = [];
  const sections: SongPage['sections'] = [];
  const seen = new Set<string>();
  for (const sec of parsed.sections) {
    if (sec.kind === 'tab') continue;
    const seq: string[] = [];
    for (const l of sec.lines) {
      const syms = l.type === 'lyric' ? l.parts.map((p) => p.chord).filter(Boolean) : l.type === 'chords' ? l.chords : [];
      for (const x of syms) {
        const c = parseChord(x!);
        if (!c) continue;
        all.push(c);
        const f = formatChord(c);
        if (seq[seq.length - 1] !== f) seq.push(f);
      }
    }
    if (!seq.length) continue;
    const n = (sec.label ?? '').replace(/[[\]{}:]/g, '').trim().slice(0, 40);
    const base = n.replace(/\s*\d+$/, '').toLowerCase() || sec.kind;
    // "Verse 2" with the chords of "Verse 1" (or the start of them) adds nothing.
    const text = seq.join(' ');
    if ([...seen].some((x) => x.startsWith(base + '|') && (x.slice(base.length + 1) + ' ').startsWith(text + ' '))) continue;
    seen.add(base + '|' + text);
    sections.push({ n, k: sec.kind, c: seq.slice(0, 64) });
  }
  if (all.length < 2 || !sections.length) return null;
  const d = chordsDifficulty(all, changesPerLine(parsed));
  const key = s.key && parseKey(s.key) ? s.key : (() => {
    const k = detectKey(all);
    return k ? formatKey(k) : undefined;
  })();
  return { t: s.title.slice(0, 120), a: s.artist.slice(0, 120), src: s.url, source: s.source, key, capo: s.capo ?? parsed.capo ?? 0, best: d.capo, level: d.level, score: d.score, sections: sections.slice(0, 24), at: now };
}

export const songPath = (lang: Lang, artist: string, title: string) => `${SONGS[lang]}/${slugify(artist) || 'artista'}/${slugify(title) || 'canzone'}`;

/** Called when the app opens a song: keeps (or refreshes) its public harmony page. */
export async function saveSongPage(kv: SeoKV, s: FetchedSong): Promise<void> {
  const p = songSummary(s);
  if (!p) return;
  const as = slugify(p.a);
  const ts = slugify(p.t);
  if (!as || !ts) return;
  const k = `s:${as}/${ts}`;
  const old = (await kv.get(k, 'json')) as SongPage | null;
  // Keep the first version, unless it is old or poorer than this one.
  if (old && Date.now() - old.at < 30 * 86400e3 && old.sections.length >= p.sections.length) return;
  await kv.put(k, JSON.stringify(p));
  const ak = `a:${as}`;
  const artist = ((await kv.get(ak, 'json')) as { a: string; songs: [string, string][] } | null) ?? { a: p.a, songs: [] };
  if (!artist.songs.some(([slug]) => slug === ts)) {
    artist.songs.push([ts, p.t]);
    artist.songs.sort((x, y) => x[1].localeCompare(y[1]));
    await kv.put(ak, JSON.stringify(artist));
  }
}

/** "A B C A B C A B" → "A B C ×3"-style rows, so long sections stay readable. */
export function compress(seq: string[]): { cells: string[]; times: number }[] {
  const out: { cells: string[]; times: number }[] = [];
  let i = 0;
  while (i < seq.length) {
    let best = { len: 1, times: 1 };
    for (let len = 1; len <= 8 && i + len <= seq.length; len++) {
      let times = 1;
      while (i + (times + 1) * len <= seq.length && seq.slice(i + times * len, i + (times + 1) * len).join() === seq.slice(i, i + len).join()) times++;
      if (times > 1 && times * len > best.times * best.len) best = { len, times };
    }
    out.push({ cells: seq.slice(i, i + best.len), times: best.times });
    i += best.len * best.times;
  }
  // Merge single cells that don't repeat into rows of up to 8.
  const merged: { cells: string[]; times: number }[] = [];
  for (const r of out) {
    const last = merged[merged.length - 1];
    if (r.times === 1 && last && last.times === 1 && last.cells.length + r.cells.length <= 8) last.cells.push(...r.cells);
    else merged.push({ cells: [...r.cells], times: r.times });
  }
  return merged;
}

const SECTION_WORDS: [RegExp, Record<Lang, string>][] = [
  [/^(pre[- ]?chorus|pre[- ]?ritornello|prechorus)/i, { it: 'Pre-ritornello', en: 'Pre-chorus' }],
  [/^(post[- ]?chorus)/i, { it: 'Post-ritornello', en: 'Post-chorus' }],
  [/^(verse|strofa|vers)/i, { it: 'Strofa', en: 'Verse' }],
  [/^(chorus|ritornello|rit\.?|refrain)/i, { it: 'Ritornello', en: 'Chorus' }],
  [/^(bridge|ponte)/i, { it: 'Bridge', en: 'Bridge' }],
  [/^(intro|introduzione)/i, { it: 'Intro', en: 'Intro' }],
  [/^(outro|finale|coda|ending)/i, { it: 'Finale', en: 'Outro' }],
  [/^(solo|assolo)/i, { it: 'Assolo', en: 'Solo' }],
  [/^(interlude|interludio|instrumental|strumentale)/i, { it: 'Strumentale', en: 'Instrumental' }],
];
/** "Verse 2" → "Strofa 2" on Italian pages, "Ritornello" → "Chorus" on English ones. */
export function sectionName(n: string, lang: Lang): string {
  for (const [re, t] of SECTION_WORDS) {
    const m = re.exec(n);
    if (m) return t[lang] + n.slice(m[0].length).replace(/^\s*[:.-]?\s*/, (x) => (x.trim() ? ' ' : x ? ' ' : ''));
  }
  return n;
}

const LEVEL: Record<Lang, string[]> = { it: ['', 'Principiante', 'Intermedio', 'Avanzato'], en: ['', 'Beginner', 'Intermediate', 'Advanced'] };

export function songPage(p: SongPage, lang: Lang): string {
  const T = lang === 'it';
  const other: Lang = T ? 'en' : 'it';
  const path = songPath(lang, p.a, p.t);
  const chords = [...new Map(p.sections.flatMap((s) => s.c).map((x) => [x, parseChord(x)!] as const).filter(([, c]) => c)).values()];
  // The key of the chords as written; with a capo the song sounds higher.
  const written = detectKey(p.sections.flatMap((s) => s.c).map((x) => parseChord(x)).filter(Boolean) as Chord[]);
  const given = p.key ? parseKey(p.key) : null;
  const key = given ? { tonic: (given.tonic - p.capo + 12) % 12, minor: given.minor } : written;
  const sounding = p.capo && key ? { tonic: (key.tonic + p.capo) % 12, minor: key.minor } : null;
  const f = key ? prefersFlats(key) : false;
  const show = (c: Chord) => formatChord(c, lang, f || flats(c));
  const keyName = key ? formatKey(key, lang) : null;
  const shapes = p.best ? chords.map((c) => transposeChord(c, -p.best)) : [];
  const simple = [...new Map(chords.map((c) => simplifyChord(c)).map((c) => [formatChord(c), c] as const)).values()];
  const hasSimple = simple.length < chords.length || simple.some((c, i) => formatChord(c) !== formatChord(chords[i] ?? c));
  const share = `/share?url=${encodeURIComponent(p.src)}`;
  const srcName = p.source === 'ug' ? 'Ultimate Guitar' : 'Accordi e Spartiti';
  const kinds: Record<string, number> = {};
  const secs = p.sections.map((s) => {
    const label = sectionName(s.n, lang) || KIND[lang][s.k];
    kinds[label] = (kinds[label] ?? 0) + 1;
    const rows = compress(s.c.map((x) => parseChord(x)).filter(Boolean).map((c) => show(c!)));
    return `<div class="prog"><b>${esc(label)}</b>${rows.map((r) => `${r.cells.map((c) => `<span>${esc(c)}</span>`).join('')}${r.times > 1 ? `<i>×${r.times}</i> ` : ''}`).join('<br>')}</div>`;
  });
  const hard = chords.filter((c) => shapeDifficulty(c) >= 2);
  const tips: string[] = [];
  if (p.best && p.best !== p.capo)
    tips.push(T ? `Con il <b>capotasto al ${p.best}° tasto</b> suoni tutto con forme facili: ${shapes.map((c) => chordLink(c, lang, formatChord(c, lang))).join(' ')}.` : `With a <b>capo on fret ${p.best}</b> you play everything with easy shapes: ${shapes.map((c) => chordLink(c, lang, formatChord(c, lang))).join(' ')}.`);
  if (p.capo) tips.push(T ? `La versione originale usa il capotasto al ${p.capo}° tasto${sounding ? `: con queste forme suona in ${esc(formatKey(sounding, lang))}` : ''}. Senza capotasto suona ${p.capo} ${p.capo > 1 ? 'semitoni' : 'semitono'} più in basso.` : `The original arrangement uses a capo on fret ${p.capo}${sounding ? `: with these shapes it sounds in ${esc(formatKey(sounding, lang))}` : ''}. Without a capo it is ${p.capo} semitone${p.capo > 1 ? 's' : ''} lower.`);
  if (hard.length) tips.push(T ? `Gli accordi più difficili sono ${hard.map((c) => chordLink(c, lang, show(c))).join(', ')}: esercita prima il cambio verso questi.` : `The hardest chords are ${hard.map((c) => chordLink(c, lang, show(c))).join(', ')}: practise the change into them first.`);
  if (hasSimple) tips.push(T ? `Versione facile: ${simple.map((c) => chordLink(c, lang, show(c))).join(' ')}.` : `Easy version: ${simple.map((c) => chordLink(c, lang, show(c))).join(' ')}.`);
  const title = T ? `${p.t} accordi – ${p.a}` : `${p.t} chords – ${p.a}`;
  const body = `
<h1>${esc(p.t)} <span style="color:var(--muted)">${T ? 'accordi' : 'chords'}</span></h1>
<p class="lead">${esc(p.a)} · ${T ? 'accordi per chitarra, ukulele e pianoforte' : 'chords for guitar, ukulele and piano'}</p>
<ul class="facts">${keyName ? `<li><b>${T ? 'Tonalità' : 'Key'}</b>${esc(keyName)}${sounding ? `<small> (${T ? 'suona in' : 'sounds in'} ${esc(formatKey(sounding, lang))})</small>` : ''}</li>` : ''}<li><b>${T ? 'Capotasto consigliato' : 'Suggested capo'}</b>${p.best ? (T ? `${p.best}° tasto` : `fret ${p.best}`) : T ? 'nessuno' : 'none'}</li><li><b>${T ? 'Difficoltà' : 'Difficulty'}</b>${LEVEL[lang][p.level]}</li><li><b>${T ? 'Accordi' : 'Chords'}</b>${chords.length}</li></ul>
<div class="cta"><a class="btn" href="${share}">${T ? 'Apri testo e accordi' : 'Open lyrics and chords'}</a><a class="btn ghost" href="${share}">${T ? 'Impara la canzone' : 'Learn the song'}</a></div>
<h2>${T ? `Gli accordi di ${esc(p.t)}` : `${esc(p.t)} chords`}</h2>
<div class="cards">${chords.map((c) => chordCard(c, lang)).join('')}</div>
<h2>${T ? 'Il giro di accordi' : 'Chord progression'}</h2>
${secs.join('')}
${tips.length ? `<h2>${T ? 'Come suonarla' : 'How to play it'}</h2>${tips.map((t) => `<p>${t}</p>`).join('')}` : ''}
<p>${T ? `In Just Chords puoi trasporla, scegliere il capotasto, vedere testo e accordi insieme, impararla un pezzo alla volta e suonarla in modalità palco. Fonte degli accordi: <a href="${esc(p.src)}" rel="nofollow noopener">${srcName}</a>.` : `In Just Chords you can transpose it, pick a capo, see lyrics and chords together, learn it bit by bit and play it in stage mode. Chords source: <a href="${esc(p.src)}" rel="nofollow noopener">${srcName}</a>.`}</p>
<p><a href="${SONGS[lang]}/${slugify(p.a)}">${T ? `Altre canzoni di ${esc(p.a)}` : `More songs by ${esc(p.a)}`} →</a></p>`;
  return page({
    lang,
    path,
    alt: { [other]: songPath(other, p.a, p.t) },
    title: `${title} | Just Chords`,
    desc: T
      ? `Accordi di ${p.t} di ${p.a}${keyName ? ` in ${keyName}` : ''}: ${chords.slice(0, 6).map(show).join(', ')}. ${p.best ? `Capotasto al ${p.best}° tasto, ` : ''}giro di accordi per strofa e ritornello, diagrammi e versione facile.`
      : `${p.t} by ${p.a} chords${keyName ? ` in ${keyName}` : ''}: ${chords.slice(0, 6).map(show).join(', ')}. ${p.best ? `Capo on fret ${p.best}, ` : ''}progression for verse and chorus, diagrams and easy version.`,
    crumbs: [['/', 'Just Chords'], [SONGS[lang], T ? 'Accordi canzoni' : 'Song chords'], [`${SONGS[lang]}/${slugify(p.a)}`, p.a], [path, p.t]],
    ld: [{ '@context': 'https://schema.org', '@type': 'MusicComposition', name: p.t, composer: { '@type': 'MusicGroup', name: p.a }, musicalKey: keyName ?? undefined, url: ORIGIN + path, inLanguage: lang }],
    body,
  });
}

export function artistPage(slug: string, a: { a: string; songs: [string, string][] }, lang: Lang): string {
  const T = lang === 'it';
  const other: Lang = T ? 'en' : 'it';
  const path = `${SONGS[lang]}/${slug}`;
  const body = `<h1>${esc(a.a)} <span style="color:var(--muted)">${T ? 'accordi' : 'chords'}</span></h1>
<p class="lead">${T ? `Accordi delle canzoni di ${esc(a.a)} per chitarra: tonalità, capotasto, giri di accordi e versioni facili.` : `${esc(a.a)} song chords for guitar: key, capo, progressions and easy versions.`}</p>
<ul class="grid">${a.songs.map(([s, t]) => `<li><a href="${path}/${s}">${esc(t)}</a></li>`).join('')}</ul>`;
  return page({
    lang,
    path,
    alt: { [other]: `${SONGS[other]}/${slug}` },
    title: T ? `${a.a}: accordi delle canzoni | Just Chords` : `${a.a} chords: all songs | Just Chords`,
    desc: T ? `Accordi per chitarra delle canzoni di ${a.a}: ${a.songs.slice(0, 6).map((s) => s[1]).join(', ')}.` : `Guitar chords for songs by ${a.a}: ${a.songs.slice(0, 6).map((s) => s[1]).join(', ')}.`,
    crumbs: [['/', 'Just Chords'], [SONGS[lang], T ? 'Accordi canzoni' : 'Song chords'], [path, a.a]],
    body,
  });
}

export async function listKeys(kv: SeoKV, prefix: string, max = 20000): Promise<string[]> {
  const out: string[] = [];
  let cursor: string | undefined;
  do {
    const r = await kv.list({ prefix, cursor, limit: 1000 });
    out.push(...r.keys.map((k) => k.name.slice(prefix.length)));
    cursor = r.list_complete ? undefined : r.cursor;
  } while (cursor && out.length < max);
  return out;
}

export function songsIndex(artists: { slug: string; a: string; songs: [string, string][] }[], lang: Lang): string {
  const T = lang === 'it';
  const byLetter = new Map<string, typeof artists>();
  for (const a of artists) {
    const l = /^[a-z]/i.test(a.a) ? a.a[0].toUpperCase() : '#';
    byLetter.set(l, [...(byLetter.get(l) ?? []), a]);
  }
  const body = `<h1>${T ? 'Accordi delle canzoni' : 'Song chords'}</h1>
<p class="lead">${T ? 'Tonalità, capotasto consigliato, giro di accordi per strofa e ritornello e versione facile. Testo e accordi insieme, trasposizione e modalità palco nell’app.' : 'Key, suggested capo, progression for verse and chorus and an easy version. Lyrics with chords, transposition and stage mode in the app.'}</p>
<div class="cta">${appCta(lang, '/#/find', T ? 'Cerca una canzone' : 'Find a song')}</div>
${[...byLetter.entries()].sort().map(([l, as]) => `<h2>${l}</h2>${as.map((a) => `<h3><a href="${SONGS[lang]}/${a.slug}">${esc(a.a)}</a></h3><ul class="grid">${a.songs.map(([s, t]) => `<li><a href="${SONGS[lang]}/${a.slug}/${s}">${esc(t)}</a></li>`).join('')}</ul>`).join('')}`).join('')}`;
  return page({
    lang,
    path: SONGS[lang],
    alt: { [T ? 'en' : 'it']: SONGS[T ? 'en' : 'it'] },
    title: T ? 'Accordi canzoni per chitarra: giri, capotasto e versioni facili | Just Chords' : 'Song chords for guitar: progressions, capo and easy versions | Just Chords',
    desc: T ? 'Gli accordi delle canzoni per chitarra con tonalità, capotasto consigliato, giro di accordi e versione facile per principianti.' : 'Song chords for guitar with key, suggested capo, chord progression and an easy version for beginners.',
    crumbs: [['/', 'Just Chords'], [SONGS[lang], T ? 'Accordi canzoni' : 'Song chords']],
    body,
  });
}

// ----------------------------------------------------------------- tools

const TOOL_PATHS = {
  tuner: { it: '/accordatore', en: '/en/tuner' },
  metronome: { it: '/metronomo', en: '/en/metronome' },
  transpose: { it: '/trasporre-accordi', en: '/en/transpose-chords' },
} as const;

const NOTE_FREQ = (midi: number) => (440 * 2 ** ((midi - 69) / 12)).toFixed(2);

export function tunerPage(lang: Lang): string {
  const T = lang === 'it';
  const tunings: [string, string, number[]][] = [
    [T ? 'Chitarra, accordatura standard' : 'Guitar, standard tuning', 'E A D G B E', [40, 45, 50, 55, 59, 64]],
    ['Drop D', 'D A D G B E', [38, 45, 50, 55, 59, 64]],
    [T ? 'Mezzo tono sotto' : 'Half step down', 'Eb Ab Db Gb Bb Eb', [39, 44, 49, 54, 58, 63]],
    ['Open G', 'D G D G B D', [38, 43, 50, 55, 59, 62]],
    ['DADGAD', 'D A D G A D', [38, 45, 50, 55, 57, 62]],
    ['Ukulele', 'G C E A', [67, 60, 64, 69]],
    [T ? 'Basso' : 'Bass', 'E A D G', [28, 33, 38, 43]],
  ];
  const it = ['Do', 'Do#', 'Re', 'Mib', 'Mi', 'Fa', 'Fa#', 'Sol', 'Lab', 'La', 'Sib', 'Si'];
  const body = `<h1>${T ? 'Accordatore online per chitarra' : 'Online guitar tuner'}</h1>
<p class="lead">${T ? 'Accorda chitarra, ukulele e basso con il microfono del telefono o del computer. Gratis, senza pubblicità, l’audio resta sul tuo dispositivo.' : 'Tune your guitar, ukulele and bass with your phone or computer microphone. Free, no ads, the audio stays on your device.'}</p>
<div class="cta">${appCta(lang, '/#/tuner', T ? 'Apri l’accordatore' : 'Open the tuner')}</div>
<h2>${T ? 'Come si usa' : 'How to use it'}</h2>
<ol><li>${T ? 'Apri l’accordatore e consenti l’uso del microfono.' : 'Open the tuner and allow the microphone.'}</li><li>${T ? 'Suona una corda alla volta, lasciandola vibrare.' : 'Play one string at a time and let it ring.'}</li><li>${T ? 'Gira la chiavetta finché l’ago è al centro e la nota diventa verde. Se l’ago è a sinistra la corda è calante (troppo bassa), se è a destra è crescente.' : 'Turn the peg until the needle is centred and the note turns green. Left means flat (too low), right means sharp.'}</li></ol>
<h2>${T ? 'Le accordature più usate' : 'Common tunings'}</h2>
<div class="wide"><table><tr><th>${T ? 'Accordatura' : 'Tuning'}</th><th>${T ? 'Note (dalla corda più grave)' : 'Notes (low to high)'}</th><th>${T ? 'Frequenze (Hz)' : 'Frequencies (Hz)'}</th></tr>
${tunings.map(([n, notes, m]) => `<tr><td>${esc(n)}</td><td>${esc(notes)}${T ? `<br><small>${m.map((x) => it[x % 12]).join(' ')}</small>` : ''}</td><td>${m.map(NOTE_FREQ).join(' · ')}</td></tr>`).join('')}</table></div>
<h2>${T ? 'Domande frequenti' : 'FAQ'}</h2>
<h3>${T ? 'Quali sono le note delle corde della chitarra?' : 'What are the guitar string notes?'}</h3>
<p>${T ? 'Dalla sesta corda (la più grossa) alla prima: Mi, La, Re, Sol, Si, Mi (in inglese E A D G B E).' : 'From the sixth (thickest) string to the first: E A D G B E.'}</p>
<h3>${T ? 'A quale frequenza va il La?' : 'What frequency is A?'}</h3>
<p>${T ? 'Il La di riferimento è 440 Hz: è la quinta corda (La) al quinto tasto della prima, cioè 110 Hz due ottave sotto.' : 'Reference A is 440 Hz; the open fifth string (A) is 110 Hz, two octaves lower.'}</p>
<h3>${T ? 'Serve installare qualcosa?' : 'Do I need to install anything?'}</h3>
<p>${T ? 'No, funziona nel browser. Su Android puoi installare l’app Just Chords, che ha anche metronomo, accordi e corsi.' : 'No, it works in the browser. On Android you can install Just Chords, which also has a metronome, chords and courses.'}</p>`;
  return page({
    lang,
    path: TOOL_PATHS.tuner[lang],
    alt: { [T ? 'en' : 'it']: TOOL_PATHS.tuner[T ? 'en' : 'it'] },
    title: T ? 'Accordatore chitarra online gratis con microfono | Just Chords' : 'Free online guitar tuner with microphone | Just Chords',
    desc: T ? 'Accordatore online gratuito per chitarra, ukulele e basso: usa il microfono, è preciso e senza pubblicità. Accordatura standard, drop D, open G e altre.' : 'Free online tuner for guitar, ukulele and bass: uses your microphone, accurate and ad-free. Standard, drop D, open G and more.',
    crumbs: [['/', 'Just Chords'], [TOOL_PATHS.tuner[lang], T ? 'Accordatore' : 'Tuner']],
    ld: [{ '@context': 'https://schema.org', '@type': 'WebApplication', name: T ? 'Accordatore Just Chords' : 'Just Chords tuner', applicationCategory: 'MusicApplication', operatingSystem: 'Web, Android', offers: { '@type': 'Offer', price: '0', priceCurrency: 'EUR' }, url: ORIGIN + TOOL_PATHS.tuner[lang] }],
    body,
  });
}

export function metronomePage(lang: Lang): string {
  const T = lang === 'it';
  const marks: [string, string, string][] = [
    ['Largo', '40–60', T ? 'molto lento' : 'very slow'],
    ['Adagio', '66–76', T ? 'lento' : 'slow'],
    ['Andante', '76–108', T ? 'a passo d’uomo' : 'walking pace'],
    ['Moderato', '108–120', T ? 'moderato' : 'moderate'],
    ['Allegro', '120–156', T ? 'veloce' : 'fast'],
    ['Presto', '168–200', T ? 'molto veloce' : 'very fast'],
  ];
  const body = `<h1>${T ? 'Metronomo online' : 'Online metronome'}</h1>
<p class="lead">${T ? 'Metronomo gratuito per studiare chitarra e qualsiasi strumento: da 30 a 250 BPM, accento sul primo battito, tap tempo.' : 'Free metronome to practise guitar or any instrument: 30 to 250 BPM, accented downbeat, tap tempo.'}</p>
<div class="cta">${appCta(lang, '/#/metronome', T ? 'Apri il metronomo' : 'Open the metronome')}</div>
<h2>${T ? 'Come studiare con il metronomo' : 'How to practise with a metronome'}</h2>
<p>${T ? 'Parti a una velocità a cui suoni senza errori, anche se è lenta. Quando il passaggio è pulito per tre volte di fila, alza di 5 BPM. È lo stesso metodo delle lezioni di Just Chords, che partono piano e arrivano al tempo originale.' : 'Start at a speed you can play without mistakes, even if slow. When it’s clean three times in a row, go up 5 BPM. It’s the same method as the Just Chords lessons, which start slow and reach the original tempo.'}</p>
<h2>${T ? 'Le indicazioni di tempo' : 'Tempo markings'}</h2>
<table><tr><th>${T ? 'Indicazione' : 'Marking'}</th><th>BPM</th><th></th></tr>${marks.map((m) => `<tr><td>${m[0]}</td><td>${m[1]}</td><td>${esc(m[2])}</td></tr>`).join('')}</table>
<h2>${T ? 'Domande frequenti' : 'FAQ'}</h2>
<h3>${T ? 'Cosa vuol dire BPM?' : 'What does BPM mean?'}</h3><p>${T ? 'Battiti per minuto: 60 BPM è un battito al secondo, 120 BPM due al secondo.' : 'Beats per minute: 60 BPM is one beat per second, 120 BPM two per second.'}</p>`;
  return page({
    lang,
    path: TOOL_PATHS.metronome[lang],
    alt: { [T ? 'en' : 'it']: TOOL_PATHS.metronome[T ? 'en' : 'it'] },
    title: T ? 'Metronomo online gratis (BPM, tap tempo) | Just Chords' : 'Free online metronome (BPM, tap tempo) | Just Chords',
    desc: T ? 'Metronomo online gratuito da 30 a 250 BPM con accento e tap tempo, per studiare chitarra, basso, pianoforte e batteria.' : 'Free online metronome from 30 to 250 BPM with accent and tap tempo, for guitar, bass, piano and drums practice.',
    crumbs: [['/', 'Just Chords'], [TOOL_PATHS.metronome[lang], T ? 'Metronomo' : 'Metronome']],
    ld: [{ '@context': 'https://schema.org', '@type': 'WebApplication', name: T ? 'Metronomo Just Chords' : 'Just Chords metronome', applicationCategory: 'MusicApplication', operatingSystem: 'Web, Android', offers: { '@type': 'Offer', price: '0', priceCurrency: 'EUR' }, url: ORIGIN + TOOL_PATHS.metronome[lang] }],
    body,
  });
}

// A small transposer that runs in the page (no app needed).
const TRANSPOSE_JS = `(function(){
var EN=['C','C#','D','D#','E','F','F#','G','G#','A','A#','B'],ENB=['C','Db','D','Eb','E','F','Gb','G','Ab','A','Bb','B'],
IT=['Do','Do#','Re','Re#','Mi','Fa','Fa#','Sol','Sol#','La','La#','Si'],ITB=['Do','Reb','Re','Mib','Mi','Fa','Solb','Sol','Lab','La','Sib','Si'],
L={C:0,D:2,E:4,F:5,G:7,A:9,B:11,H:11},S={do:0,re:2,mi:4,fa:5,sol:7,la:9,si:11};
var R=/^(Do|DO|Re|RE|Mi|MI|Fa|FA|Sol|SOL|La|LA|Si|SI|[A-H])([#b]?)((?:maj|min|m|M|dim|aug|sus|add|\\+|-|°|\\d|\\(|\\))*)(?:\\/(Do|Re|Mi|Fa|Sol|La|Si|[A-H])([#b]?))?$/;
function pc(r,a){var n=L[r]!==undefined&&r.length===1?L[r]:S[r.toLowerCase()];if(a==='#')n++;if(a==='b')n--;return (n+12)%12}
function nm(n,it,fl){return (it?(fl?ITB:IT):(fl?ENB:EN))[(n+12)%12]}
function tr(tok,k,fl,mode){var m=R.exec(tok);if(!m)return null;var it=mode==='it'||(mode==='same'&&m[1].length>1);
var out=nm(pc(m[1],m[2])+k,it,fl)+m[3];if(m[4])out+='/'+nm(pc(m[4],m[5])+k,it,fl);return out}
function chordLine(l){var t=l.trim().split(/\\s+/).filter(Boolean);if(!t.length)return false;var c=t.filter(function(x){return R.test(x.replace(/[|()]/g,''))});return c.length/t.length>=0.6}
function run(){var k=+document.getElementById('k').value,fl=document.getElementById('f').checked,mode=document.getElementById('n').value;
document.getElementById('out').textContent=document.getElementById('in').value.split('\\n').map(function(l){if(!chordLine(l))return l;
return l.replace(/\\S+/g,function(w){var c=w.replace(/[|()]/g,'');var t=tr(c,k,fl,mode);return t?w.replace(c,t):w})}).join('\\n')}
['in','k','f','n'].forEach(function(id){var e=document.getElementById(id);e.addEventListener('input',run);e.addEventListener('change',run)});run()})();`;

export function transposePage(lang: Lang): string {
  const T = lang === 'it';
  const shapes = ['C', 'G', 'D', 'A', 'E', 'Am', 'Em', 'Dm'].map((s) => parseChord(s)!);
  const rows = Array.from({ length: 7 }, (_, i) => i + 1).map((capo) => `<tr><th>${capo}</th>${shapes.map((c) => `<td>${chordLink(transposeChord(c, capo), lang)}</td>`).join('')}</tr>`);
  const sample = T ? 'Do        Sol       Lam      Fa\nQui va il testo della tua canzone\nDo        Sol       Fa  Do' : 'C         G         Am       F\nYour song lyrics go here\nC         G         F   C';
  const body = `<h1>${T ? 'Trasporre accordi online' : 'Transpose chords online'}</h1>
<p class="lead">${T ? 'Incolla accordi e testo, scegli di quanti semitoni spostarli: il trasportatore cambia solo le righe con gli accordi. Funziona con Do Re Mi e con C D E.' : 'Paste chords and lyrics and pick how many semitones to move them: only the chord lines change. Works with C D E and Do Re Mi.'}</p>
<textarea id="in" aria-label="${T ? 'Accordi da trasporre' : 'Chords to transpose'}">${esc(sample)}</textarea>
<div class="row"><label>${T ? 'Semitoni' : 'Semitones'} <select id="k">${Array.from({ length: 23 }, (_, i) => i - 11).map((k) => `<option value="${k}"${k === 2 ? ' selected' : ''}>${k > 0 ? '+' + k : k}</option>`).join('')}</select></label>
<label>${T ? 'Notazione' : 'Notation'} <select id="n"><option value="same">${T ? 'Come l’originale' : 'Same as input'}</option><option value="it">Do Re Mi</option><option value="en">C D E</option></select></label>
<label><input type="checkbox" id="f"> ${T ? 'Bemolle (♭) invece di diesis (♯)' : 'Flats (♭) instead of sharps (♯)'}</label></div>
<pre class="out" id="out" aria-live="polite"></pre>
<div class="cta">${appCta(lang, '/#/import', T ? 'Salva e trasponi nell’app' : 'Save and transpose in the app')}</div>
<h2>${T ? 'Tabella del capotasto' : 'Capo chart'}</h2>
<p>${T ? 'Con il capotasto al tasto indicato, la forma in alto suona come l’accordo nella tabella.' : 'With a capo on the given fret, the shape at the top sounds like the chord in the table.'}</p>
<div class="wide"><table><tr><th>${T ? 'Capo' : 'Capo'}</th>${shapes.map((c) => `<th>${esc(sym(c, lang))}</th>`).join('')}</tr>${rows.join('')}</table></div>
<h2>${T ? 'Come si traspone una canzone' : 'How to transpose a song'}</h2>
<p>${T ? 'Trasporre vuol dire spostare tutti gli accordi dello stesso numero di semitoni. Se la canzone è troppo alta per la tua voce, scendi di 1 o 2 semitoni; se è troppo bassa, sali. In alternativa usa il capotasto: la tabella sopra mostra quale forma suonare.' : 'Transposing means moving every chord by the same number of semitones. If the song is too high for your voice, go down 1 or 2; if it’s too low, go up. Or use a capo: the chart above shows which shape to play.'}</p>`;
  return page({
    lang,
    path: TOOL_PATHS.transpose[lang],
    alt: { [T ? 'en' : 'it']: TOOL_PATHS.transpose[T ? 'en' : 'it'] },
    title: T ? 'Trasporre accordi online + tabella capotasto | Just Chords' : 'Transpose chords online + capo chart | Just Chords',
    desc: T ? 'Trasportatore di accordi online gratuito: incolla testo e accordi, sposta di semitoni, Do Re Mi o C D E. Con la tabella del capotasto.' : 'Free online chord transposer: paste lyrics and chords, shift by semitones, C D E or Do Re Mi. With a capo chart.',
    crumbs: [['/', 'Just Chords'], [TOOL_PATHS.transpose[lang], T ? 'Trasporre accordi' : 'Transpose chords']],
    ld: [{ '@context': 'https://schema.org', '@type': 'WebApplication', name: T ? 'Trasportatore di accordi' : 'Chord transposer', applicationCategory: 'MusicApplication', operatingSystem: 'Web', offers: { '@type': 'Offer', price: '0', priceCurrency: 'EUR' }, url: ORIGIN + TOOL_PATHS.transpose[lang] }],
    body,
    script: TRANSPOSE_JS,
  });
}

// ---------------------------------------------------------------- courses

interface Lesson { id: string; type: string; chord?: string; chords?: string[]; title: Record<Lang, string>; tip?: Record<Lang, string> }
interface Course { id: string; level: number; title: Record<Lang, string>; desc: Record<Lang, string>; lessons: Lesson[] }
const COURSES = (courseData as { courses: Course[] }).courses;
const CPATH: Record<Lang, string> = { it: '/corsi', en: '/en/courses' };

export function coursesIndex(lang: Lang): string {
  const T = lang === 'it';
  const body = `<h1>${T ? 'Corsi di chitarra gratis' : 'Free guitar courses'}</h1>
<p class="lead">${T ? 'Dal primo accordo agli assoli: lezioni che partono piano e arrivano a tempo, con metronomo e il microfono che ti dice se l’accordo è giusto.' : 'From your first chord to solos: lessons that start slow and reach full tempo, with a click and a microphone that tells you when the chord is right.'}</p>
${[1, 2, 3].map((lv) => `<h2>${LEVEL[lang][lv]}</h2><ul>${COURSES.filter((c) => c.level === lv).map((c) => `<li><a href="${CPATH[lang]}/${c.id}"><b>${esc(c.title[lang])}</b></a> – ${esc(c.desc[lang])}</li>`).join('')}</ul>`).join('')}
<div class="cta">${appCta(lang, '/#/learn', T ? 'Inizia a imparare' : 'Start learning')}</div>`;
  return page({
    lang,
    path: CPATH[lang],
    alt: { [T ? 'en' : 'it']: CPATH[T ? 'en' : 'it'] },
    title: T ? 'Corsi di chitarra gratis per principianti e intermedi | Just Chords' : 'Free guitar courses for beginners and intermediate players | Just Chords',
    desc: T ? 'Lezioni di chitarra gratuite: primi accordi, ritmo, barrè, riff, fingerstyle, scale e assoli. Partono piano e arrivano a tempo.' : 'Free guitar lessons: first chords, rhythm, barre chords, riffs, fingerstyle, scales and solos. They start slow and reach full tempo.',
    crumbs: [['/', 'Just Chords'], [CPATH[lang], T ? 'Corsi' : 'Courses']],
    body,
  });
}

export function coursePage(id: string, lang: Lang): string | null {
  const c = COURSES.find((x) => x.id === id);
  if (!c) return null;
  const T = lang === 'it';
  const lessons = c.lessons.map((l) => {
    const chords = (l.chord ? [l.chord] : l.chords ?? []).map((s) => parseChord(s)).filter(Boolean) as Chord[];
    const uniq = [...new Map(chords.map((x) => [formatChord(x), x] as const)).values()];
    return `<h3>${esc(l.title[lang])}</h3>${l.tip ? `<p>${esc(l.tip[lang])}</p>` : ''}${uniq.length && (l.type === 'chord' || l.type === 'switch') ? `<div class="cards">${uniq.map((x) => chordCard(x, lang)).join('')}</div>` : uniq.length ? `<p>${uniq.map((x) => chordLink(x, lang)).join(' · ')}</p>` : ''}`;
  });
  const body = `<h1>${esc(c.title[lang])}</h1>
<p class="lead">${esc(c.desc[lang])}</p>
<ul class="facts"><li><b>${T ? 'Livello' : 'Level'}</b>${LEVEL[lang][c.level]}</li><li><b>${T ? 'Lezioni' : 'Lessons'}</b>${c.lessons.length}</li></ul>
<div class="cta">${appCta(lang, `/#/course/${c.id}`, T ? 'Fai il corso' : 'Take the course')}</div>
${lessons.join('')}
<p><a href="${CPATH[lang]}">${T ? 'Tutti i corsi' : 'All courses'} →</a></p>`;
  return page({
    lang,
    path: `${CPATH[lang]}/${c.id}`,
    alt: { [T ? 'en' : 'it']: `${CPATH[T ? 'en' : 'it']}/${c.id}` },
    title: `${c.title[lang]}: ${T ? 'corso di chitarra gratis' : 'free guitar course'} | Just Chords`,
    desc: `${c.desc[lang]} ${T ? `${c.lessons.length} lezioni gratuite con metronomo e controllo degli accordi.` : `${c.lessons.length} free lessons with a click and chord checks.`}`,
    crumbs: [['/', 'Just Chords'], [CPATH[lang], T ? 'Corsi' : 'Courses'], [`${CPATH[lang]}/${c.id}`, c.title[lang]]],
    ld: [{ '@context': 'https://schema.org', '@type': 'Course', name: c.title[lang], description: c.desc[lang], provider: { '@type': 'Organization', name: 'Just Chords', sameAs: ORIGIN }, inLanguage: lang, isAccessibleForFree: true, hasCourseInstance: { '@type': 'CourseInstance', courseMode: 'online', courseWorkload: `PT${c.lessons.length * 5}M` }, offers: { '@type': 'Offer', price: '0', priceCurrency: 'EUR', category: 'Free' } }],
    body,
  });
}

// ------------------------------------------------------------- home / maps

/** Static content for the app shell at "/": what crawlers read before the app starts. */
export function homeContent(popular: [string, string, string][]): string {
  return `<main style="max-width:960px;margin:0 auto;padding:16px;font-family:system-ui,sans-serif">
<h1>Just Chords: accordi, lezioni di chitarra e accordatore</h1>
<p>Trova gli accordi di ogni canzone, trasponi, scegli il capotasto e impara a suonarla al tuo livello. Con accordatore, metronomo, riconoscimento degli accordi e modalità palco. Gratis e open source.</p>
<ul>
<li><a href="/accordi">Accordi delle canzoni</a></li><li><a href="/accordi-chitarra">Accordi per chitarra (dizionario)</a></li><li><a href="/corsi">Corsi di chitarra gratis</a></li>
<li><a href="/accordatore">Accordatore online</a></li><li><a href="/metronomo">Metronomo online</a></li><li><a href="/trasporre-accordi">Trasporre accordi</a></li>
</ul>
${popular.length ? `<h2>Canzoni</h2><ul>${popular.map(([h, t, a]) => `<li><a href="${h}">${esc(t)} – ${esc(a)} accordi</a></li>`).join('')}</ul>` : ''}
<p><a href="/en/chords">English</a></p>
</main>`;
}

export function staticPaths(): string[] {
  const out = ['/', ...(['it', 'en'] as Lang[]).flatMap((l) => [SONGS[l], DICT[l], CPATH[l], TOOL_PATHS.tuner[l], TOOL_PATHS.metronome[l], TOOL_PATHS.transpose[l]])];
  for (const l of ['it', 'en'] as Lang[]) {
    for (let pc = 0; pc < 12; pc++) for (const q of QUALITIES) out.push(`${DICT[l]}/${ROOT_SLUG[l][pc]}-${q.slug[l]}`);
    for (const c of COURSES) out.push(`${CPATH[l]}/${c.id}`);
  }
  return out;
}

export function sitemap(paths: string[]): string {
  return `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${paths.map((p) => `<url><loc>${esc(ORIGIN + p)}</loc></url>`).join('\n')}\n</urlset>\n`;
}

export const ROBOTS = `User-agent: *\nAllow: /\nDisallow: /api/\nDisallow: /share\n\nSitemap: ${ORIGIN}/sitemap.xml\n`;

// ---------------------------------------------------------------- routing

const html = (body: string, status = 200, ttl = 3600) =>
  new Response(body, { status, headers: { 'content-type': 'text/html; charset=utf-8', 'cache-control': `public, max-age=${ttl}`, 'x-content-type-options': 'nosniff' } });

/** The SEO page for a path, or null when the path belongs to the app. */
export async function seoRoute(url: URL, kv: SeoKV): Promise<Response | null> {
  const p = url.pathname.replace(/\/+$/, '') || '/';
  if (p !== url.pathname && url.pathname !== '/') return Response.redirect(url.origin + p + url.search, 301);
  if (p === '/en') return Response.redirect(url.origin + '/en/chords', 302);
  if (p === '/robots.txt') return new Response(ROBOTS, { headers: { 'content-type': 'text/plain; charset=utf-8', 'cache-control': 'public, max-age=86400' } });
  if (p === '/sitemap.xml') {
    const songs = await listKeys(kv, 's:');
    const artists = [...new Set(songs.map((k) => k.split('/')[0]))];
    const paths = [...staticPaths(), ...(['it', 'en'] as Lang[]).flatMap((l) => [...artists.map((a) => `${SONGS[l]}/${a}`), ...songs.map((k) => `${SONGS[l]}/${k}`)])];
    return new Response(sitemap(paths), { headers: { 'content-type': 'application/xml; charset=utf-8', 'cache-control': 'public, max-age=3600' } });
  }
  for (const lang of ['it', 'en'] as Lang[]) {
    if (p === DICT[lang]) return html(dictionaryIndex(lang), 200, 86400);
    if (p.startsWith(DICT[lang] + '/')) {
      const r = chordPage(p.slice(DICT[lang].length + 1), lang);
      return r ? html(r, 200, 86400) : null;
    }
    if (p === TOOL_PATHS.tuner[lang]) return html(tunerPage(lang), 200, 86400);
    if (p === TOOL_PATHS.metronome[lang]) return html(metronomePage(lang), 200, 86400);
    if (p === TOOL_PATHS.transpose[lang]) return html(transposePage(lang), 200, 86400);
    if (p === CPATH[lang]) return html(coursesIndex(lang), 200, 86400);
    if (p.startsWith(CPATH[lang] + '/')) {
      const r = coursePage(p.slice(CPATH[lang].length + 1), lang);
      return r ? html(r, 200, 86400) : null;
    }
    if (p === SONGS[lang]) {
      const keys = await listKeys(kv, 'a:', 3000);
      const artists = (await Promise.all(keys.map(async (slug) => ({ slug, ...((await kv.get(`a:${slug}`, 'json')) as { a: string; songs: [string, string][] }) })))).filter((a) => a.a);
      artists.sort((x, y) => x.a.localeCompare(y.a));
      return html(songsIndex(artists, lang));
    }
    if (p.startsWith(SONGS[lang] + '/')) {
      const [artist, song, extra] = p.slice(SONGS[lang].length + 1).split('/');
      if (extra !== undefined) return null;
      if (!song) {
        const a = (await kv.get(`a:${artist}`, 'json')) as { a: string; songs: [string, string][] } | null;
        return a ? html(artistPage(artist, a, lang)) : null;
      }
      const s = (await kv.get(`s:${artist}/${song}`, 'json')) as SongPage | null;
      return s ? html(songPage(s, lang)) : null;
    }
  }
  return null;
}

/** Popular song pages for the home page. */
export async function popularSongs(kv: SeoKV, n = 30): Promise<[string, string, string][]> {
  const keys = (await listKeys(kv, 's:', 1000)).slice(0, 400);
  const pick = keys.slice(0, n);
  const out: [string, string, string][] = [];
  for (const k of pick) {
    const s = (await kv.get(`s:${k}`, 'json')) as SongPage | null;
    if (s) out.push([`${SONGS.it}/${k}`, s.t, s.a]);
  }
  return out;
}

export const isSeoPrefix = (p: string) => /^\/(accordi|accordi-chitarra|accordatore|metronomo|trasporre-accordi|corsi|en|sitemap\.xml|robots\.txt)(\/|$)/.test(p);
