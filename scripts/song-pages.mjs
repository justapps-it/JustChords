// Adds songs to data/song-pages.json, the harmony pages bundled with the worker
// (/accordi/<artist>/<song>). Then deploy to publish them.
//
//   node scripts/song-pages.mjs songs.txt      one "Title|Artist" per line
//   node scripts/song-pages.mjs --url <chords page url>
//
// Fetches through the production API with curl (honours HTTPS_PROXY).
import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { build } from 'esbuild';

const API = 'https://chords.justapps.it';
const DATA = new URL('../data/song-pages.json', import.meta.url);

const out = await build({ entryPoints: [new URL('../src/worker/seo.ts', import.meta.url).pathname], bundle: true, format: 'esm', platform: 'node', write: false });
const { addSongPage } = await import('data:text/javascript;base64,' + Buffer.from(out.outputFiles[0].text).toString('base64'));

const get = (path) => {
  try {
    return JSON.parse(execFileSync('curl', ['-s', '-m', '40', API + path], { encoding: 'utf8' }));
  } catch {
    return null;
  }
};
const songOf = (url) => get(`/api/song?url=${encodeURIComponent(url)}`)?.song ?? null;
const find = (q) => (get(`/api/search?q=${encodeURIComponent(q)}`)?.results ?? []).find((r) => !/tab/i.test(r.kind ?? ''))?.url ?? null;

const store = JSON.parse(readFileSync(DATA, 'utf8'));
const args = process.argv.slice(2);
const jobs = args[0] === '--url' ? args.slice(1).map((url) => ({ url })) : readFileSync(args[0], 'utf8').split('\n').filter((l) => l.trim()).map((l) => ({ q: l.replace('|', ' ') }));
let added = 0;
for (const j of jobs) {
  const url = j.url ?? find(j.q);
  const s = url && songOf(url);
  const ok = s ? addSongPage(store, s) : false;
  if (ok) added++;
  console.log(ok ? 'added' : s ? 'kept ' : 'none ', j.q ?? url);
  await new Promise((r) => setTimeout(r, 700));
}
const sorted = Object.fromEntries(Object.entries(store).sort(([a], [b]) => a.localeCompare(b)));
// One song per line: compact, with readable diffs.
writeFileSync(DATA, '{\n' + Object.entries(sorted).map(([k, v]) => `${JSON.stringify(k)}:${JSON.stringify(v)}`).join(',\n') + '\n}\n');
console.log(`${added} added, ${Object.keys(sorted).length} songs`);
