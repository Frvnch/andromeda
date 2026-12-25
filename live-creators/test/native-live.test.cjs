const test = require('node:test');
const assert = require('node:assert/strict');
const {variants,twitchPlaylist} = require('../native-live.cjs');

test('only the requested Twitch channel can supply the master', () => {
  const url='https://usher.ttvnw.net/api/channel/hls/Example.m3u8?play=1';
  assert.ok(twitchPlaylist(url,'example'));
  assert.equal(twitchPlaylist(url,'different'),false);
  assert.equal(twitchPlaylist(url.replace('https:', 'http:'),'example'),false);
  assert.equal(twitchPlaylist(url.replace('.net/', '.net.example/'),'example'),false);
});

test('native qualities exclude audio and duplicates, sort by height and preserve URLs', () => {
  const playlist=`#EXTM3U
#EXT-X-STREAM-INF:RESOLUTION=852x480,FRAME-RATE=30
480.m3u8
#EXT-X-STREAM-INF:RESOLUTION=1920x1080,FRAME-RATE=59.94
https://cdn.example/source.m3u8?video=1
#EXT-X-STREAM-INF:RESOLUTION=1920x1080,FRAME-RATE=60
duplicate.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=128000
audio.m3u8
#EXT-X-STREAM-INF:RESOLUTION=640x360
file:///tmp/test`;
  const result=variants(playlist,'https://cdn.example/live/master.m3u8');
  assert.deepEqual(result.map(v=>v.label),['1080p60','480p']);
  assert.deepEqual(result.map(v=>v.url),['https://cdn.example/source.m3u8?video=1','https://cdn.example/live/480.m3u8']);
  assert.deepEqual(variants('<html>Offline</html>','https://cdn.example/'),[]);
});
