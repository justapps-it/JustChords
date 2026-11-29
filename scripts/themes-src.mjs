// Builds src/lib/themes.json (seasonal collections, shared by web and Android).
// Edit the lists here, then: node scripts/themes-src.mjs && node scripts/gen-android-strings.mjs
import fs from 'fs';
const L = (s) => s.trim().split('\n').map((l) => l.trim().split('|'));
const themes = [
  {
    id: 'natale', style: 'xmas', from: '11-20', to: '01-06',
    it: { title: 'Canzoni di Natale', sub: 'Da suonare sotto l’albero' },
    en: { title: 'Christmas songs', sub: 'To play by the tree' },
    songs: L(`
Last Christmas|Wham!
All I Want for Christmas Is You|Mariah Carey
Jingle Bell Rock|Bobby Helms
Happy Xmas (War Is Over)|John Lennon
White Christmas|Bing Crosby
Feliz Navidad|José Feliciano
Let It Snow! Let It Snow! Let It Snow!|Dean Martin
Rockin' Around the Christmas Tree|Brenda Lee
It's Beginning to Look a Lot Like Christmas|Michael Bublé
Santa Claus Is Coming to Town|Michael Bublé
Driving Home for Christmas|Chris Rea
Fairytale of New York|The Pogues
Do They Know It's Christmas?|Band Aid
Merry Christmas Everyone|Shakin' Stevens
Wonderful Christmastime|Paul McCartney
Step Into Christmas|Elton John
Blue Christmas|Elvis Presley
Christmas Lights|Coldplay
Mistletoe|Justin Bieber
Santa Tell Me|Ariana Grande
Underneath the Tree|Kelly Clarkson
Natale|Francesco De Gregori
Astro del ciel|Canto di Natale
Tu scendi dalle stelle|Canto di Natale
Jingle Bells|Canto di Natale`),
  },
  {
    id: 'anno', style: 'year', from: '11-15', to: '01-31', dynamic: 'year',
    it: { title: 'Il meglio del {year}', sub: 'Le canzoni che hanno fatto l’anno' },
    en: { title: 'Best of {year}', sub: 'The songs that made the year' },
    songs: [],
  },
  {
    id: 'amore', style: 'love', from: '02-01', to: '02-15',
    it: { title: 'San Valentino', sub: 'Canzoni d’amore da dedicare' },
    en: { title: 'Valentine’s Day', sub: 'Love songs to dedicate' },
    songs: L(`
Perfect|Ed Sheeran
Thinking Out Loud|Ed Sheeran
All of Me|John Legend
Can't Help Falling in Love|Elvis Presley
Your Song|Elton John
Just the Way You Are|Bruno Mars
A Thousand Years|Christina Perri
Make You Feel My Love|Adele
Something|The Beatles
Wonderful Tonight|Eric Clapton
Lucky|Jason Mraz
La cura|Franco Battiato
Almeno tu nell'universo|Mia Martini
Ti amo|Umberto Tozzi
A te|Jovanotti
Sei nell'anima|Gianna Nannini
Vivo per lei|Andrea Bocelli
La donna cannone|Francesco De Gregori`),
  },
  {
    id: 'estate', style: 'summer', from: '06-15', to: '08-31',
    it: { title: 'Hit dell’estate', sub: 'Per falò e spiagge' },
    en: { title: 'Summer hits', sub: 'For beaches and bonfires' },
    songs: L(`
Summer of '69|Bryan Adams
Despacito|Luis Fonsi
Watermelon Sugar|Harry Styles
Three Little Birds|Bob Marley
Banana Pancakes|Jack Johnson
Island in the Sun|Weezer
Kokomo|The Beach Boys
Wake Me Up|Avicii
Dancing in the Moonlight|Toploader
Summertime Sadness|Lana Del Rey
Sapore di sale|Gino Paoli
Azzurro|Adriano Celentano
L'estate addosso|Jovanotti
Un'estate al mare|Giuni Russo
Vamos a la playa|Righeira
Tropicana|Gruppo Italiano
Mare mare|Luca Carboni
Riccione|Thegiornalisti`),
  },
  {
    id: 'halloween', style: 'halloween', from: '10-15', to: '11-01',
    it: { title: 'Halloween', sub: 'Brividi a sei corde' },
    en: { title: 'Halloween', sub: 'Six-string chills' },
    songs: L(`
Thriller|Michael Jackson
Zombie|The Cranberries
Highway to Hell|AC/DC
Bad Moon Rising|Creedence Clearwater Revival
Psycho Killer|Talking Heads
Ghostbusters|Ray Parker Jr.
Somebody's Watching Me|Rockwell
Paint It Black|The Rolling Stones
Sympathy for the Devil|The Rolling Stones
Enter Sandman|Metallica
Superstition|Stevie Wonder
Disturbia|Rihanna
Season of the Witch|Donovan
I Put a Spell on You|Screamin' Jay Hawkins
Werewolves of London|Warren Zevon
Monster Mash|Bobby Pickett`),
  },
];
fs.writeFileSync('src/lib/themes.json', JSON.stringify({ themes }, null, 1) + '\n');
console.log(themes.map((t) => `${t.id}: ${t.songs.length}`).join(', '));
