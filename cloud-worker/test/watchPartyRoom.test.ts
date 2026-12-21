import { expect, it, vi } from "vitest";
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
