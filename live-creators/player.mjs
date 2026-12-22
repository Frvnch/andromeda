import {parseSource, embedUrl} from './model.mjs';

const source = parseSource(new URLSearchParams(location.search).get('source') || '');
if (source?.platform === 'twitch' || (source?.platform === 'youtube' && source.video)) {
  const url = new URL(embedUrl(source, location.hostname));
  if (source.platform === 'youtube') url.searchParams.set('autoplay', '1');
  document.querySelector('iframe').src = url.href;
}
