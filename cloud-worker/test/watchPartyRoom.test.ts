import { expect, it, vi } from "vitest";
import { encryptSecret } from "../src/crypto";
import { handleRequest, type Env } from "../src/index";
import { WatchPartyRoom } from "../src/watchPartyRoom";

it("shares the host's current caption with late joiners and clears it on off or disconnect", async () => {
  let state = { phase: "playing", expiresAt: Date.now() + 60000, allowGuestControls: true };
  const socket = (isHost: boolean) => ({
    deserializeAttachment: () => ({ isHost, name: isHost ? "Host" : "Guest" }),
    send: vi.fn(),
  });
  const host = socket(true);
  const guest = socket(false);
  const room = new WatchPartyRoom({
    storage: {
      get: async () => structuredClone(state),
      put: async (_: string, value: typeof state) => { state = structuredClone(value); },
    },
    getWebSockets: () => [host, guest],
  } as unknown as DurableObjectState, {});
  const send = (ws: typeof host, text: string) =>
    room.webSocketMessage(ws as unknown as WebSocket, JSON.stringify({ type: "caption", text }));
  const last = () => JSON.parse(guest.send.mock.calls.at(-1)![0]);
  await send(guest, "ignored");
  expect(guest.send).not.toHaveBeenCalled();
  await send(host, "Bonjour");
  expect(last()).toEqual({ type: "caption", caption: "Bonjour" });
  await room.webSocketMessage(guest as unknown as WebSocket, '{"type":"request_state"}');
  expect(last()).toMatchObject({ type: "state", caption: "Bonjour" });
  await send(host, "");
  expect(last().caption).toBe("");
  await send(host, "Goodbye");
  await room.webSocketClose(host as unknown as WebSocket);
  await room.webSocketMessage(guest as unknown as WebSocket, '{"type":"request_state"}');
  expect(last().caption).toBe("");
});

it("lets an anonymous guest seek through the room stream without exposing the source", async () => {
  const row = {
    room_code: "ABC123", host_name: "Host", media_type: "MOVIE", title: "Test",
    stream_url: "https://cdn.torbox.app/test.mp4", expires_at: Date.now() + 60000, ended_at: null,
  };
  const env = {
    VAULT_ENCRYPTION_KEY: "watch-party-test",
    DB: { prepare: () => ({ run: async () => ({}), bind: () => ({ first: async () => row }) }) },
  } as unknown as Env;
  const join = await handleRequest(new Request("https://cloud.test/v1/watch-party/join", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ roomCode: row.room_code, guestName: "Guest" }),
  }), env);
  expect(join.status).toBe(200);
  const data = await join.json<{ streamUrl: string; isGuest: boolean }>();
  expect(data.isGuest).toBe(true);
  expect(JSON.stringify(data)).not.toContain(row.stream_url);
  const upstream = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("abc", {
    status: 206,
    headers: { "Content-Type": "video/mp4", "Content-Range": "bytes 2-4/8" },
  }));
  try {
    const stream = await handleRequest(new Request(data.streamUrl, { headers: { Range: "bytes=2-4" } }), env);
    expect(stream.status).toBe(206);
    expect(stream.headers.get("Content-Range")).toBe("bytes 2-4/8");
    expect(upstream.mock.calls[0][0]).toBe(row.stream_url);
    expect(new Headers(upstream.mock.calls[0][1]?.headers).get("Range")).toBe("bytes=2-4");
    row.expires_at = 0;
    expect((await handleRequest(new Request(data.streamUrl), env)).status).toBe(403);
    expect(upstream).toHaveBeenCalledTimes(1);
  } finally {
    upstream.mockRestore();
  }
});

it("infers video/x-matroska from Content-Disposition when upstream returns application/octet-stream", async () => {
  const row = {
    room_code: "MKV123", host_name: "Host", media_type: "MOVIE", title: "Movie",
    stream_url: "https://nexus-404.ecan.tb-cdn.io/dld/uuid-without-ext?token=abc",
    expires_at: Date.now() + 60000, ended_at: null,
  };
  const env = {
    VAULT_ENCRYPTION_KEY: "watch-party-test",
    DB: { prepare: () => ({ run: async () => ({}), bind: () => ({ first: async () => row }) }) },
  } as unknown as Env;
  const join = await handleRequest(new Request("https://cloud.test/v1/watch-party/join", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ roomCode: row.room_code, guestName: "Guest" }),
  }), env);
  const data = await join.json<{ streamUrl: string }>();
  const upstream = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("mkvbytes", {
    status: 206,
    headers: {
      "Content-Type": "application/octet-stream",
      "Content-Disposition": 'attachment; filename="Movie.2026.2160P.DV.HDR10.mkv"',
      "Content-Range": "bytes 0-7/8",
    },
  }));
  try {
    const stream = await handleRequest(new Request(data.streamUrl, { headers: { Range: "bytes=0-7" } }), env);
    expect(stream.status).toBe(206);
    expect(stream.headers.get("Content-Type")).toBe("video/x-matroska");
  } finally {
    upstream.mockRestore();
  }
});

it("gives web Watch Party guests a browser-friendly MP4 stream ahead of a 4K MKV host stream", async () => {
  const row = {
    room_code: "WEB4K1", host_name: "Host", media_type: "MOVIE", imdb_id: "tt37510326",
    season: 0, episode: 0, title: "The Social Reckoning", stream_title: "TorBox Cloud · 4K",
    stream_url: "https://nexus-404.ecan.tb-cdn.io/dld/host-4k-dv-mkv",
    expires_at: Date.now() + 60000, ended_at: null,
  };
  const mp4Url = "https://cdn.torbox.app/social-reckoning-1080p-x264-aac.mp4";
  const encryptedKey = await encryptSecret("tb-test-key", "watch-party-test");
  const env = {
    VAULT_ENCRYPTION_KEY: "watch-party-test",
    DB: {
      prepare: (sql: string) => ({
        run: async () => ({}),
        bind: () => ({
          first: async () => {
            if (sql.includes("FROM app_vault")) return { key: "torbox_api_key", encrypted_value: encryptedKey, updated_at: 1 };
            if (sql.includes("FROM watch_parties")) return row;
            return null;
          },
          all: async () => ({ results: [] }),
        }),
        first: async () => (sql.includes("FROM app_vault") ? { key: "torbox_api_key", encrypted_value: encryptedKey, updated_at: 1 } : null),
      }),
    },
  } as unknown as Env;

  const fetchMock = vi.spyOn(globalThis, "fetch").mockImplementation(async (input) => {
    const url = String(input);
    if (url.includes("torrentio.strem.fun") || url.includes("comet.elfhosted.com")) {
      return new Response(JSON.stringify({
        streams: [
          { name: "TorBox 4K", title: "Movie.2160p.DV.HDR10.HEVC.mkv", url: "https://cdn.torbox.app/dv.mkv" },
          { name: "TorBox 1080p", title: "Movie.1080p.WEB-DL.x264.AAC.mp4", url: mp4Url },
        ],
      }), { status: 200, headers: { "Content-Type": "application/json" } });
    }
    return new Response("mp4data", { status: 206, headers: { "Content-Type": "video/mp4", "Content-Range": "bytes 0-6/7" } });
  });

  try {
    const join = await handleRequest(new Request("https://cloud.test/v1/watch-party/join", {
      method: "POST", headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ roomCode: row.room_code, guestName: "WebFriend", client: "web" }),
    }), env);
    expect(join.status).toBe(200);
    const data = await join.json<{ streamUrl: string; fallbackStreamUrls: string[] }>();
    expect(data.streamUrl).toContain("/v1/stream/proxy?token=");
    expect(data.fallbackStreamUrls.some((u) => u.includes("/v1/watch-party/WEB4K1/stream"))).toBe(true);
    expect(JSON.stringify(data)).not.toContain("tb-test-key");
    expect(JSON.stringify(data)).not.toContain(mp4Url);
  } finally {
    fetchMock.mockRestore();
  }
});

it("prefers host-supplied guestStreamUrls for web guests without external addon lookups", async () => {
  const hostMp4 = "https://cdn.torbox.app/social-reckoning-1080p-h264.mp4";
  const row = {
    room_code: "HOSTMP", host_name: "Host", media_type: "MOVIE", imdb_id: "tt37510326",
    season: 0, episode: 0, title: "The Social Reckoning", stream_title: "TorBox Cloud · 4K",
    stream_url: "https://nexus-404.ecan.tb-cdn.io/dld/host-4k-dv-mkv",
    guest_stream_urls: JSON.stringify([hostMp4]),
    expires_at: Date.now() + 60000, ended_at: null,
  };
  const env = {
    VAULT_ENCRYPTION_KEY: "watch-party-test",
    DB: { prepare: () => ({ run: async () => ({}), bind: () => ({ first: async () => row }) }) },
  } as unknown as Env;
  const fetchMock = vi.spyOn(globalThis, "fetch");
  try {
    const join = await handleRequest(new Request("https://cloud.test/v1/watch-party/join", {
      method: "POST", headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ roomCode: row.room_code, guestName: "WebFriend", client: "web" }),
    }), env);
    expect(join.status).toBe(200);
    const data = await join.json<{ streamUrl: string; fallbackStreamUrls: string[] }>();
    expect(data.streamUrl).toContain("/v1/stream/proxy?token=");
    expect(data.fallbackStreamUrls).toHaveLength(1);
    expect(data.fallbackStreamUrls[0]).toContain("/v1/watch-party/HOSTMP/stream");
    expect(JSON.stringify(data)).not.toContain(hostMp4);
    expect(fetchMock).not.toHaveBeenCalled();
  } finally {
    fetchMock.mockRestore();
  }
});

it("blocks Torrentio green-screen downloading placeholder videos with 422 and serves MKV as video/webm to Chrome", async () => {
  const row = {
    room_code: "PLC123", host_name: "Host", media_type: "MOVIE", title: "Movie",
    stream_url: "https://nexus-400.ecan.tb-cdn.io/dld/uuid-test?token=abc",
    expires_at: Date.now() + 60000, ended_at: null,
  };
  const env = {
    VAULT_ENCRYPTION_KEY: "watch-party-test",
    DB: { prepare: () => ({ run: async () => ({}), bind: () => ({ first: async () => row }) }) },
  } as unknown as Env;
  const join = await handleRequest(new Request("https://cloud.test/v1/watch-party/join", {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ roomCode: row.room_code, guestName: "Guest" }),
  }), env);
  const data = await join.json<{ streamUrl: string }>();

  // 1. Placeholder green-screen video (~1.2 MB MP4) must be rejected with 422
  const placeholderMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("tiny-mp4", {
    status: 206,
    headers: {
      "Content-Type": "video/mp4",
      "Content-Range": "bytes 0-1023/1200000",
    },
  }));
  try {
    const blocked = await handleRequest(new Request(data.streamUrl, { headers: { Range: "bytes=0-1023" } }), env);
    expect(blocked.status).toBe(422);
  } finally {
    placeholderMock.mockRestore();
  }

  // 2. Real 5 GB H.264 MKV requested by Chrome gets Content-Type: video/webm so Chrome plays it
  const mkvMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("real-mkv", {
    status: 206,
    headers: {
      "Content-Type": "application/octet-stream",
      "Content-Disposition": 'attachment; filename="Movie.2026.1080p.WEB-DL.H.264.mkv"',
      "Content-Range": "bytes 0-1023/5554387690",
    },
  }));
  try {
    const chromeResp = await handleRequest(new Request(data.streamUrl, {
      headers: {
        Range: "bytes=0-1023",
        "User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
      },
    }), env);
    expect(chromeResp.status).toBe(206);
    expect(chromeResp.headers.get("Content-Type")).toBe("video/webm");
  } finally {
    mkvMock.mockRestore();
  }
});
