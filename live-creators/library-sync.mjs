// Only public channel identifiers and explicit LIVE choices cross the helper pipe.
// Never serialize browser storage, the follows feed, metadata or provider responses.
import {parseSource, sourceUrl, platforms} from './model.mjs';

const platform = value => platforms.includes(value) ? value : '';
function publicSource(raw, service) {
  if (!raw || typeof raw !== 'object' || !platform(service)) return;
  const channel = typeof raw.channel === 'string' ? raw.channel : '';
  const video = service === 'youtube' && typeof raw.video === 'string' && /^[\w-]{11}$/.test(raw.video) ? raw.video : '';
  const source = channel ? parseSource(service === 'youtube' ? 'https://www.youtube.com/'+channel : channel,service)
    : video ? {platform:service,video} : null;
  if (!source || source.platform !== service || (channel && source.channel !== channel)) return;
  const id = String(raw.channelId ?? '');
  if (/^(?:\d{1,25}|UC[\w-]{22})$/.test(id)) source.channelId=id;
  return source;
}
function publicUrl(value) {
  if (typeof value !== 'string') return false;
  const source=parseSource(value);
  return !!source && sourceUrl(source)===value;
}
function validKey(key) {
  if (/^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i.test(key)) return true;
  if (key.startsWith('feed-')) return publicUrl(key.slice(5));
  const parts=key.split('|');
  return parts.length<=3 && parts.every(part=>{
    const [service,channel,...rest]=part.split(':');
    return !rest.length && channel && !!publicSource({channel,video:channel},service) ||
      (!rest.length && service==='youtube' && /^[\w-]{11}$/.test(channel ?? ''));
  });
}
function card(raw, grouped=true) {
  if (typeof raw?.id !== 'string' || !validKey(raw.id)) return null;
  const sources={};
  for (const service of platforms) {
    const source=publicSource(raw.sources?.[service], service);
    if (source) sources[service]=source;
  }
  const first=Object.keys(sources)[0];
  if (!first) return null;
  const row={id:raw.id, sources, preferred:sources[platform(raw.preferred)] ? raw.preferred : first,
    name:typeof raw.name==='string' ? raw.name.slice(0,160) : first,
    separate:raw.separate===true,autoName:raw.autoName===true};
  if (platform(raw.videoChoice)) row.videoChoice=raw.videoChoice;
  if (typeof raw.kickWatchPage==='boolean') row.kickWatchPage=raw.kickWatchPage;
  if (grouped && Array.isArray(raw.originals) && raw.originals.length) {
    const originals=raw.originals.slice(0,3).map(item=>card(item,false)).filter(Boolean);
    if (originals.length) row.originals=originals;
  }
  return row;
}
export function librarySnapshot(state, updatedAtMs) {
  const sourceDefaults={}, groupVideo={};
  for (const [key,value] of Object.entries(state.sourceDefaults ?? {})) {
    if (validKey(key)) sourceDefaults[key]={video:platform(value?.video),chat:platform(value?.chat)};
  }
  for (const [key,value] of Object.entries(state.groupVideo ?? {})) {
    if (validKey(key) && platform(value)) groupVideo[key]=value;
  }
  return {updatedAtMs, creators:state.creators.map(row=>card(row)).filter(Boolean),
    hiddenFollows:Object.values(state.hiddenFollows ?? {}).map(row=>card(row,false)).filter(Boolean),
    hiddenChannels:Object.keys(state.hiddenChannels ?? {}).filter(key=>state.hiddenChannels[key] && publicUrl(key)),
    sourceDefaults,groupVideo,autoGroup:state.autoGroup!==false,sidebarVisible:state.sidebarVisible===true,
    blockMouse:state.blockMouse!==false};
}

export function restoreLibrary(state, snapshot) {
  if (!snapshot || !Number.isSafeInteger(snapshot.updatedAtMs) ||
      snapshot.updatedAtMs <= (state.libraryRevision ?? 0)) return false;
  const safe=librarySnapshot({...snapshot,hiddenChannels:Object.fromEntries(snapshot.hiddenChannels.map(key=>[key,true]))},snapshot.updatedAtMs);
  Object.assign(state,{creators:safe.creators,sourceDefaults:safe.sourceDefaults,groupVideo:safe.groupVideo,
    autoGroup:safe.autoGroup,sidebarVisible:safe.sidebarVisible,blockMouse:safe.blockMouse,
    hiddenChannels:Object.fromEntries(safe.hiddenChannels.map(key=>[key,true])),
    hiddenFollows:Object.fromEntries(safe.hiddenFollows.map(row=>[row.id,{...row,fromFeed:true}])),
    libraryRevision:safe.updatedAtMs});
  return true;
}

// Only the old, untouched desktop examples were stamped with revision zero.
// Edited and synced libraries can contain genuine subscriptions to these channels.
export function discardUntouchedExamples(state) {
  if (!state.spaceChannelsAdded || state.libraryRevision !== 0) return false;
  const examples = new Map([['@NASASpaceflight','NASASpaceflight'],['@EverydayAstronaut','Everyday Astronaut']]);
  state.creators = state.creators.filter(row => {
    const source = row.sources?.youtube;
    return !source || Object.keys(row.sources).length !== 1 || row.preferred !== 'youtube' ||
      !examples.has(source.channel) || examples.get(source.channel) !== row.name ||
      source.video || source.channelId || row.originals?.length;
  });
  delete state.spaceChannelsAdded;
  return true;
}

export function removeSavedChannel(state,id) {
  const row = state.creators.find(item => item.id === id);
  if (!row) return false;
  state.creators = state.creators.filter(item => item.id !== id);
  delete state.sourceDefaults?.[id];
  delete state.groupVideo?.[id];
  for (const source of Object.values(row.sources)) {
    const url = sourceUrl(source.channel ? {...source, video:undefined} : source);
    if (!state.creators.some(other => Object.values(other.sources).some(s =>
      sourceUrl(s.channel ? {...s,video:undefined} : s) === url))) {
      delete state.hiddenChannels?.[url];
    }
  }
  return true;
}
