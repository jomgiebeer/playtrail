// The apps Playtrail knows, each with two logo files: one colour in /logos/mono (Settings → Display → Logos → Drawn)
// and the app's own colours in /logos (Real). Sources and licences: logos/CREDITS.md. Names and logos belong to their owners.
// [file name, extension of the one-colour file, extension of the coloured file]
export const LOGO = {
  Spotify: ['spotify', 'svg', 'svg'], Tidal: ['tidal', 'svg', 'svg'], 'Apple Music': ['apple-music', 'svg', 'svg'],
  Deezer: ['deezer', 'svg', 'svg'], YouTube: ['youtube', 'png', 'svg'], 'YouTube Music': ['youtube-music', 'svg', 'svg'],
  SoundCloud: ['soundcloud', 'svg', 'svg'], Bandcamp: ['bandcamp', 'png', 'svg'], 'Last.fm': ['lastfm', 'svg', 'svg'],
  ListenBrainz: ['listenbrainz', 'svg', 'svg'], Navidrome: ['navidrome', 'png', 'png'],
  Amperfy: ['amperfy', 'png', 'png'], Arpeggi: ['arpeggi', 'png', 'png'], Feishin: ['feishin', 'png', 'png'],
  Finamp: ['finamp', 'png', 'png'], foobar2000: ['foobar2000', 'png', 'png'], Jellyfin: ['jellyfin', 'svg', 'png'],
  Kodi: ['kodi', 'png', 'png'], Mopidy: ['mopidy', 'png', 'png'], 'multi-scrobbler': ['multi-scrobbler', 'png', 'png'],
  'Music Assistant': ['music-assistant', 'png', 'png'], Narjo: ['narjo', 'png', 'png'],
  'Pano Scrobbler': ['pano-scrobbler', 'png', 'png'], 'play:Sub': ['play-sub', 'png', 'png'], Plex: ['plex', 'svg', 'png'],
  Plexamp: ['plexamp', 'png', 'png'], Sonora: ['sonora', 'svg', 'png'], Substreamer: ['substreamer', 'png', 'png'],
  Supersonic: ['supersonic', 'png', 'png'], Symfonium: ['symfonium', 'png', 'png'], Tempus: ['tempus', 'png', 'png'],
  'Web Scrobbler': ['web-scrobbler', 'png', 'png'],
};

// Apps report their name their own way ("substreamer8", "Jellyfin Web"), so only the start has to match.
const norm = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]/g, '').replace(/\d+$/, '');
const BY_KEY = Object.entries(LOGO).map(([n, f]) => [norm(n), f]).sort((a, b) => b[0].length - a[0].length); // longest first: Plexamp before Plex

const SPELLING = new Map(Object.keys(LOGO).map((n) => [n.toLowerCase(), n]));
/** How a name is written: a known app its own way ("spotify" -> Spotify, foobar2000 stays), another all lower-case name gets a capital. */
export function spell(name) {
  const k = String(name).toLowerCase();
  return SPELLING.get(k) || (name === k ? k.charAt(0).toUpperCase() + k.slice(1) : name);
}

/** {mono, real} paths of an app's logo, or null for an app we do not know. */
export function logoFiles(name) {
  const n = norm(name);
  const hit = BY_KEY.find(([k]) => n.startsWith(k));
  if (!hit) return null;
  const [file, mono, real] = hit[1];
  return { mono: `/logos/mono/${file}.${mono}`, real: `/logos/${file}.${real}` };
}
