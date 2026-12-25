// Only the trusted main process handles temporary playback URLs. The renderer
// receives labels and opaque indices, never a playlist or a network address.
function variants(text, master) {
  const rows = text.split(/\r?\n/);
  if (rows[0].trim() !== '#EXTM3U') return [];
  const result = [];
  for (let i=0; i<rows.length-1; i++) {
    if (!rows[i].startsWith('#EXT-X-STREAM-INF:')) continue;
    const height = Number(/RESOLUTION=\d+x(\d+)/.exec(rows[i])?.[1]);
    const fps = Number(/FRAME-RATE=([\d.]+)/.exec(rows[i])?.[1]);
    if (!height || !rows[i+1].trim() || rows[i+1].startsWith('#')) continue;
    const url = new URL(rows[i+1].trim(), master);
    if (url.protocol !== 'https:' || url.username || url.password) continue;
    const label = height+'p'+(fps>=59?'60':'');
    if (!result.some(v=>v.label===label)) result.push({label,url:url.href,height});
  }
  return result.sort((a,b)=>b.height-a.height);
}

async function kickPlaylist(channel) {
  const response = await fetch('https://kick.com/api/v2/channels/'+encodeURIComponent(channel),
    {signal:AbortSignal.timeout(4500),headers:{Accept:'application/json'}});
  if (!response.ok) return null;
  const data = await response.json();
  if (!data.livestream || !data.playback_url) return null;
  const url = new URL(data.playback_url);
  return url.protocol==='https:' && url.hostname.endsWith('.live-video.net') ? url.href : null;
}

function twitchPlaylist(raw, channel) {
  const url = new URL(raw);
  return url.origin==='https://usher.ttvnw.net' &&
    url.pathname.toLowerCase().endsWith('/channel/hls/'+channel.toLowerCase()+'.m3u8');
}
module.exports={variants,kickPlaylist,twitchPlaylist};
