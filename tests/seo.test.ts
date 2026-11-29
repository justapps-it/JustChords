import { describe, expect, it } from 'vitest';
import { addSongPage, artistPage, artistsOf, chordPage, compress, coursePage, dictionaryIndex, metronomePage, popularSongs, seoRoute, slugify, songPage, songSummary, staticPaths, transposePage, tunerPage, type SongStore } from '../src/worker/seo';
import type { FetchedSong } from '../src/lib/sources';

const RIPTIDE: FetchedSong = {
  source: 'ug',
  url: 'https://tabs.ultimate-guitar.com/tab/vance-joy/riptide-chords-1237247',
  title: 'Riptide',
  artist: 'Vance Joy',
  capo: 1,
  text: `[Intro]
Am G C
Am G C

[Verse 1]
Am              G                  C
Secret words that nobody knows here
Am              G                  C
Another line of words that rhymes too

[Chorus]
Am         G             C
Singing the chorus words aloud
Am         G             C            F
Singing the chorus words once more again

[Verse 2]
Am              G                  C
Different words but the same old chords
`,
};

describe('seo', () => {
  it('slugifies names', () => {
    expect(slugify('Vance Joy')).toBe('vance-joy');
    expect(slugify("Knockin' on Heaven's Door")).toBe('knockin-on-heavens-door');
    expect(slugify('Città & Mare')).toBe('citta-and-mare');
  });

  it('keeps the harmony of a song and none of its words', () => {
    const s = songSummary(RIPTIDE)!;
    expect(s.sections.map((x) => x.c.join(' '))).toEqual(['Am G C Am G C', 'Am G C Am G C', 'Am G C Am G C F']);
    expect(s.sections.map((x) => x.n)).toEqual(['Intro', 'Verse 1', 'Chorus']);
    expect(s.capo).toBe(1);
    const html = songPage(s, 'it');
    expect(html).toContain('Riptide accordi – Vance Joy');
    expect(html).toContain('/accordi-chitarra/la-minore');
    expect(html).toContain('/share?url=');
    for (const w of ['Secret words', 'nobody', 'chorus words', 'Different words']) expect(html).not.toContain(w);
    expect(songPage(s, 'en')).toContain('Riptide chords – Vance Joy');
  });

  it('names sections in the page language', async () => {
    const { sectionName } = await import('../src/worker/seo');
    expect(sectionName('Verse 2', 'it')).toBe('Strofa 2');
    expect(sectionName('Pre-Chorus', 'it')).toBe('Pre-ritornello');
    expect(sectionName('Ritornello', 'en')).toBe('Chorus');
    expect(sectionName('Riff', 'it')).toBe('Riff');
  });

  it('compresses repeated progressions', () => {
    expect(compress(['Am', 'G', 'C', 'Am', 'G', 'C', 'F'])).toEqual([
      { cells: ['Am', 'G', 'C'], times: 2 },
      { cells: ['F'], times: 1 },
    ]);
  });

  it('stores song and artist pages and lists them in the sitemap', async () => {
    const kv: SongStore = {};
    expect(addSongPage(kv, RIPTIDE)).toBe(true);
    expect(addSongPage(kv, RIPTIDE)).toBe(false);
    expect(Object.keys(kv)).toEqual(['vance-joy/riptide']);
    expect(artistsOf(kv).get('vance-joy')!.songs).toEqual([['riptide', 'Riptide']]);
    expect(popularSongs(kv, 30)).toEqual([['/accordi/vance-joy/riptide', 'Riptide', 'Vance Joy']]);
    const page = seoRoute(new URL('https://chords.justapps.it/accordi/vance-joy/riptide'), kv);
    expect(page!.status).toBe(200);
    expect(await page!.text()).toContain('<link rel="alternate" hreflang="en" href="https://chords.justapps.it/en/chords/vance-joy/riptide">');
    const a = seoRoute(new URL('https://chords.justapps.it/en/chords/vance-joy'), kv);
    expect(await a!.text()).toContain('/en/chords/vance-joy/riptide');
    const map = await seoRoute(new URL('https://chords.justapps.it/sitemap.xml'), kv)!.text();
    expect(map).toContain('https://chords.justapps.it/accordi/vance-joy/riptide');
    expect(map).toContain('https://chords.justapps.it/accordi-chitarra/fa-diesis-minore');
    expect(seoRoute(new URL('https://chords.justapps.it/accordi/nobody/nothing'), kv)).toBeNull();
    expect(artistPage('vance-joy', { a: 'Vance Joy', songs: [['riptide', 'Riptide']] }, 'it')).toContain('Vance Joy');
  });

  it('renders the chord dictionary in both languages', () => {
    const it_ = chordPage('do-minore', 'it')!;
    expect(it_).toContain('Accordo Do minore (Dom / Cm)');
    expect(it_).toContain('hreflang="en" href="https://chords.justapps.it/en/guitar-chords/c-minor"');
    expect(it_).toContain('FAQPage');
    expect(chordPage('f-sharp-minor-7', 'en')).toContain('F sharp minor seventh chord');
    expect(chordPage('nope', 'it')).toBeNull();
    expect(dictionaryIndex('it')).toContain('/accordi-chitarra/si-bemolle-settima');
    // Every listed chord page exists.
    for (const p of staticPaths().filter((x) => /guitar-chords\/|accordi-chitarra\//.test(x))) {
      const [lang, slug] = p.startsWith('/en/') ? (['en', p.split('/')[3]] as const) : (['it', p.split('/')[2]] as const);
      expect(chordPage(slug, lang), p).not.toBeNull();
    }
  });

  it('ships valid bundled song pages', async () => {
    const store = (await import('../data/song-pages.json')).default as unknown as SongStore;
    expect(Object.keys(store).length).toBeGreaterThan(500);
    for (const [k, p] of Object.entries(store)) {
      expect(k).toBe(`${slugify(p.a)}/${slugify(p.t)}`);
      expect(p.sections.length).toBeGreaterThan(0);
    }
  });

  it('renders tools and courses', () => {
    expect(tunerPage('it')).toContain('Accordatore online per chitarra');
    expect(metronomePage('en')).toContain('Online metronome');
    expect(transposePage('it')).toContain('Tabella del capotasto');
    expect(coursePage('first-chords', 'it')).toContain('I primi accordi');
    expect(coursePage('missing', 'it')).toBeNull();
  });
});
