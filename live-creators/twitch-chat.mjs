// The signed-out Twitch chat connection is read-only. Posting uses Twitch's own chat.
const endpoint = 'wss://irc-ws.chat.twitch.tv';
const tagEscapes = {s: ' ', ':': ';', r: '\r', n: '\n', '\\': '\\'};

export function parseChatLine(line) {
  const match = /^(?:@([^ ]+) )?(?::([^ ]+) )?([A-Z0-9]+)(?: ([^:]*?))?(?: :(.*))?$/.exec(line);
  if (!match) return null;
  const [, rawTags, sender, command, target, message] = match;
  const tags = Object.fromEntries((rawTags ?? '').split(';').flatMap(field => {
    const delimiter = field.indexOf('=');
    if (delimiter < 0) return [];
    const value = field.slice(delimiter + 1).replace(/\\(.)/g, (_, code) => tagEscapes[code] ?? code);
    return [[field.slice(0, delimiter), value]];
  }));
  return {tags, sender, command, target, message};
}

function twitchEmotes(message, tag) {
  const chars = Array.from(message);
  const matches = (tag ?? '').split('/').flatMap(value => {
    const [id, ranges] = value.split(':');
    if (!/^[a-z0-9_]+$/i.test(id) || !ranges) return [];
    return ranges.split(',').flatMap(range => {
      const [start, end] = range.split('-').map(Number);
      return Number.isInteger(start) && Number.isInteger(end) && start >= 0 && end >= start && end < chars.length
        ? [{id, start, end}] : [];
    });
  }).sort((left, right) => left.start - right.start);
  return {chars, matches};
}

export function renderChatMessage(parent, message, tags, thirdParty) {
  const {chars, matches} = twitchEmotes(message, tags.emotes);
  function addText(value) {
    for (const word of value.split(/(\s+)/u)) {
      const emote = thirdParty.get(word);
      if (emote) addImage(emote.name, emote.url);
      else parent.append(document.createTextNode(word));
    }
  }
  function addImage(name, url) {
    const img = document.createElement('img');
    img.className = 'inline-emote';
    img.alt = name;
    img.title = name;
    img.decoding = 'async';
    img.loading = 'lazy';
    img.src = url;
    parent.append(img);
  }
  let cursor = 0;
  for (const {id, start, end} of matches) {
    if (start < cursor) continue;
    addText(chars.slice(cursor, start).join(''));
    const name = chars.slice(start, end + 1).join('');
    addImage(name, 'https://static-cdn.jtvnw.net/emoticons/v2/' + id + '/default/dark/2.0');
    cursor = end + 1;
  }
  addText(chars.slice(cursor).join(''));
}

export function listenTwitch(channel, callbacks) {
  const socket = new WebSocket(endpoint);
  let joined = false;
  const timer = setTimeout(() => {
    if (!joined) socket.close();
  }, 6500);

  socket.addEventListener('open', () => {
    socket.send('CAP REQ :twitch.tv/tags twitch.tv/commands');
    socket.send('NICK justinfan' + Math.floor(Math.random() * 9000000 + 1000000));
    socket.send('JOIN #' + channel);
  });
  socket.addEventListener('message', event => {
    for (const line of String(event.data).split('\r\n')) {
      const message = parseChatLine(line);
      if (!message) continue;
      if (message.command === 'PING') {
        socket.send('PONG :' + (message.message || 'tmi.twitch.tv'));
      } else if (message.command === 'RECONNECT') {
        socket.close();
      } else {
        if (['ROOMSTATE', 'JOIN', '353', 'PRIVMSG'].includes(message.command)) {
          joined = true;
          clearTimeout(timer);
        }
        callbacks.line(message);
      }
    }
  });
  socket.addEventListener('close', () => {
    clearTimeout(timer);
    callbacks.closed(joined);
  });
  return () => {
    clearTimeout(timer);
    socket.close();
  };
}
