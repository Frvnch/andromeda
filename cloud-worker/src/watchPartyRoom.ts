export interface WatchPartyChatMessage {
  id: string;
  senderId: string;
  senderName: string;
  isHost: boolean;
  isSystem?: boolean;
  text: string;
  sentAt: number;
}

export interface WatchPartyRoomState {
  roomCode: string;
  hostUserId: string;
  hostName: string;
  mediaType: string; // "MOVIE" | "SERIES"
  tmdbId: string;
  imdbId: string;
  season: number;
  episode: number;
  title: string;
  episodeTitle: string;
  posterUrl: string;
  backdropUrl: string;
  streamUrl: string;
  streamTitle: string;
  phase?: "lobby" | "playing";
  isPlaying: boolean;
  positionSec: number;
  updatedAt: number;
  playbackRate?: number;
  revision?: number;
  updatedBy?: string;
  allowGuestControls: boolean;
  allowAccountMembers: boolean;
  expiresAt: number;
  ended: boolean;
  bufferingPauseBy: string | null;
  bufferingPauseUntil: number;
  chatMessages?: WatchPartyChatMessage[];
  caption?: string;
}

interface ParticipantAttachment {
  id: string;
  name: string;
  isHost: boolean;
  isGuest: boolean;
  isBuffering: boolean;
  joinedAt: number;
}

const ROOM_STORAGE_KEY = "room_state";
const BUFFER_SAFETY_CAP_MS = 12_000;
const MAX_CHAT_MESSAGES = 100;
const MAX_CHAT_TEXT_LEN = 300;

/**
 * WatchPartyRoom Durable Object using Cloudflare's WebSocket Hibernation API.
 * Idle playback hibernates automatically (zero idle duration charges) while keeping
 * all connected WebSockets alive for instant play/pause/seek/buffering broadcasts.
 */
export class WatchPartyRoom {
  private readonly ctx: DurableObjectState;

  constructor(ctx: DurableObjectState, _env: unknown) {
    this.ctx = ctx;
  }

  private async loadState(): Promise<WatchPartyRoomState | null> {
    const stored = await this.ctx.storage.get<WatchPartyRoomState>(ROOM_STORAGE_KEY);
    return stored ?? null;
  }

  private async saveState(state: WatchPartyRoomState): Promise<void> {
    await this.ctx.storage.put(ROOM_STORAGE_KEY, state);
  }

  private listParticipants(): Array<{
    id: string;
    name: string;
    isHost: boolean;
    isGuest: boolean;
    isBuffering: boolean;
  }> {
    const out: Array<{
      id: string;
      name: string;
      isHost: boolean;
      isGuest: boolean;
      isBuffering: boolean;
    }> = [];
    for (const ws of this.ctx.getWebSockets()) {
      const att = ws.deserializeAttachment() as ParticipantAttachment | null;
      if (att) {
        out.push({
          id: att.id,
          name: att.name,
          isHost: att.isHost,
          isGuest: att.isGuest,
          isBuffering: att.isBuffering,
        });
      }
    }
    return out;
  }

  private broadcast(payload: Record<string, unknown>, exclude?: WebSocket): void {
    const raw = JSON.stringify(payload);
    for (const ws of this.ctx.getWebSockets()) {
      if (exclude && ws === exclude) continue;
      try {
        ws.send(raw);
      } catch {
        // Ignore dead sockets; webSocketClose will clean up
      }
    }
  }

  private currentProjectedPositionSec(state: WatchPartyRoomState, nowMs: number): number {
    if (state.phase === "lobby" || !state.isPlaying || state.bufferingPauseBy) return state.positionSec;
    const rate =
      typeof state.playbackRate === "number" && Number.isFinite(state.playbackRate) && state.playbackRate > 0
        ? state.playbackRate
        : 1.0;
    const elapsedSec = Math.max(0, (nowMs - state.updatedAt) / 1000);
    return state.positionSec + elapsedSec * rate;
  }

  private buildStateSnapshot(state: WatchPartyRoomState, nowMs: number) {
    const phase: "lobby" | "playing" = state.phase === "lobby" ? "lobby" : "playing";
    const projectedPos = this.currentProjectedPositionSec(state, nowMs);
    const effectivePlaying = phase === "playing" && state.isPlaying && !state.bufferingPauseBy;
    const playbackRate =
      typeof state.playbackRate === "number" && Number.isFinite(state.playbackRate) && state.playbackRate > 0
        ? state.playbackRate
        : 1.0;
    const revision = typeof state.revision === "number" && Number.isFinite(state.revision) ? state.revision : 1;
    const updatedBy = state.updatedBy ?? state.hostUserId;
    return {
      type: "state",
      caption: state.caption ?? "",
      roomCode: state.roomCode,
      hostName: state.hostName,
      title: state.title,
      episodeTitle: state.episodeTitle,
      mediaType: state.mediaType,
      tmdbId: state.tmdbId,
      season: state.season,
      episode: state.episode,
      phase,
      isPlaying: effectivePlaying,
      positionSec: projectedPos,
      positionSeconds: projectedPos,
      updatedAt: nowMs,
      updatedAtMs: nowMs,
      serverNowMs: nowMs,
      playbackRate,
      revision,
      updatedBy,
      allowGuestControls: state.allowGuestControls,
      allowAccountMembers: state.allowAccountMembers,
      bufferingPauseBy: state.bufferingPauseBy,
      participants: this.listParticipants(),
      chatMessages: (state.chatMessages ?? []).slice(-MAX_CHAT_MESSAGES),
      expiresAt: state.expiresAt,
      ended: state.ended,
    };
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const path = url.pathname;

    // ── Internal: Initialize Room State ─────────────────────────────────────
    if (request.method === "POST" && path === "/init") {
      const body = (await request.json()) as WatchPartyRoomState;
      await this.saveState(body);
      await this.ctx.storage.setAlarm(body.expiresAt);
      return Response.json({ ok: true, roomCode: body.roomCode });
    }

    // ── Internal: Fetch Current Room State ──────────────────────────────────
    if (request.method === "GET" && path === "/state") {
      const state = await this.loadState();
      const now = Date.now();
      if (!state || state.ended || now >= state.expiresAt) {
        return Response.json({ ok: false, error: "Room expired or ended." }, { status: 404 });
      }
      const snapshot = this.buildStateSnapshot(state, now);
      return Response.json({
        ok: true,
        room: state,
        phase: snapshot.phase,
        participants: snapshot.participants,
        chatMessages: snapshot.chatMessages,
        isPlaying: snapshot.isPlaying,
        positionSec: snapshot.positionSec,
        positionSeconds: snapshot.positionSeconds,
        updatedAtMs: snapshot.updatedAtMs,
        serverNowMs: snapshot.serverNowMs,
        playbackRate: snapshot.playbackRate,
        revision: snapshot.revision,
        updatedBy: snapshot.updatedBy,
        allowGuestControls: snapshot.allowGuestControls,
        bufferingPauseBy: snapshot.bufferingPauseBy,
      });
    }

    // ── Internal: End Room & Disconnect All Guests ──────────────────────────
    if (request.method === "POST" && path === "/end") {
      const state = await this.loadState();
      if (state) {
        state.ended = true;
        state.isPlaying = false;
        state.updatedAt = Date.now();
        await this.saveState(state);
      }
      this.broadcast({ type: "room_ended", reason: "host_ended" });
      for (const ws of this.ctx.getWebSockets()) {
        try {
          ws.close(1000, "Watch party ended");
        } catch {
          // ignore
        }
      }
      return Response.json({ ok: true });
    }

    // ── WebSocket Upgrade (Hibernation API) ─────────────────────────────────
    if (path === "/ws" && request.headers.get("Upgrade")?.toLowerCase() === "websocket") {
      const state = await this.loadState();
      const now = Date.now();
      if (!state || state.ended || now >= state.expiresAt) {
        return new Response("Watch party has ended or expired.", { status: 410 });
      }

      const participantId = url.searchParams.get("pid") || crypto.randomUUID();
      const participantName = (url.searchParams.get("name") || "Guest").slice(0, 32);
      const isHost = url.searchParams.get("host") === "1";
      const isGuest = url.searchParams.get("guest") === "1";

      const pair = new WebSocketPair();
      const [client, server] = Object.values(pair);

      const attachment: ParticipantAttachment = {
        id: participantId,
        name: participantName,
        isHost,
        isGuest,
        isBuffering: false,
        joinedAt: now,
      };
      this.ctx.acceptWebSocket(server);
      server.serializeAttachment(attachment);

      let joinChatMsg: WatchPartyChatMessage | null = null;
      if (state.phase === "lobby") {
        const msgs = state.chatMessages ?? [];
        const recentSameJoin = msgs.some(
          (m) => m.isSystem && m.senderName === participantName && m.text === "joined" && now - m.sentAt < 15_000
        );
        if (!recentSameJoin) {
          joinChatMsg = {
            id: `sys-join-${now}-${Math.random().toString(36).slice(2, 7)}`,
            senderId: participantId,
            senderName: participantName,
            isHost,
            isSystem: true,
            text: "joined",
            sentAt: now,
          };
          state.chatMessages = [...msgs, joinChatMsg].slice(-MAX_CHAT_MESSAGES);
          await this.saveState(state);
        }
      }

      // Send full state snapshot immediately to the newly connected socket
      try {
        server.send(JSON.stringify(this.buildStateSnapshot(state, now)));
      } catch {
        // ignore
      }

      // Notify everyone else of updated participants list
      this.broadcast(
        {
          type: "participants",
          participants: this.listParticipants(),
          joinedName: participantName,
        },
        server
      );
      if (joinChatMsg) {
        this.broadcast({ type: "chat", message: joinChatMsg }, server);
      }

      return new Response(null, { status: 101, webSocket: client });
    }

    return new Response("Not found", { status: 404 });
  }

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    if (typeof message !== "string") return;
    const state = await this.loadState();
    const now = Date.now();
    if (!state || state.ended || now >= state.expiresAt) {
      try {
        ws.send(JSON.stringify({ type: "room_ended", reason: "expired" }));
        ws.close(1000, "Expired");
      } catch {
        // ignore
      }
      return;
    }

    const att = ws.deserializeAttachment() as ParticipantAttachment | null;
    if (!att) return;

    let msg: Record<string, unknown>;
    try {
      msg = JSON.parse(message) as Record<string, unknown>;
    } catch {
      return;
    }

    const type = typeof msg.type === "string" ? msg.type : "";

    // Relay only the visible text. Guests never need a subtitle provider URL.
    if (type === "caption") {
      if (!att.isHost || state.phase !== "playing" || typeof msg.text !== "string") return;
      const caption = msg.text.slice(0, 1200);
      if (caption === (state.caption ?? "")) return;
      state.caption = caption;
      await this.saveState(state);
      this.broadcast({ type: "caption", caption }, ws);
      return;
    }

    if (type === "ping") {
      ws.send(
        JSON.stringify({
          type: "pong",
          serverNow: now,
          serverNowMs: now,
          clientSentAtMs: typeof msg.clientSentAtMs === "number" ? msg.clientSentAtMs : null,
        })
      );
      return;
    }

    if (type === "request_state") {
      ws.send(JSON.stringify(this.buildStateSnapshot(state, now)));
      return;
    }

    // Waiting room / party chat message (all participants allowed)
    if (type === "chat") {
      const rawText = typeof msg.text === "string" ? msg.text : "";
      const text = rawText.replace(/\s+/g, " ").trim().slice(0, MAX_CHAT_TEXT_LEN);
      if (!text) return;
      const msgId =
        typeof msg.clientMsgId === "string" && msg.clientMsgId.trim()
          ? msg.clientMsgId.trim().slice(0, 48)
          : `msg-${now}-${Math.random().toString(36).slice(2, 8)}`;
      const existing = state.chatMessages ?? [];
      if (existing.some((m) => m.id === msgId)) return;
      const chatMsg: WatchPartyChatMessage = {
        id: msgId,
        senderId: att.id,
        senderName: att.name,
        isHost: att.isHost,
        isSystem: false,
        text,
        sentAt: now,
      };
      state.chatMessages = [...existing, chatMsg].slice(-MAX_CHAT_MESSAGES);
      await this.saveState(state);
      this.broadcast({ type: "chat", message: chatMsg });
      return;
    }

    // Host starts playback from the Waiting Room -> transitions everyone into the player in sync
    if (type === "start_show") {
      if (!att.isHost) return;
      const rawPos =
        typeof msg.positionSeconds === "number"
          ? msg.positionSeconds
          : typeof msg.positionSec === "number"
            ? msg.positionSec
            : 0;
      const startPos = typeof rawPos === "number" && Number.isFinite(rawPos) && rawPos >= 0 ? rawPos : 0;
      state.phase = "playing";
      state.isPlaying = true;
      state.positionSec = startPos;
      state.playbackRate = 1.0;
      state.updatedAt = now;
      state.updatedBy = att.id;
      state.revision = (state.revision ?? 0) + 1;
      state.bufferingPauseBy = null;
      state.bufferingPauseUntil = 0;
      await this.saveState(state);
      const snap = this.buildStateSnapshot(state, now);
      this.broadcast({
        ...snap,
        type: "show_started",
        actorName: att.name,
      });
      return;
    }

    // Play / Pause / Seek / Heartbeat
    if (type === "sync" || type === "heartbeat") {
      if (state.phase === "lobby") return;
      const canControl = att.isHost || (type === "sync" && state.allowGuestControls);
      if (!canControl) return;

      const nextPlaying = typeof msg.isPlaying === "boolean" ? msg.isPlaying : state.isPlaying;
      const rawPos =
        typeof msg.positionSeconds === "number"
          ? msg.positionSeconds
          : typeof msg.positionSec === "number"
            ? msg.positionSec
            : undefined;
      const nextPos =
        typeof rawPos === "number" && Number.isFinite(rawPos) && rawPos >= 0
          ? rawPos
          : this.currentProjectedPositionSec(state, now);
      const nextRate =
        typeof msg.playbackRate === "number" && Number.isFinite(msg.playbackRate) && msg.playbackRate > 0
          ? msg.playbackRate
          : (state.playbackRate ?? 1.0);

      state.isPlaying = nextPlaying;
      state.positionSec = nextPos;
      state.playbackRate = nextRate;
      state.updatedAt = now;
      state.updatedBy = att.id;
      if (type === "sync") {
        state.revision = (state.revision ?? 0) + 1;
        if (nextPlaying) {
          state.bufferingPauseBy = null;
          state.bufferingPauseUntil = 0;
        }
      } else if (typeof state.revision !== "number") {
        state.revision = 1;
      }
      await this.saveState(state);

      this.broadcast(
        {
          type,
          isPlaying: state.isPlaying && !state.bufferingPauseBy,
          positionSec: state.positionSec,
          positionSeconds: state.positionSec,
          updatedAt: now,
          updatedAtMs: now,
          serverNowMs: now,
          playbackRate: state.playbackRate,
          revision: state.revision,
          updatedBy: att.id,
          actorName: att.name,
          bufferingPauseBy: state.bufferingPauseBy,
        },
        ws
      );
      ws.send(
        JSON.stringify({
          type: "sync_ack",
          revision: state.revision,
          updatedAtMs: now,
          serverNowMs: now,
        })
      );
      return;
    }

    // Host toggles allowGuestControls live
    if (type === "set_guest_controls" && att.isHost) {
      if (typeof msg.allowGuestControls === "boolean") {
        state.allowGuestControls = msg.allowGuestControls;
        state.updatedAt = now;
        await this.saveState(state);
        this.broadcast({
          type: "settings",
          allowGuestControls: state.allowGuestControls,
          allowAccountMembers: state.allowAccountMembers,
        });
      }
      return;
    }

    // Buffering coordination with 12-second safety cap
    if (type === "buffer_start") {
      att.isBuffering = true;
      ws.serializeAttachment(att);

      if (state.isPlaying && !state.bufferingPauseBy) {
        state.positionSec = this.currentProjectedPositionSec(state, now);
        state.updatedAt = now;
        state.updatedBy = att.id;
        state.revision = (state.revision ?? 0) + 1;
        state.bufferingPauseBy = att.name;
        state.bufferingPauseUntil = now + BUFFER_SAFETY_CAP_MS;
        await this.saveState(state);
        await this.ctx.storage.setAlarm(Math.min(state.expiresAt, state.bufferingPauseUntil));
        this.broadcast({
          type: "buffering",
          bufferingBy: att.name,
          isPlaying: false,
          positionSec: state.positionSec,
          positionSeconds: state.positionSec,
          updatedAt: now,
          updatedAtMs: now,
          serverNowMs: now,
          playbackRate: state.playbackRate ?? 1.0,
          revision: state.revision,
          updatedBy: att.id,
          participants: this.listParticipants(),
        });
      } else {
        this.broadcast({ type: "participants", participants: this.listParticipants() });
      }
      return;
    }

    if (type === "buffer_end") {
      att.isBuffering = false;
      ws.serializeAttachment(att);

      const anyoneBuffering = this.listParticipants().some((p) => p.isBuffering);
      if (!anyoneBuffering && state.bufferingPauseBy) {
        state.bufferingPauseBy = null;
        state.bufferingPauseUntil = 0;
        state.updatedAt = now;
        state.updatedBy = att.id;
        state.revision = (state.revision ?? 0) + 1;
        await this.saveState(state);
        this.broadcast({
          type: "buffering_resolved",
          isPlaying: state.isPlaying,
          positionSec: state.positionSec,
          positionSeconds: state.positionSec,
          updatedAt: now,
          updatedAtMs: now,
          serverNowMs: now,
          playbackRate: state.playbackRate ?? 1.0,
          revision: state.revision,
          updatedBy: att.id,
          participants: this.listParticipants(),
        });
      } else {
        this.broadcast({ type: "participants", participants: this.listParticipants() });
      }
      return;
    }
  }

  async webSocketClose(ws: WebSocket): Promise<void> {
    const att = ws.deserializeAttachment() as ParticipantAttachment | null;
    const state = await this.loadState();
    const now = Date.now();
    if (state && !state.ended) {
      if (att?.isHost && state.caption) {
        state.caption = "";
        await this.saveState(state);
        this.broadcast({ type: "caption", caption: "" });
      }
      // If the buffering participant disconnected, immediately release the buffer pause
      if (att && state.bufferingPauseBy === att.name) {
        state.bufferingPauseBy = null;
        state.bufferingPauseUntil = 0;
        state.updatedAt = now;
        state.updatedBy = att.id;
        state.revision = (state.revision ?? 0) + 1;
        await this.saveState(state);
        this.broadcast({
          type: "buffering_resolved",
          isPlaying: state.isPlaying,
          positionSec: state.positionSec,
          positionSeconds: state.positionSec,
          updatedAt: now,
          updatedAtMs: now,
          serverNowMs: now,
          playbackRate: state.playbackRate ?? 1.0,
          revision: state.revision,
          updatedBy: att.id,
          participants: this.listParticipants(),
        });
      } else {
        this.broadcast({
          type: "participants",
          participants: this.listParticipants(),
          leftName: att?.name,
        });
      }
    }
  }

  async webSocketError(ws: WebSocket): Promise<void> {
    try {
      ws.close(1011, "WebSocket error");
    } catch {
      // ignore
    }
    await this.webSocketClose(ws);
  }

  async alarm(): Promise<void> {
    const state = await this.loadState();
    const now = Date.now();
    if (!state || state.ended) return;

    // 1. Auto-expire room after 5 hours
    if (now >= state.expiresAt) {
      state.ended = true;
      state.isPlaying = false;
      await this.saveState(state);
      this.broadcast({ type: "room_ended", reason: "expired" });
      for (const ws of this.ctx.getWebSockets()) {
        try {
          ws.close(1000, "Room expired");
        } catch {
          // ignore
        }
      }
      return;
    }

    // 2. Buffering safety cap (12s) — never let a disconnected/slow guest freeze the room
    if (state.bufferingPauseBy && state.bufferingPauseUntil > 0 && now >= state.bufferingPauseUntil) {
      state.bufferingPauseBy = null;
      state.bufferingPauseUntil = 0;
      state.updatedAt = now;
      state.updatedBy = "server";
      state.revision = (state.revision ?? 0) + 1;
      await this.saveState(state);
      this.broadcast({
        type: "buffering_resolved",
        isPlaying: state.isPlaying,
        positionSec: state.positionSec,
        positionSeconds: state.positionSec,
        updatedAt: now,
        updatedAtMs: now,
        serverNowMs: now,
        playbackRate: state.playbackRate ?? 1.0,
        revision: state.revision,
        updatedBy: "server",
        participants: this.listParticipants(),
      });
      await this.ctx.storage.setAlarm(state.expiresAt);
    }
  }
}
