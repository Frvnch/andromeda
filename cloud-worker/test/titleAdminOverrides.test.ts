import { beforeEach, describe, expect, it } from "vitest";
import {
  handleTitleAdminOverridesRoute,
  resetTitleAdminOverridesModuleCacheForTests,
  type CamOverrideRow,
  type TitleAdminRouteDeps,
  type TitleCornerNotificationRow,
} from "../src/titleAdminOverrides";

class InMemoryOverridesDb {
  camOverrides: CamOverrideRow[] = [];
  notifications: TitleCornerNotificationRow[] = [];

  prepare(sql: string) {
    const trimmed = sql.replace(/\s+/g, " ").trim();
    let params: unknown[] = [];

    const stmt = {
      bind: (...args: unknown[]) => {
        params = args;
        return stmt;
      },
      run: async () => {
        if (trimmed.startsWith("INSERT INTO cam_badge_overrides")) {
          this.camOverrides.push({
            id: String(params[0]),
            tmdb_id: String(params[1]),
            imdb_id: String(params[2]),
            title: String(params[3]),
            media_type: String(params[4]),
            preferred_server: String(params[5]),
            note: String(params[6]),
            created_at: Number(params[7]),
            updated_at: Number(params[8]),
          });
        } else if (trimmed.startsWith("DELETE FROM cam_badge_overrides")) {
          this.camOverrides = this.camOverrides.filter((r) => r.id !== String(params[0]));
        } else if (trimmed.startsWith("INSERT INTO title_corner_notifications")) {
          this.notifications.push({
            id: String(params[0]),
            tmdb_id: String(params[1]),
            imdb_id: String(params[2]),
            title: String(params[3]),
            media_type: String(params[4]),
            poster_url: String(params[5]),
            year: params[6] == null ? null : Number(params[6]),
            headline: String(params[7]),
            message: String(params[8]),
            linked_server: String(params[9]),
            trigger_mode: String(params[10]),
            duration_ms: Number(params[11]),
            expires_at: params[12] == null ? null : Number(params[12]),
            active: 1,
            created_at: Number(params[13]),
            updated_at: Number(params[14]),
          });
        } else if (trimmed.startsWith("DELETE FROM title_corner_notifications")) {
          this.notifications = this.notifications.filter((r) => r.id !== String(params[0]));
        }
        return { success: true };
      },
      all: async () => {
        if (trimmed.includes("FROM cam_badge_overrides")) {
          return {
            results: [...this.camOverrides].sort((a, b) => b.updated_at - a.updated_at),
          };
        }
        if (trimmed.includes("FROM title_corner_notifications")) {
          const nowMs = Number(params[0] ?? Date.now());
          return {
            results: this.notifications
              .filter((n) => n.active === 1 && (n.expires_at == null || n.expires_at > nowMs))
              .sort((a, b) => b.created_at - a.created_at),
          };
        }
        return { results: [] };
      },
    };
    return stmt;
  }
}

function makeDeps(db: InMemoryOverridesDb, role: "admin" | "viewer" | null, nowMs = 1_700_000_000_000): TitleAdminRouteDeps {
  let seq = 1;
  return {
    db: db as unknown as D1Database,
    requireSession: async (_req, requiredRole) => {
      if (!role) {
        return { response: new Response(JSON.stringify({ ok: false, error: "Unauthorized" }), { status: 401 }) };
      }
      if (requiredRole === "admin" && role !== "admin") {
        return { response: new Response(JSON.stringify({ ok: false, error: "Forbidden" }), { status: 403 }) };
      }
      return { session: { user_id: "u1", role } };
    },
    readJsonBody: async <T>(req: Request) => {
      try {
        return (await req.json()) as T;
      } catch {
        return null;
      }
    },
    jsonResponse: (payload, status = 200) =>
      new Response(JSON.stringify(payload), {
        status,
        headers: { "Content-Type": "application/json" },
      }),
    errorResponse: (message, status, code) =>
      new Response(JSON.stringify({ ok: false, error: message, code }), {
        status,
        headers: { "Content-Type": "application/json" },
      }),
    randomId: (prefix) => `${prefix}_${seq++}`,
    now: () => nowMs,
  };
}

describe("titleAdminOverrides standalone module", () => {
  beforeEach(() => {
    resetTitleAdminOverridesModuleCacheForTests();
  });

  it("creates, serves, and deletes CAM badge overrides for Doomsday", async () => {
    const db = new InMemoryOverridesDb();
    const adminDeps = makeDeps(db, "admin");

    const createReq = new Request("https://cloud.example/v1/admin/cam-overrides", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        title: "Avengers: Doomsday",
        tmdbId: "tmdb:1003596",
        imdbId: "TT21357150",
        mediaType: "movie",
        preferredServer: "Titan",
        note: "4K clean leak confirmed on Titan",
      }),
    });
    const createRes = await handleTitleAdminOverridesRoute(createReq, "/v1/admin/cam-overrides", adminDeps);
    expect(createRes?.status).toBe(201);
    const created = (await createRes!.json()) as { ok: boolean; rule: { id: string; tmdbId: string; imdbId: string; preferredServer: string } };
    expect(created.ok).toBe(true);
    expect(created.rule.tmdbId).toBe("1003596");
    expect(created.rule.imdbId).toBe("tt21357150");
    expect(created.rule.preferredServer).toBe("Titan");

    // Public catalog endpoint returns the rule
    const publicRes = await handleTitleAdminOverridesRoute(
      new Request("https://cloud.example/v1/catalog/cam-overrides"),
      "/v1/catalog/cam-overrides",
      makeDeps(db, null)
    );
    const listBody = (await publicRes!.json()) as { ok: boolean; rules: Array<{ title: string }> };
    expect(listBody.rules).toHaveLength(1);
    expect(listBody.rules[0]).not.toHaveProperty("note");
    expect(listBody.rules[0].title).toBe("Avengers: Doomsday");

    // Viewer cannot delete
    const forbiddenRes = await handleTitleAdminOverridesRoute(
      new Request(`https://cloud.example/v1/admin/cam-overrides/${created.rule.id}`, { method: "DELETE" }),
      `/v1/admin/cam-overrides/${created.rule.id}`,
      makeDeps(db, "viewer")
    );
    expect(forbiddenRes?.status).toBe(403);

    // Admin deletes
    const deleteRes = await handleTitleAdminOverridesRoute(
      new Request(`https://cloud.example/v1/admin/cam-overrides/${created.rule.id}`, { method: "DELETE" }),
      `/v1/admin/cam-overrides/${created.rule.id}`,
      adminDeps
    );
    expect(deleteRes?.status).toBe(200);

    const afterRes = await handleTitleAdminOverridesRoute(
      new Request("https://cloud.example/v1/catalog/cam-overrides"),
      "/v1/catalog/cam-overrides",
      makeDeps(db, null)
    );
    const afterBody = (await afterRes!.json()) as { rules: unknown[] };
    expect(afterBody.rules).toHaveLength(0);
  });

  it("creates, serves, filters expired, and deletes title-linked corner pop-ups", async () => {
    const db = new InMemoryOverridesDb();
    const now = 1_700_000_000_000;
    const adminDeps = makeDeps(db, "admin", now);

    const createRes = await handleTitleAdminOverridesRoute(
      new Request("https://cloud.example/v1/admin/title-popups", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          title: "Avengers: Doomsday",
          tmdbId: "1003596",
          mediaType: "movie",
          year: 2026,
          headline: "Now available in 4K, non-CAMRip version",
          message: "Use server Titan for the clean 4K stream.",
          linkedServer: "Titan",
          triggerMode: "both",
          durationMs: 6000,
          expiresAt: now + 60_000,
        }),
      }),
      "/v1/admin/title-popups",
      adminDeps
    );
    expect(createRes?.status).toBe(201);
    const created = (await createRes!.json()) as {
      ok: boolean;
      notification: { id: string; linkedServer: string; durationMs: number; triggerMode: string };
    };
    expect(created.notification.linkedServer).toBe("Titan");
    expect(created.notification.durationMs).toBe(6000);
    expect(created.notification.triggerMode).toBe("both");

    // Viewer fetches active pop-ups before expiry
    const activeRes = await handleTitleAdminOverridesRoute(
      new Request("https://cloud.example/v1/notifications/title-popups"),
      "/v1/notifications/title-popups",
      makeDeps(db, "viewer", now + 10_000)
    );
    expect(activeRes?.status).toBe(200);
    const activeBody = (await activeRes!.json()) as { notifications: Array<{ headline: string }> };
    expect(activeBody.notifications).toHaveLength(1);
    expect(activeBody.notifications[0].headline).toBe("Now available in 4K, non-CAMRip version");

    // After expiry, it is no longer served
    const expiredRes = await handleTitleAdminOverridesRoute(
      new Request("https://cloud.example/v1/notifications/title-popups"),
      "/v1/notifications/title-popups",
      makeDeps(db, "viewer", now + 120_000)
    );
    const expiredBody = (await expiredRes!.json()) as { notifications: unknown[] };
    expect(expiredBody.notifications).toHaveLength(0);

    // Unrelated route returns null so router falls through
    const passThrough = await handleTitleAdminOverridesRoute(
      new Request("https://cloud.example/v1/health"),
      "/v1/health",
      adminDeps
    );
    expect(passThrough).toBeNull();
  });
});
