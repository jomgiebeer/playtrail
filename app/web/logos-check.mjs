// Run: node app/web/logos-check.mjs. Every logo file exists, is cached by the service worker, and names match.
import assert from 'node:assert';
import { existsSync, readFileSync } from 'node:fs';
import { LOGO, logoFiles, spell } from './static/logos.js';

const sw = readFileSync(new URL('./static/sw.js', import.meta.url), 'utf8');
for (const name of Object.keys(LOGO)) {
  for (const p of Object.values(logoFiles(name))) {
    assert(existsSync(new URL('./static' + p, import.meta.url)), 'missing file ' + p);
    assert(sw.includes(`'${p}'`), 'not in sw.js: ' + p);
  }
}
for (const [reported, file] of [['substreamer8', 'substreamer'], ['Plexamp', 'plexamp'], ['Plex Web', 'plex'], ['youtube music', 'youtube-music'], ['play:Sub', 'play-sub'], ['foobar2000', 'foobar2000']]) {
  assert.match(logoFiles(reported).real, new RegExp(`/logos/${file}\\.`), reported);
}
for (const [reported, shown] of [['spotify', 'Spotify'], ['SPOTIFY', 'Spotify'], ['youtube music', 'YouTube Music'], ['Foobar2000', 'foobar2000'], ['multi-scrobbler', 'multi-scrobbler'], ['some player', 'Some player'], ['musicBee', 'musicBee']]) assert.equal(spell(reported), shown, reported);
assert.equal(logoFiles('Some Player'), null);
assert.equal(logoFiles(''), null);
console.log(Object.keys(LOGO).length, 'apps, all logos present');
