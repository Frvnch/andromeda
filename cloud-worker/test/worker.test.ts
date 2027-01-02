import { describe, expect, it, vi } from "vitest";
import {
  handleRequest,
  normalizeStremioManifestUrl,
  resetWorkerUsageStateForTests,
  type Env,
} from "../src/index";
import { DEFAULT_RELEASE_MANIFEST } from "../src/releases";
import {
  fetchUserSimklLibrary,
  parseSimklAllItemsPayload,
  parseSimklUserStats,
} from "../src/simkl";
import {
  isAllowedTorBoxHost,
  isSsrfSafeHttpUrl,
  rewriteHlsPlaylist,
  signStreamToken,
  verifyStreamToken,
} from "../src/streamProxy";
import {
  base64UrlToBytes,
  buildVapidAuthHeader,
  bytesToBase64Url,
  encryptWebPushPayload,
  generateVapidKeys,
} from "../src/webpush";

/**
 * Lightweight deterministic in-memory D1 simulator for end-to-end Worker verification.
 */
class MockD1Database {
  vault = new Map<string, { key: string; encrypted_value: string; updated_at: number }>();
  users = new Map<string, Record<string, unknown>>();
  inviteCodes = new Map<string, Record<string, unknown>>();
  sessions = new Map<string, Record<string, unknown>>();
  codeRequests = new Map<string, Record<string, unknown>>();
  pushSubscriptions = new Map<string, Record<string, unknown>>();
  sportsAddons = new Map<string, Record<string, unknown>>();
  appSettings = new Map<string, { key: string; value: string; updated_at: number }>();
  imdbRatings = new Map<string, { tconst: string; rating: number; votes: number; updated_at: number }>();
  feedbackReports = new Map<string, Record<string, unknown>>();
  workerDailyUsage = new Map<string, { day_utc: string; request_count: number; updated_at: number }>();

  async batch(stmts: Array<{ run(): Promise<unknown> }>) {
    const out = [];
    for (const s of stmts) out.push(await s.run());
    return out;
  }

  prepare(sql: string) {
    const db = this;
    const norm = sql.replace(/\s+/g, " ").trim();
    const bound: unknown[] = [];

    const stmt = {
      bind(...args: unknown[]) {
        bound.push(...args);
        return stmt;
      },
      async first<T>(): Promise<T | null> {
        const res = await stmt.all<T>();
        return res.results[0] ?? null;
      },
      async all<T>(): Promise<{ results: T[] }> {
        if (norm.startsWith("SELECT token_hash, user_id, role")) {
          const s = db.sessions.get(String(bound[0]));
          return { results: s ? ([{ ...s }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT key, encrypted_value, updated_at FROM app_vault WHERE key = ?")) {
          const v = db.vault.get(String(bound[0]));
          return { results: v ? ([{ ...v }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM users WHERE username = ? COLLATE NOCASE AND role = 'viewer'")) {
          const target = String(bound[0]).toLowerCase();
          const hit = [...db.users.values()].find(
            (u) => u.role === "viewer" && String(u.username).toLowerCase() === target
          );
          return { results: hit ? ([{ ...hit }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT id, created_at FROM code_requests WHERE ip_hash = ? AND created_at > ?")) {
          const rows = [...db.codeRequests.values()]
            .filter((r) => r.ip_hash === bound[0] && Number(r.created_at) > Number(bound[1]))
            .sort((a, b) => Number(b.created_at) - Number(a.created_at));
          return { results: rows.slice(0, 1).map((r) => ({ id: r.id, created_at: r.created_at })) as T[] };
        }
        if (norm.startsWith("SELECT COUNT(*) AS cnt FROM code_requests WHERE ip_hash = ? AND created_at > ?")) {
          const cnt = [...db.codeRequests.values()].filter(
            (r) => r.ip_hash === bound[0] && Number(r.created_at) > Number(bound[1])
          ).length;
          return { results: [{ cnt }] as T[] };
        }
        if (norm.startsWith("SELECT id, status, created_at FROM code_requests WHERE requester_name = ?")) {
          const target = String(bound[0]).toLowerCase();
          const cutoff = Number(bound[1]);
          const rows = [...db.codeRequests.values()]
            .filter(
              (r) =>
                String(r.requester_name).toLowerCase() === target &&
                (r.status === "pending" || Number(r.created_at) > cutoff)
            )
            .sort((a, b) => Number(b.created_at) - Number(a.created_at));
          return { results: rows.slice(0, 1).map((r) => ({ id: r.id, status: r.status, created_at: r.created_at })) as T[] };
        }
        if (norm.startsWith("SELECT COUNT(*) AS cnt FROM code_requests WHERE created_at > ?")) {
          const cnt = [...db.codeRequests.values()].filter(
            (r) => Number(r.created_at) > Number(bound[0])
          ).length;
          return { results: [{ cnt }] as T[] };
        }
        if (norm.startsWith("SELECT * FROM code_requests WHERE status = 'pending'")) {
          const rows = [...db.codeRequests.values()]
            .filter((r) => r.status === "pending")
            .sort((a, b) => Number(b.created_at) - Number(a.created_at));
          return { results: rows.map((r) => ({ ...r })) as T[] };
        }
        if (norm.startsWith("SELECT * FROM code_requests WHERE action_token_hash = ?")) {
          const hit = [...db.codeRequests.values()].find((r) => r.action_token_hash === bound[0]);
          return { results: hit ? ([{ ...hit }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM code_requests WHERE id = ?")) {
          const hit = db.codeRequests.get(String(bound[0]));
          return { results: hit ? ([{ ...hit }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM users WHERE role = 'viewer'")) {
          const rows = [...db.users.values()]
            .filter((u) => u.role === "viewer")
            .sort((a, b) => Number(b.created_at) - Number(a.created_at))
            .map((u) => ({ ...u }));
          return { results: rows as T[] };
        }
        if (norm.startsWith("SELECT id FROM users WHERE username = ?")) {
          const target = String(bound[0]).toLowerCase();
          const hit = [...db.users.values()].find(
            (u) => String(u.username).toLowerCase() === target
          );
          return { results: hit ? ([{ id: hit.id }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT id FROM users WHERE id = ? AND role = 'viewer'")) {
          const u = db.users.get(String(bound[0]));
          return { results: u && u.role === "viewer" ? ([{ id: u.id }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM users WHERE id = ? AND role = 'viewer'")) {
          const u = db.users.get(String(bound[0]));
          return { results: u && u.role === "viewer" ? ([{ ...u }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM users WHERE id = ?")) {
          const u = db.users.get(String(bound[0]));
          return { results: u ? ([{ ...u }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT id, user_id, code_hash, code_display, code_type, created_at, used_at, revoked_at FROM invite_codes WHERE user_id = ?")) {
          const rows = [...db.inviteCodes.values()]
            .filter((c) => c.user_id === bound[0])
            .sort((a, b) => Number(b.created_at) - Number(a.created_at));
          return { results: rows.slice(0, 1).map((c) => ({ ...c })) as T[] };
        }
        if (norm.startsWith("SELECT id, user_id, code_hash, code_display, code_type, created_at, used_at, revoked_at FROM invite_codes WHERE code_hash = ?")) {
          const hit = [...db.inviteCodes.values()].find((c) => c.code_hash === bound[0]);
          return { results: hit ? ([{ ...hit }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT id, endpoint, p256dh, auth, device_label FROM push_subscriptions")) {
          const rows = [...db.pushSubscriptions.values()].sort(
            (a, b) => Number(b.created_at) - Number(a.created_at)
          );
          return { results: rows.map((r) => ({ ...r })) as T[] };
        }
        if (norm.startsWith("SELECT value, updated_at FROM app_settings WHERE key = ?")) {
          const s = db.appSettings.get(String(bound[0]));
          return { results: s ? ([{ value: s.value, updated_at: s.updated_at }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM sports_addons WHERE enabled = 1")) {
          const rows = [...db.sportsAddons.values()]
            .filter((a) => Number(a.enabled) === 1)
            .sort((a, b) => Number(a.created_at) - Number(b.created_at));
          return { results: rows.map((r) => ({ ...r })) as T[] };
        }
        if (norm.startsWith("SELECT * FROM sports_addons ORDER BY created_at ASC")) {
          const rows = [...db.sportsAddons.values()].sort(
            (a, b) => Number(a.created_at) - Number(b.created_at)
          );
          return { results: rows.map((r) => ({ ...r })) as T[] };
        }
        if (norm.startsWith("SELECT * FROM sports_addons WHERE id = ?")) {
          const hit = db.sportsAddons.get(String(bound[0]));
          return { results: hit ? ([{ ...hit }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT tconst, rating, votes FROM imdb_ratings WHERE tconst IN")) {
          const set = new Set(bound.map(String));
          const rows = [...db.imdbRatings.values()].filter((r) => set.has(r.tconst));
          return { results: rows as T[] };
        }
        if (norm.startsWith("SELECT id, username, status FROM users WHERE id = ?")) {
          const u = db.users.get(String(bound[0]));
          return {
            results: u
              ? ([{ id: u.id, username: u.username, status: u.status }] as T[])
              : [],
          };
        }
        if (norm.startsWith("SELECT COUNT(*) AS cnt FROM feedback_reports WHERE user_id = ? AND created_at > ?")) {
          const cnt = [...db.feedbackReports.values()].filter(
            (r) => r.user_id === bound[0] && Number(r.created_at) > Number(bound[1])
          ).length;
          return { results: [{ cnt }] as T[] };
        }
        if (norm.startsWith("SELECT SUM(CASE WHEN is_read = 0")) {
          const all = [...db.feedbackReports.values()];
          const unread_count = all.filter((r) => Number(r.is_read) === 0).length;
          const open_count = all.filter((r) => r.status === "open").length;
          return { results: [{ unread_count, open_count, total_count: all.length }] as T[] };
        }
        if (norm.startsWith("SELECT id, username, profile_name, category, subject, platform, app_version, created_at FROM feedback_reports WHERE is_read = 0")) {
          const rows = [...db.feedbackReports.values()]
            .filter((r) => Number(r.is_read) === 0)
            .sort((a, b) => Number(b.created_at) - Number(a.created_at));
          return { results: rows.slice(0, 1).map((r) => ({ ...r })) as T[] };
        }
        if (norm.startsWith("SELECT * FROM feedback_reports WHERE id = ?")) {
          const hit = db.feedbackReports.get(String(bound[0]));
          return { results: hit ? ([{ ...hit }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT id FROM feedback_reports WHERE id = ?")) {
          const hit = db.feedbackReports.get(String(bound[0]));
          return { results: hit ? ([{ id: hit.id }] as T[]) : [] };
        }
        if (norm.startsWith("SELECT * FROM feedback_reports")) {
          let rows = [...db.feedbackReports.values()];
          let bindIdx = 0;
          if (norm.includes("status = ?")) {
            const targetStatus = String(bound[bindIdx++]);
            rows = rows.filter((r) => r.status === targetStatus);
          }
          if (norm.includes("is_read = 0")) {
            rows = rows.filter((r) => Number(r.is_read) === 0);
          }
          const limit = Number(bound[bindIdx] ?? 100);
          rows.sort((a, b) => Number(b.created_at) - Number(a.created_at));
          return { results: rows.slice(0, limit).map((r) => ({ ...r })) as T[] };
        }
        if (norm.startsWith("SELECT request_count FROM worker_daily_usage WHERE day_utc = ?")) {
          const hit = db.workerDailyUsage.get(String(bound[0]));
          return { results: hit ? ([{ request_count: hit.request_count }] as T[]) : [] };
        }
        throw new Error(`Unhandled SELECT in MockD1: ${norm}`);
      },
      async run(): Promise<{ meta: { changes: number } }> {
        if (norm.startsWith("INSERT INTO worker_daily_usage")) {
          const day = String(bound[0]);
          const delta = Number(bound[1]);
          const updatedAt = Number(bound[2]);
          const prev = db.workerDailyUsage.get(day);
          db.workerDailyUsage.set(day, {
            day_utc: day,
            request_count: (prev?.request_count ?? 0) + delta,
            updated_at: updatedAt,
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("INSERT INTO sessions")) {
          const [token_hash, user_id, device_name, created_at, last_seen_at] = bound;
          const role = norm.includes("'admin'") ? "admin" : "viewer";
          const actualUserId = role === "admin" ? "admin" : String(user_id);
          const actualDevice = role === "admin" ? String(user_id) : String(device_name);
          const actualCreated = role === "admin" ? Number(device_name) : Number(created_at);
          const actualSeen = role === "admin" ? Number(created_at) : Number(last_seen_at);
          db.sessions.set(String(token_hash), {
            token_hash: String(token_hash),
            user_id: actualUserId,
            role,
            device_name: actualDevice,
            created_at: actualCreated,
            last_seen_at: actualSeen,
            revoked_at: null,
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE sessions SET last_seen_at = ?")) {
          const s = db.sessions.get(String(bound[1]));
          if (s) s.last_seen_at = Number(bound[0]);
          return { meta: { changes: s ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE sessions SET revoked_at = ? WHERE user_id = ?")) {
          let changes = 0;
          for (const s of db.sessions.values()) {
            if (s.user_id === bound[1] && s.revoked_at === null) {
              s.revoked_at = Number(bound[0]);
              changes++;
            }
          }
          return { meta: { changes } };
        }
        if (norm.startsWith("INSERT INTO app_vault")) {
          db.vault.set(String(bound[0]), {
            key: String(bound[0]),
            encrypted_value: String(bound[1]),
            updated_at: Number(bound[2]),
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("INSERT INTO code_requests")) {
          const [id, requester_name, request_type, note, device_name, ip_hash, action_token_hash, created_at] = bound;
          db.codeRequests.set(String(id), {
            id: String(id),
            requester_name: String(requester_name),
            request_type: String(request_type),
            note: String(note),
            device_name: String(device_name),
            ip_hash: String(ip_hash),
            status: "pending",
            action_token_hash: String(action_token_hash),
            resolved_user_id: null,
            generated_code_masked: null,
            created_at: Number(created_at),
            resolved_at: null,
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE code_requests SET status = 'approved'")) {
          const r = db.codeRequests.get(String(bound[3]));
          if (r) {
            r.status = "approved";
            r.resolved_user_id = String(bound[0]);
            r.generated_code_masked = String(bound[1]);
            r.action_token_hash = null;
            r.resolved_at = Number(bound[2]);
          }
          return { meta: { changes: r ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE code_requests SET status = 'declined'")) {
          const r = db.codeRequests.get(String(bound[1]));
          if (r) {
            r.status = "declined";
            r.action_token_hash = null;
            r.resolved_at = Number(bound[0]);
          }
          return { meta: { changes: r ? 1 : 0 } };
        }
        if (norm.startsWith("ALTER TABLE users ADD COLUMN avatar_id")) {
          return { meta: { changes: 0 } };
        }
        if (norm.startsWith("INSERT INTO users")) {
          if (norm.includes("'admin'")) {
            if (norm.includes("avatar_id")) {
              const [id, username, avatar_id, avatar_color, avatar_image_url, profile_state_json, encrypted_secrets_json, last_synced_at, created_at, updated_at] = bound;
              db.users.set(String(id), {
                id: String(id),
                username: String(username),
                avatar_id: avatar_id ?? null,
                avatar_color: String(avatar_color),
                avatar_image_url: avatar_image_url ?? null,
                role: "admin",
                status: "active",
                profile_state_json: String(profile_state_json ?? "{}"),
                encrypted_secrets_json: String(encrypted_secrets_json ?? ""),
                last_code_generated_at: null,
                last_redeemed_at: null,
                last_synced_at: Number(last_synced_at),
                created_at: Number(created_at),
                updated_at: Number(updated_at),
              });
              return { meta: { changes: 1 } };
            }
            const [id, username, avatar_color, avatar_image_url, profile_state_json, encrypted_secrets_json, last_synced_at, created_at, updated_at] = bound;
            db.users.set(String(id), {
              id: String(id),
              username: String(username),
              avatar_id: null,
              avatar_color: String(avatar_color),
              avatar_image_url: avatar_image_url ?? null,
              role: "admin",
              status: "active",
              profile_state_json: String(profile_state_json ?? "{}"),
              encrypted_secrets_json: String(encrypted_secrets_json ?? ""),
              last_code_generated_at: null,
              last_redeemed_at: null,
              last_synced_at: Number(last_synced_at),
              created_at: Number(created_at),
              updated_at: Number(updated_at),
            });
            return { meta: { changes: 1 } };
          }
          if (norm.includes("avatar_id")) {
            const [id, username, avatar_id, avatar_color, last_code_generated_at, created_at, updated_at] = bound;
            db.users.set(String(id), {
              id: String(id),
              username: String(username),
              avatar_id: avatar_id ?? null,
              avatar_color: String(avatar_color),
              avatar_image_url: null,
              role: "viewer",
              status: "active",
              profile_state_json: "{}",
              encrypted_secrets_json: "",
              last_code_generated_at: Number(last_code_generated_at),
              last_redeemed_at: null,
              last_synced_at: null,
              created_at: Number(created_at),
              updated_at: Number(updated_at),
            });
            return { meta: { changes: 1 } };
          }
          const [id, username, avatar_color, last_code_generated_at, created_at, updated_at] = bound;
          db.users.set(String(id), {
            id: String(id),
            username: String(username),
            avatar_id: null,
            avatar_color: String(avatar_color),
            avatar_image_url: null,
            role: "viewer",
            status: "active",
            profile_state_json: "{}",
            encrypted_secrets_json: "",
            last_code_generated_at: Number(last_code_generated_at),
            last_redeemed_at: null,
            last_synced_at: null,
            created_at: Number(created_at),
            updated_at: Number(updated_at),
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE users SET encrypted_secrets_json = ?, updated_at = ? WHERE id = ?")) {
          const u = db.users.get(String(bound[2]));
          if (u) {
            u.encrypted_secrets_json = String(bound[0]);
            u.updated_at = Number(bound[1]);
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE invite_codes SET revoked_at = ? WHERE user_id = ?")) {
          let changes = 0;
          for (const c of db.inviteCodes.values()) {
            if (c.user_id === bound[1] && c.used_at === null && c.revoked_at === null) {
              c.revoked_at = Number(bound[0]);
              changes++;
            }
          }
          return { meta: { changes } };
        }
        if (norm.startsWith("INSERT INTO invite_codes")) {
          const [id, user_id, code_hash, code_display, code_type, created_at] = bound;
          db.inviteCodes.set(String(id), {
            id: String(id),
            user_id: String(user_id),
            code_hash: String(code_hash),
            code_display: String(code_display),
            code_type: String(code_type),
            created_at: Number(created_at),
            used_at: null,
            revoked_at: null,
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE users SET last_code_generated_at = ?")) {
          const u = db.users.get(String(bound[2]));
          if (u) {
            u.last_code_generated_at = Number(bound[0]);
            u.updated_at = Number(bound[1]);
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE users SET status = 'revoked'")) {
          const u = db.users.get(String(bound[1]));
          if (u) {
            u.status = "revoked";
            u.updated_at = Number(bound[0]);
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE users SET status = 'active'")) {
          const u = db.users.get(String(bound[1]));
          if (u) {
            u.status = "active";
            u.updated_at = Number(bound[0]);
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE invite_codes SET used_at = ?, code_display = ? WHERE id = ? AND used_at IS NULL AND revoked_at IS NULL")) {
          const c = db.inviteCodes.get(String(bound[2]));
          if (c && c.used_at === null && c.revoked_at === null) {
            c.used_at = Number(bound[0]);
            c.code_display = String(bound[1]);
            return { meta: { changes: 1 } };
          }
          return { meta: { changes: 0 } };
        }
        if (norm.startsWith("UPDATE users SET last_redeemed_at = ?")) {
          const u = db.users.get(String(bound[2]));
          if (u) {
            u.last_redeemed_at = Number(bound[0]);
            u.updated_at = Number(bound[1]);
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE users SET username = ?, avatar_id = ?")) {
          const u = db.users.get(String(bound[8]));
          if (u) {
            u.username = bound[0];
            u.avatar_id = bound[1] ?? null;
            u.avatar_color = bound[2];
            u.avatar_image_url = bound[3];
            u.profile_state_json = bound[4];
            u.encrypted_secrets_json = bound[5];
            u.last_synced_at = bound[6];
            u.updated_at = bound[7];
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE users SET username = ?")) {
          const u = db.users.get(String(bound[7]));
          if (u) {
            u.username = bound[0];
            u.avatar_color = bound[1];
            u.avatar_image_url = bound[2];
            u.profile_state_json = bound[3];
            u.encrypted_secrets_json = bound[4];
            u.last_synced_at = bound[5];
            u.updated_at = bound[6];
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("UPDATE users SET avatar_color = ?")) {
          const u = db.users.get(String(bound[6]));
          if (u) {
            u.avatar_color = bound[0];
            u.avatar_image_url = bound[1];
            u.profile_state_json = bound[2];
            u.encrypted_secrets_json = bound[3];
            u.last_synced_at = bound[4];
            u.updated_at = bound[5];
          }
          return { meta: { changes: u ? 1 : 0 } };
        }
        if (norm.startsWith("DELETE FROM sessions WHERE user_id = ?")) {
          for (const [k, s] of db.sessions.entries()) {
            if (s.user_id === bound[0]) db.sessions.delete(k);
          }
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("DELETE FROM invite_codes WHERE user_id = ?")) {
          for (const [k, c] of db.inviteCodes.entries()) {
            if (c.user_id === bound[0]) db.inviteCodes.delete(k);
          }
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("DELETE FROM users WHERE id = ?")) {
          db.users.delete(String(bound[0]));
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("INSERT INTO push_subscriptions")) {
          const [id, endpoint, p256dh, auth, device_label, created_at] = bound;
          db.pushSubscriptions.set(String(endpoint), {
            id: String(id),
            endpoint: String(endpoint),
            p256dh: String(p256dh),
            auth: String(auth),
            device_label: String(device_label),
            created_at: Number(created_at),
            last_used_at: null,
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("INSERT INTO app_settings")) {
          db.appSettings.set(String(bound[0]), {
            key: String(bound[0]),
            value: String(bound[1]),
            updated_at: Number(bound[2]),
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("INSERT INTO sports_addons")) {
          const [id, manifest_url, name, version, icon_url, description, capabilities_json, created_at, updated_at] = bound;
          const existing = [...db.sportsAddons.values()].find((a) => a.manifest_url === manifest_url);
          const finalId = existing ? String(existing.id) : String(id);
          db.sportsAddons.set(finalId, {
            id: finalId,
            manifest_url: String(manifest_url),
            name: String(name),
            version: String(version),
            icon_url: icon_url ?? null,
            description: String(description),
            capabilities_json: String(capabilities_json),
            enabled: 1,
            created_at: existing ? Number(existing.created_at) : Number(created_at),
            updated_at: Number(updated_at),
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE sports_addons SET")) {
          const [name, version, icon_url, description, capabilities_json, enabled, updated_at, id] = bound;
          const existing = db.sportsAddons.get(String(id));
          if (existing) {
            existing.name = name;
            existing.version = version;
            existing.icon_url = icon_url;
            existing.description = description;
            existing.capabilities_json = capabilities_json;
            existing.enabled = enabled;
            existing.updated_at = updated_at;
          }
          return { meta: { changes: existing ? 1 : 0 } };
        }
        if (norm.startsWith("DELETE FROM sports_addons WHERE id = ?")) {
          db.sportsAddons.delete(String(bound[0]));
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("INSERT INTO imdb_ratings")) {
          db.imdbRatings.set(String(bound[0]), {
            tconst: String(bound[0]),
            rating: Number(bound[1]),
            votes: Number(bound[2]),
            updated_at: Number(bound[3]),
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE push_subscriptions SET last_used_at = ?")) {
          for (const sub of db.pushSubscriptions.values()) {
            if (sub.id === bound[1]) sub.last_used_at = Number(bound[0]);
          }
          return { meta: { changes: 1 } };
        }
        if (norm === "DELETE FROM push_subscriptions") {
          const cnt = db.pushSubscriptions.size;
          db.pushSubscriptions.clear();
          return { meta: { changes: cnt } };
        }
        if (norm.startsWith("DELETE FROM push_subscriptions WHERE endpoint = ?")) {
          const deleted = db.pushSubscriptions.delete(String(bound[0])) ? 1 : 0;
          return { meta: { changes: deleted } };
        }
        if (norm.startsWith("DELETE FROM push_subscriptions WHERE id = ?")) {
          for (const [ep, sub] of db.pushSubscriptions.entries()) {
            if (sub.id === bound[0]) db.pushSubscriptions.delete(ep);
          }
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("CREATE TABLE IF NOT EXISTS feedback_reports") || norm.startsWith("CREATE INDEX IF NOT EXISTS idx_feedback_reports")) {
          return { meta: { changes: 0 } };
        }
        if (norm.startsWith("INSERT INTO feedback_reports")) {
          const [id, user_id, username, profile_name, category, subject, message, platform, app_version, app_language, created_at, updated_at] = bound;
          db.feedbackReports.set(String(id), {
            id: String(id),
            user_id: String(user_id),
            username: String(username),
            profile_name: String(profile_name),
            category: String(category),
            subject: String(subject),
            message: String(message),
            platform: String(platform),
            app_version: String(app_version),
            app_language: String(app_language),
            status: "open",
            is_read: 0,
            admin_note: "",
            created_at: Number(created_at),
            updated_at: Number(updated_at),
          });
          return { meta: { changes: 1 } };
        }
        if (norm.startsWith("UPDATE feedback_reports SET is_read = ?, status = ?, admin_note = ?, updated_at = ? WHERE id = ?")) {
          const r = db.feedbackReports.get(String(bound[4]));
          if (r) {
            r.is_read = Number(bound[0]);
            r.status = String(bound[1]);
            r.admin_note = String(bound[2]);
            r.updated_at = Number(bound[3]);
          }
          return { meta: { changes: r ? 1 : 0 } };
        }
        if (norm.startsWith("DELETE FROM feedback_reports WHERE id = ?")) {
          const deleted = db.feedbackReports.delete(String(bound[0])) ? 1 : 0;
          return { meta: { changes: deleted } };
        }
        throw new Error(`Unhandled RUN in MockD1: ${norm}`);
      },
    };
    return stmt;
  }
}

function makeEnv(): Env {
  return {
    DB: new MockD1Database() as unknown as D1Database,
    ADMIN_PASSWORD: "super-secret-admin-pass",
    VAULT_ENCRYPTION_KEY: "vault-master-test-key-256bit",
  };
}

async function req(
  env: Env,
  method: string,
  path: string,
  body?: unknown,
  token?: string
): Promise<{ status: number; json: Record<string, any> }> {
  const headers: Record<string, string> = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers["Authorization"] = `Bearer ${token}`;
  const response = await handleRequest(
    new Request(`https://andromeda-cloud.test${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    }),
    env
  );
  return { status: response.status, json: (await response.json()) as Record<string, any> };
}

describe("Andromeda Cloud Worker", () => {
  it("routes title admin and viewer requests through session checks", async () => {
    const env = makeEnv();
    for (const path of ["/v1/admin/title-popups", "/v1/admin/cam-overrides"]) {
      expect((await req(env, "GET", path)).status).toBe(401);
      expect((await req(env, "POST", path, {})).status).toBe(401);
      expect((await req(env, "DELETE", path + "/missing")).status).toBe(401);
    }
    expect((await req(env, "GET", "/v1/notifications/title-popups")).status).toBe(401);
  });

  it("enforces strict one-time-only invite codes and restores full cloud state for Returning Viewers", async () => {
    const env = makeEnv();

    // 1. Admin login rejects wrong passcode and accepts correct one
    const badLogin = await req(env, "POST", "/v1/admin/login", { passcode: "wrong" });
    expect(badLogin.status).toBe(401);

    const login = await req(env, "POST", "/v1/admin/login", {
      passcode: "super-secret-admin-pass",
      deviceName: "Admin Mac",
    });
    expect(login.status).toBe(200);
    const adminToken = login.json.adminToken as string;
    expect(adminToken.length).toBeGreaterThan(20);

    // 2. Admin saves TorBox API key into encrypted cloud vault
    const vaultRes = await req(
      env,
      "POST",
      "/v1/admin/torbox-key",
      { apiKey: "11223344-5566-7788-99aa-bbccddeeff00" },
      adminToken
    );
    expect(vaultRes.status).toBe(200);
    expect(vaultRes.json.hasTorboxKey).toBe(true);

    // 3. Admin creates viewer "Alex" -> receives 1-time code & lastCodeGeneratedAt
    const created = await req(
      env,
      "POST",
      "/v1/admin/users",
      { username: "Alex", avatarColorHex: "#30D158" },
      adminToken
    );
    expect(created.status).toBe(201);
    const firstCode = created.json.code as string;
    const alexId = created.json.user.id as string;
    expect(firstCode).toMatch(/^ANDR-[0-9A-Z]{4}-[0-9A-Z]{4}$/);
    expect(created.json.user.lastCodeGeneratedAt).toBeTypeOf("number");
    expect(created.json.user.activeCode).toBe(firstCode);

    // 4. Alex redeems the one-time code -> gets assigned username + TorBox streaming key
    const firstRedeem = await req(env, "POST", "/v1/auth/redeem", {
      code: firstCode.toLowerCase(),
      mode: "new",
      deviceName: "Alex Mac",
    });
    expect(firstRedeem.status).toBe(200);
    expect(firstRedeem.json.user.username).toBe("Alex");
    expect(firstRedeem.json.isReturningUser).toBe(false);
    expect(firstRedeem.json.torboxApiKey).toBe("11223344-5566-7788-99aa-bbccddeeff00");
    const alexSession = firstRedeem.json.sessionToken as string;

    // 5. Friend tries to reuse the EXACT SAME code -> rejected with 409!
    const replayAttempt = await req(env, "POST", "/v1/auth/redeem", {
      code: firstCode,
      mode: "new",
    });
    expect(replayAttempt.status).toBe(409);
    expect(replayAttempt.json.code).toBe("code_already_used");

    // 6. Alex connects Simkl & changes subtitle prefs -> backed up automatically to cloud
    const pushRes = await req(
      env,
      "PUT",
      "/v1/me/state",
      {
        avatarColorHex: "#BF5AF2",
        profileState: {
          playerSettings: { defaultSpeed: 1.25 },
          simkl: { enabled: true, connected: true, username: "alex_simkl" },
          progress: [{ canonicalId: "tt1234567", title: "Dune", positionMs: 60000, durationMs: 120000 }],
        },
        simklSecrets: {
          clientId: "simkl-client-abc",
          accessToken: "simkl-at-xyz",
          refreshToken: "simkl-rt-999",
          expiresAt: "9999999999999",
        },
      },
      alexSession
    );
    expect(pushRes.status).toBe(200);

    // 7. After an app reset/update, Admin generates a NEW one-time code for Alex
    const regen = await req(
      env,
      "POST",
      `/v1/admin/users/${alexId}/generate-code`,
      {},
      adminToken
    );
    expect(regen.status).toBe(200);
    const reloginCode = regen.json.code as string;
    expect(reloginCode).not.toBe(firstCode);
    expect(regen.json.lastCodeGeneratedAt).toBeGreaterThanOrEqual(created.json.user.lastCodeGeneratedAt);

    // 8. Alex signs back in as Returning Viewer -> EVERYTHING restored automatically!
    const returning = await req(env, "POST", "/v1/auth/redeem", {
      code: reloginCode,
      mode: "returning",
      deviceName: "Alex Chromecast",
    });
    expect(returning.status).toBe(200);
    expect(returning.json.isReturningUser).toBe(true);
    expect(returning.json.user.username).toBe("Alex");
    expect(returning.json.user.avatarColorHex).toBe("#BF5AF2");
    expect(returning.json.torboxApiKey).toBe("11223344-5566-7788-99aa-bbccddeeff00");
    expect(returning.json.profileState.simkl.username).toBe("alex_simkl");
    expect(returning.json.profileState.progress).toHaveLength(1);
    expect(returning.json.simklSecrets.clientId).toBe("simkl-client-abc");
    expect(returning.json.simklSecrets.accessToken).toBe("simkl-at-xyz");

    // 9. Re-using the re-login code is also strictly blocked (409)
    const replayRelogin = await req(env, "POST", "/v1/auth/redeem", { code: reloginCode });
    expect(replayRelogin.status).toBe(409);

    // 10. Admin revokes Alex -> active session immediately denied (401)
    const revokeRes = await req(env, "POST", `/v1/admin/users/${alexId}/revoke`, {}, adminToken);
    expect(revokeRes.status).toBe(200);
    expect(revokeRes.json.user.status).toBe("revoked");

    const blockedPull = await req(env, "GET", "/v1/me/state", undefined, returning.json.sessionToken);
    expect(blockedPull.status).toBe(401);
  });

  it("revokes older unused code when Admin generates a newer code for the same user", async () => {
    const env = makeEnv();
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass" });
    const adminToken = login.json.adminToken as string;

    const created = await req(env, "POST", "/v1/admin/users", { username: "Sarah" }, adminToken);
    const oldCode = created.json.code as string;
    const sarahId = created.json.user.id as string;

    const regen = await req(env, "POST", `/v1/admin/users/${sarahId}/generate-code`, {}, adminToken);
    const newCode = regen.json.code as string;

    // Old unused code is now revoked (410)
    const tryOld = await req(env, "POST", "/v1/auth/redeem", { code: oldCode });
    expect(tryOld.status).toBe(410);

    // New code works cleanly
    const tryNew = await req(env, "POST", "/v1/auth/redeem", { code: newCode });
    expect(tryNew.status).toBe(200);
    expect(tryNew.json.user.username).toBe("Sarah");
  });

  it("enforces spam cooldown on code requests and creates managed user on Admin approval", async () => {
    const env = makeEnv();
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass" });
    const adminToken = login.json.adminToken as string;

    // 1. Viewer submits code request with real name
    const req1Resp = await handleRequest(
      new Request("https://andromeda-cloud.test/v1/requests/code", {
        method: "POST",
        headers: { "Content-Type": "application/json", "CF-Connecting-IP": "198.51.100.10" },
        body: JSON.stringify({ name: "Marc Tremblay", requestType: "new", note: "New Apple TV" }),
      }),
      env
    );
    expect(req1Resp.status).toBe(201);
    const req1Json = (await req1Resp.json()) as Record<string, any>;
    const requestId = req1Json.requestId as string;

    // 2. Immediate second request from same IP is blocked by 15-min spam cooldown (429)
    const spamResp = await handleRequest(
      new Request("https://andromeda-cloud.test/v1/requests/code", {
        method: "POST",
        headers: { "Content-Type": "application/json", "CF-Connecting-IP": "198.51.100.10" },
        body: JSON.stringify({ name: "Spammer", requestType: "new" }),
      }),
      env
    );
    expect(spamResp.status).toBe(429);

    // 3. Duplicate pending request for same name from another IP is rejected (409)
    const dupNameResp = await handleRequest(
      new Request("https://andromeda-cloud.test/v1/requests/code", {
        method: "POST",
        headers: { "Content-Type": "application/json", "CF-Connecting-IP": "198.51.100.20" },
        body: JSON.stringify({ name: "marc tremblay", requestType: "new" }),
      }),
      env
    );
    expect(dupNameResp.status).toBe(409);

    // 4. Admin sees pending request in overview and approves it -> user + 1-time code appear in Managed Accounts!
    const overviewBefore = await req(env, "GET", "/v1/admin/overview", undefined, adminToken);
    expect(overviewBefore.json.pendingRequests).toHaveLength(1);
    expect(overviewBefore.json.pendingRequests[0].requesterName).toBe("Marc Tremblay");

    const approved = await req(env, "POST", `/v1/admin/requests/${requestId}/approve`, {}, adminToken);
    expect(approved.status).toBe(200);
    expect(approved.json.code).toMatch(/^ANDR-[0-9A-Z]{4}-[0-9A-Z]{4}$/);
    expect(approved.json.user.username).toBe("Marc Tremblay");

    const overviewAfter = await req(env, "GET", "/v1/admin/overview", undefined, adminToken);
    expect(overviewAfter.json.pendingRequests).toHaveLength(0);
    expect(overviewAfter.json.users.some((u: any) => u.username === "Marc Tremblay" && u.activeCode === approved.json.code)).toBe(true);

    // 5. Marc redeems the approved code successfully
    const redeem = await req(env, "POST", "/v1/auth/redeem", { code: approved.json.code });
    expect(redeem.status).toBe(200);
    expect(redeem.json.user.username).toBe("Marc Tremblay");
  });

  it("produces RFC 8292 VAPID JWT & RFC 8291 aes128gcm payloads that decrypt cleanly and serves Admin PWA", async () => {
    // 1. Verify VAPID ES256 signature mathematically
    const vapid = await generateVapidKeys();
    const headerStr = await buildVapidAuthHeader(
      "https://web.push.apple.com/QBSomeEndpointToken",
      "mailto:admin@andromeda-cinema.workers.dev",
      vapid.jwk
    );
    expect(headerStr).toMatch(/^vapid t=[^,]+, k=[^,]+$/);
    const match = headerStr.match(/^vapid t=([^,]+), k=(.+)$/)!;
    const [jwtH, jwtP, jwtS] = match[1].split(".");
    const payloadObj = JSON.parse(new TextDecoder().decode(base64UrlToBytes(jwtP)));
    expect(payloadObj.aud).toBe("https://web.push.apple.com");
    expect(payloadObj.sub).toBe("mailto:admin@andromeda-cinema.workers.dev");

    const verifyKey = await crypto.subtle.importKey(
      "raw",
      base64UrlToBytes(match[2]) as unknown as BufferSource,
      { name: "ECDSA", namedCurve: "P-256" },
      false,
      ["verify"]
    );
    const validSig = await crypto.subtle.verify(
      { name: "ECDSA", hash: "SHA-256" },
      verifyKey,
      base64UrlToBytes(jwtS) as unknown as BufferSource,
      new TextEncoder().encode(`${jwtH}.${jwtP}`)
    );
    expect(validSig).toBe(true);

    // 2. Simulate iPhone/Chrome browser decrypting RFC 8291 aes128gcm push body!
    const uaPair = (await crypto.subtle.generateKey(
      { name: "ECDH", namedCurve: "P-256" },
      true,
      ["deriveBits"]
    )) as CryptoKeyPair;
    const uaPubRaw = new Uint8Array(await crypto.subtle.exportKey("raw", uaPair.publicKey));
    const authSecret = new Uint8Array(16);
    crypto.getRandomValues(authSecret);

    const originalJson = JSON.stringify({
      title: "Andromeda Code Request: Élodie",
      body: "Élodie (New Viewer) requested an access code.",
      url: "https://andromeda-cloud.test/admin/review/abc123",
    });

    const encrypted = await encryptWebPushPayload(
      originalJson,
      bytesToBase64Url(uaPubRaw),
      bytesToBase64Url(authSecret)
    );

    // Parse RFC 8188 header: salt(16) || rs(4) || idlen(1) || asPub(65) || ciphertext
    const salt = encrypted.slice(0, 16);
    const rs = new DataView(encrypted.buffer, encrypted.byteOffset).getUint32(16, false);
    const idLen = encrypted[20];
    expect(rs).toBe(4096);
    expect(idLen).toBe(65);
    const asPubRaw = encrypted.slice(21, 86);
    const ciphertext = encrypted.slice(86);

    const asPubKey = await crypto.subtle.importKey(
      "raw",
      asPubRaw as unknown as BufferSource,
      { name: "ECDH", namedCurve: "P-256" },
      false,
      []
    );
    const sharedSecret = new Uint8Array(
      await crypto.subtle.deriveBits({ name: "ECDH", public: asPubKey }, uaPair.privateKey, 256)
    );
    async function hmac(keyB: Uint8Array, dataB: Uint8Array): Promise<Uint8Array> {
      const k = await crypto.subtle.importKey("raw", keyB as unknown as BufferSource, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
      return new Uint8Array(await crypto.subtle.sign("HMAC", k, dataB as unknown as BufferSource));
    }
    const te = new TextEncoder();
    const prkKey = await hmac(authSecret, sharedSecret);
    const keyInfo = new Uint8Array([...te.encode("WebPush: info\0"), ...uaPubRaw, ...asPubRaw, 0x01]);
    const ikm = await hmac(prkKey, keyInfo);
    const prk = await hmac(salt, ikm);
    const cek = (await hmac(prk, new Uint8Array([...te.encode("Content-Encoding: aes128gcm\0"), 0x01]))).slice(0, 16);
    const nonce = (await hmac(prk, new Uint8Array([...te.encode("Content-Encoding: nonce\0"), 0x01]))).slice(0, 12);

    const decKey = await crypto.subtle.importKey("raw", cek as unknown as BufferSource, { name: "AES-GCM", length: 128 }, false, ["decrypt"]);
    const decryptedPadded = new Uint8Array(
      await crypto.subtle.decrypt({ name: "AES-GCM", iv: nonce as unknown as BufferSource }, decKey, ciphertext as unknown as BufferSource)
    );
    // Strip trailing 0x02 final-record delimiter
    expect(decryptedPadded[decryptedPadded.length - 1]).toBe(0x02);
    const decryptedText = new TextDecoder().decode(decryptedPadded.slice(0, -1));
    expect(decryptedText).toBe(originalJson);

    // 3. Verify PWA assets & Admin subscribe/overview/unsubscribe endpoints
    const env = makeEnv();
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass" });
    const adminToken = login.json.adminToken as string;

    const pwaResp = await handleRequest(new Request("https://andromeda-cloud.test/admin/phone"), env);
    expect(pwaResp.status).toBe(200);
    expect(await pwaResp.text()).toContain("Add to Home Screen");

    const swResp = await handleRequest(new Request("https://andromeda-cloud.test/admin/sw.js"), env);
    expect(swResp.status).toBe(200);
    expect(swResp.headers.get("Service-Worker-Allowed")).toBe("/admin/");

    const iconResp = await handleRequest(new Request("https://andromeda-cloud.test/admin/icon-192.png"), env);
    expect(iconResp.status).toBe(200);
    expect(iconResp.headers.get("Content-Type")).toBe("image/png");

    const pushCfg = await req(env, "GET", "/v1/admin/push/config", undefined, adminToken);
    expect(pushCfg.status).toBe(200);
    expect(pushCfg.json.vapidPublicKey.length).toBeGreaterThan(80);

    const subRes = await req(
      env,
      "POST",
      "/v1/admin/push/subscribe",
      {
        endpoint: "https://web.push.apple.com/QBSomeTestDevice",
        p256dh: bytesToBase64Url(uaPubRaw),
        auth: bytesToBase64Url(authSecret),
        deviceLabel: "iPhone",
      },
      adminToken
    );
    expect(subRes.status).toBe(200);
    expect(subRes.json.notifications.enabled).toBe(true);
    expect(subRes.json.notifications.channel).toBe("webpush");
    expect(subRes.json.notifications.subscribedCount).toBe(1);
    expect(subRes.json.notifications.deviceLabels).toEqual(["iPhone"]);
  });

  it("enforces stream proxy HMAC tokens, SSRF/allowlist guards, HLS rewriting, stream routing mode & IMDb batch ratings", async () => {
    const env = makeEnv();
    const secret = env.VAULT_ENCRYPTION_KEY;

    // 1. SSRF & allowlist validation
    expect(isSsrfSafeHttpUrl("http://127.0.0.1:8080/video.mp4").ok).toBe(false);
    expect(isSsrfSafeHttpUrl("http://192.168.0.50/secret").ok).toBe(false);
    expect(isSsrfSafeHttpUrl("http://169.254.169.254/latest/meta-data").ok).toBe(false);
    expect(isSsrfSafeHttpUrl("https://cdn.torbox.app/file.mkv").ok).toBe(true);
    expect(isAllowedTorBoxHost("store-01.torbox.app")).toBe(true);
    expect(isAllowedTorBoxHost("nexus.erth.tb-cdn.earth")).toBe(true);
    expect(isAllowedTorBoxHost("tb-cdn.earth.example.org")).toBe(false);
    expect(isAllowedTorBoxHost("fake-tb-cdn.earth")).toBe(false);
    expect(isAllowedTorBoxHost("evil-open-proxy.example")).toBe(false);
    expect(normalizeStremioManifestUrl("stremio://sports.example.com/addon")).toBe(
      "https://sports.example.com/addon/manifest.json"
    );

    // 2. HMAC stream token signing & tamper rejection
    const tok = await signStreamToken(
      {
        u: "https://cdn.torbox.app/media/movie.mkv",
        h: { Referer: "https://sports.example.com", "X-Forwarded-For": "1.2.3.4" },
        k: "torbox",
      },
      secret
    );
    const verified = await verifyStreamToken(tok, secret);
    expect(verified).not.toBeNull();
    expect(verified!.u).toBe("https://cdn.torbox.app/media/movie.mkv");
    expect(verified!.h?.Referer).toBe("https://sports.example.com");
    expect(verified!.h?.["X-Forwarded-For"]).toBeUndefined();
    expect(await verifyStreamToken(`${tok}tampered`, secret)).toBeNull();

    // 3. HLS .m3u8 playlist rewriting preserves proxy routing for segments & keys
    const sampleM3u8 = [
      "#EXTM3U",
      "#EXT-X-VERSION:3",
      '#EXT-X-KEY:METHOD=AES-128,URI="keys/stream.key"',
      "#EXTINF:6.0,",
      "seg_001.ts",
      "#EXTINF:6.0,",
      "https://edge.live.example/hls/seg_002.ts",
    ].join("\n");
    const rewritten = await rewriteHlsPlaylist(
      sampleM3u8,
      "https://edge.live.example/hls/master.m3u8",
      "https://andromeda-cloud.test",
      { Referer: "https://sports.example.com" },
      "sports",
      secret
    );
    expect(rewritten).toContain('URI="https://andromeda-cloud.test/v1/stream/proxy?token=');
    const rewrittenLines = rewritten.split("\n");
    expect(rewrittenLines[4]).toMatch(/^https:\/\/andromeda-cloud\.test\/v1\/stream\/proxy\?token=/);
    expect(rewrittenLines[6]).toMatch(/^https:\/\/andromeda-cloud\.test\/v1\/stream\/proxy\?token=/);

    // 4. Stream routing mode toggle, /v1/stream/sign auth + allowlist, and /v1/ratings/imdb
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass" });
    const adminToken = login.json.adminToken as string;

    const modeRes = await req(env, "PUT", "/v1/admin/stream-routing", { mode: "proxied" }, adminToken);
    expect(modeRes.status).toBe(200);
    expect(modeRes.json.streamRoutingMode).toBe("proxied");

    const runtimeCfg = await req(env, "GET", "/v1/config/runtime", undefined, adminToken);
    expect(runtimeCfg.status).toBe(200);
    expect(runtimeCfg.json.streamRoutingMode).toBe("proxied");

    // Unauthenticated sign blocked
    const unauthSign = await req(env, "POST", "/v1/stream/sign", {
      url: "https://cdn.torbox.app/movie.mp4",
      kind: "torbox",
    });
    expect(unauthSign.status).toBe(401);

    // Arbitrary host blocked for torbox kind
    const badHostSign = await req(
      env,
      "POST",
      "/v1/stream/sign",
      { url: "https://random-site.example/file.mp4", kind: "torbox" },
      adminToken
    );
    expect(badHostSign.status).toBe(403);

    // Valid TorBox URL signed cleanly
    const okSign = await req(
      env,
      "POST",
      "/v1/stream/sign",
      { url: "https://store-04.torbox.app/dl/abc.mkv", kind: "torbox" },
      adminToken
    );
    expect(okSign.status).toBe(200);
    expect(okSign.json.proxiedUrl).toContain("/proxy/torbox/stream?url=");

    // Unsigned proxy request rejected
    const badProxy = await handleRequest(
      new Request("https://andromeda-cloud.test/v1/stream/proxy?token=invalid"),
      env
    );
    expect(badProxy.status).toBe(403);

    // IMDb ratings batch lookup
    const db = env.DB as unknown as MockD1Database;
    db.imdbRatings.set("tt0111161", { tconst: "tt0111161", rating: 9.3, votes: 2900000, updated_at: Date.now() });
    db.imdbRatings.set("tt0903747", { tconst: "tt0903747", rating: 9.5, votes: 2200000, updated_at: Date.now() });
    const ratingsRes = await req(env, "POST", "/v1/ratings/imdb", { ids: ["tt0111161", "tt0903747", "tt9999999"] });
    expect(ratingsRes.status).toBe(200);
    expect(ratingsRes.json.ratings.tt0111161.rating).toBe(9.3);
    expect(ratingsRes.json.ratings.tt0903747.rating).toBe(9.5);
    expect(ratingsRes.json.ratings.tt9999999).toBeUndefined();
  });

  it("protects LIVE on legacy and stale backups but accepts a newer empty library", async () => {
    const env = makeEnv();
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass", deviceName: "Mac" });
    const token = String(login.json.adminToken);
    const save = async (preferences: Record<string, unknown>) => {
      const res = await req(env, "PUT", "/v1/me/state", { profileState: { preferences } }, token);
      expect(res.status).toBe(200);
    };
    const read = async () => (await req(env, "GET", "/v1/me/state", undefined, token)).json.profileState.preferences;
    const liveLibrary = { updatedAtMs: 20, creators: [{ name: "Example" }], sidebarVisible: true };
    await save({ liveLibrary });
    await save({ uiLanguage: "fr" });
    expect(await read()).toEqual({ uiLanguage: "fr", liveLibrary });
    await save({ liveLibrary: { updatedAtMs: 10, creators: [] } });
    expect((await read()).liveLibrary).toEqual(liveLibrary);
    await save({ liveLibrary: { updatedAtMs: 30, creators: [] } });
    expect((await read()).liveLibrary.creators).toEqual([]);
  });

  it("allows authenticated GET /v1/me/state reads even when D1 session touch writes fail (code 7500)", async () => {
    const env = makeEnv();
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass", deviceName: "TV" });
    expect(login.status).toBe(200);
    const adminToken = String(login.json.adminToken);

    const save = await req(
      env,
      "PUT",
      "/v1/me/state",
      {
        username: "Didier",
        profileState: { preferences: { uiLanguage: "en" } },
      },
      adminToken
    );
    expect(save.status).toBe(200);

    // Simulate stale last_seen_at (>1h old) + D1 write limit exceeded (code 7500)
    const db = env.DB as unknown as MockD1Database;
    for (const s of db.sessions.values()) {
      s.last_seen_at = 0;
    }
    const origPrepare = db.prepare.bind(db);
    db.prepare = ((sql: string) => {
      if (sql.startsWith("UPDATE sessions SET last_seen_at")) {
        return {
          bind() {
            return this;
          },
          async run() {
            throw new Error("D1_ERROR: exceeded D1's free tier daily row write limit [code: 7500]");
          },
        };
      }
      return origPrepare(sql);
    }) as typeof db.prepare;

    const pull = await req(env, "GET", "/v1/me/state", undefined, adminToken);
    expect(pull.status).toBe(200);
    expect(pull.json.ok).toBe(true);
    expect(pull.json.user.username).toBe("Didier");
  });

  it("serves & updates cloud latest.json release manifest with categorized changes and validates SHA-256/HTTPS", async () => {
    const env = makeEnv();

    // 1. Public default manifest works out of the box
    const defResp = await handleRequest(new Request("https://andromeda-cloud.test/releases/latest.json"), env);
    expect(defResp.status).toBe(200);
    const defJson = (await defResp.json()) as Record<string, any>;
    expect(defJson.version).toBe(DEFAULT_RELEASE_MANIFEST.version);
    expect(defJson.versionCode).toBe(DEFAULT_RELEASE_MANIFEST.versionCode);
    expect(typeof defJson.notes).toBe("string");
    expect(Array.isArray(defJson.changes)).toBe(true);
    expect(defJson.changes.length).toBeGreaterThanOrEqual(1);

    // 2. Admin publishes v1.2.0 with categorized changes + SHA-256 + Ed25519 signature
    const login = await req(env, "POST", "/v1/admin/login", { passcode: "super-secret-admin-pass" });
    const adminToken = String(login.json.adminToken);

    const badPublish = await req(
      env,
      "PUT",
      "/v1/admin/releases/latest",
      {
        version: "1.2.0",
        versionCode: 4,
        platforms: {
          mac: { downloadUrl: "http://insecure.example.com/mac.zip", sha256: "abc" },
        },
      },
      adminToken
    );
    expect(badPublish.status).toBe(400);

    const goodPublish = await req(
      env,
      "PUT",
      "/v1/admin/releases/latest",
      {
        version: "1.2.0",
        versionCode: 4,
        pub_date: "2026-12-07T12:00:00Z",
        changes: [
          { category: "feature", en: "Native Windows desktop app", fr: "Application native Windows" },
          { category: "performance", en: "Faster Chromecast scrolling", fr: "Défilement Chromecast plus rapide" },
        ],
        platforms: {
          mac: {
            url: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-macOS.zip",
            downloadUrl: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-macOS.zip",
            dmgUrl: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-macOS.dmg",
            sha256: "a".repeat(64),
            signature: "dGVzdC1zaWc=",
            sizeBytes: 52000000,
          },
          "darwin-aarch64": {
            url: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-macOS.zip",
            signature: "dGVzdC1zaWc=",
          },
          windows: {
            url: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-Windows-Setup.exe",
            downloadUrl: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-Windows-Setup.exe",
            installerUrl: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-Windows-Setup.exe",
            sha256: "c".repeat(64),
            signature: "d2luLXNpZw==",
            sizeBytes: 64000000,
          },
          "windows-x86_64": {
            url: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-Windows-Setup.exe",
            signature: "d2luLXNpZw==",
          },
          androidTv: {
            version: "1.2.0",
            versionCode: 4,
            url: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-TV.apk",
            downloadUrl: "https://github.com/Frvnch/andromeda/releases/download/v1.2.0/Andromeda-TV.apk",
            latestUrl: "https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk",
            sha256: "b".repeat(64),
            sizeBytes: 5100000,
          },
        },
      },
      adminToken
    );
    expect(goodPublish.status).toBe(200);
    expect(goodPublish.json.manifest.notes).toContain("[feature] Native Windows desktop app");

    const latestResp = await handleRequest(new Request("https://andromeda-cloud.test/releases/latest.json"), env);
    expect(latestResp.status).toBe(200);
    expect(latestResp.headers.get("Cache-Control")).toContain("no-store");
    const latestJson = (await latestResp.json()) as Record<string, any>;
    expect(latestJson.version).toBe("1.2.0");
    expect(latestJson.versionCode).toBe(4);
    expect(latestJson.platforms.mac.sha256).toBe("a".repeat(64));
    expect(latestJson.platforms["darwin-aarch64"].url).toContain("Andromeda-macOS.zip");
    expect(latestJson.platforms.windows.sha256).toBe("c".repeat(64));
    expect(latestJson.platforms["windows-x86_64"].signature).toBe("d2luLXNpZw==");
    expect(latestJson.platforms.androidTv.sha256).toBe("b".repeat(64));
    expect(latestJson.platforms.androidTv.downloadUrl).toContain("Andromeda-TV.apk");
  });

  it("removes the public Web App / PWA, redirects visitors to the Download Website, and keeps catalog API auth intact", async () => {
    const env = makeEnv();

    // 1. Root & /download redirect straight to the 3-card native Download Website
    for (const p of ["/", "/index.html", "/download"]) {
      const resp = await handleRequest(new Request(`https://andromeda-cloud.test${p}`), env);
      expect(resp.status).toBe(302);
      expect(resp.headers.get("Location")).toBe("https://frvnch.github.io/andromeda/");
    }

    // 2. Public Web App PWA manifests return 404
    for (const p of ["/manifest.webmanifest", "/manifest.json"]) {
      const resp = await handleRequest(new Request(`https://andromeda-cloud.test${p}`), env);
      expect(resp.status).toBe(404);
    }

    // 3. /sw.js serves a self-unregistering cleanup worker with no-store cache control
    const swResp = await handleRequest(new Request("https://andromeda-cloud.test/sw.js"), env);
    expect(swResp.status).toBe(200);
    expect(swResp.headers.get("Cache-Control")).toContain("no-store");
    const swCode = await swResp.text();
    expect(swCode).toContain("self.registration.unregister()");

    // 4. Unauthenticated catalog routes remain blocked (401)
    for (const p of [
      "/v1/catalog/home",
      "/v1/catalog/category?category=movies",
      "/v1/catalog/discover?filter=brands",
      "/v1/catalog/sports",
      "/v1/catalog/browse",
      "/v1/catalog/streams?imdbId=tt0111161",
    ]) {
      const r = await handleRequest(new Request(`https://andromeda-cloud.test${p}`), env);
      expect(r.status).toBe(401);
    }

    // 5. Authenticated Discover Brands Hub still returns all 11 Streaming Networks & 10 Film Studios
    const adminLogin = await req(env, "POST", "/v1/admin/login", { passcode: env.ADMIN_PASSWORD });
    expect(adminLogin.status).toBe(200);
    const brandsRes = await req(env, "GET", "/v1/catalog/discover?filter=brands", undefined, String(adminLogin.json.adminToken));
    expect(brandsRes.status).toBe(200);
    expect(brandsRes.json.networks.length).toBe(11);
    expect(brandsRes.json.studios.length).toBe(10);
    expect(brandsRes.json.genres.length).toBe(24);
  });

  it("hydrates live Simkl library for Admin account on Web and handles token refresh", async () => {
    const env = makeEnv();

    // Unauthenticated call must be rejected
    const unauth = await req(env, "GET", "/v1/me/simkl/library");
    expect(unauth.status).toBe(401);

    // Admin logs in and stores profile + encrypted Simkl OAuth tokens (matching Mac/Chromecast backup)
    const login = await req(env, "POST", "/v1/admin/login", { passcode: env.ADMIN_PASSWORD });
    expect(login.status).toBe(200);
    const adminToken = String(login.json.adminToken);

    const push = await req(
      env,
      "PUT",
      "/v1/me/state",
      {
        username: "Didier",
        avatarColorHex: "#8AB4F8",
        profileState: {
          simkl: { connected: true, enabled: true, username: "Didier Corminboeuf" },
          progress: [
            { canonicalId: "tt_odyssey", mediaType: "MOVIE", title: "The Odyssey", positionMs: 12000, durationMs: 7200000 },
            { canonicalId: "tt_the100", mediaType: "SERIES", title: "The 100", positionMs: 50000, durationMs: 2700000 },
          ],
        },
        simklSecrets: {
          clientId: "simkl_client_123",
          accessToken: "simkl_access_abc",
          refreshToken: "simkl_refresh_xyz",
          expiresAt: String(Date.now() + 3600_000),
        },
      },
      adminToken
    );
    expect(push.status).toBe(200);

    // GET /v1/me/state reports hasSimklCredentials: true for Admin
    const stateRes = await req(env, "GET", "/v1/me/state", undefined, adminToken);
    expect(stateRes.status).toBe(200);
    expect(stateRes.json.hasSimklCredentials).toBe(true);

    // Mock upstream Simkl API calls for /v1/me/simkl/library
    const mockFetch = vi.fn(async (input: RequestInfo | URL) => {
      const u = String(input);
      if (u.includes("/sync/all-items/")) {
        return new Response(
          JSON.stringify({
            movies: [
              {
                status: "completed",
                last_watched_at: "2026-12-01T12:00:00Z",
                movie: {
                  title: "Interstellar",
                  year: 2014,
                  poster: "10/10001",
                  ids: { simkl: 551, imdb: "tt0816692", tmdb: 157336 },
                  ratings: { imdb: { rating: 8.7 } },
                },
              },
              {
                status: "plantowatch",
                added_to_watchlist_at: "2026-12-02T10:00:00Z",
                movie: {
                  title: "Dune: Part Three",
                  year: 2026,
                  poster: "10/10002",
                  ids: { simkl: 552, imdb: "tt9990001", tmdb: 999001 },
                },
              },
            ],
            shows: [
              {
                status: "watching",
                watched_episodes_count: 5,
                total_episodes_count: 10,
                next_to_watch: "S01E06",
                last_watched_at: "2026-12-05T20:00:00Z",
                show: {
                  title: "Severance",
                  year: 2022,
                  poster: "20/20001",
                  ids: { simkl: 661, imdb: "tt11280740", tmdb: 95396 },
                },
              },
            ],
            anime: [
              {
                status: "completed",
                watched_episodes_count: 28,
                total_episodes_count: 28,
                show: {
                  title: "Frieren",
                  year: 2023,
                  ids: { simkl: 771, imdb: "tt22248376" },
                },
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (u.includes("/users/settings")) {
        return new Response(
          JSON.stringify({ user: { name: "Didier Corminboeuf" }, account: { id: 4242 } }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (u.includes("/users/4242/stats")) {
        return new Response(
          JSON.stringify({
            total_mins: 7200,
            movies: { completed: { count: 48 } },
            tv: { watched_episodes_count: 320 },
            anime: { watched_episodes_count: 40 },
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (u.includes("/lists/user/4242")) {
        return new Response(
          JSON.stringify({ lists: [{ id: 901, type: "favorite", name: "Favorite Movies", media_type: "movie" }] }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (u.includes("/lists/901")) {
        return new Response(
          JSON.stringify({
            items: [
              {
                user_position: 1,
                movie: { title: "Arrival", year: 2016, ids: { simkl: 881, imdb: "tt2543164" } },
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      return new Response("Not Found", { status: 404 });
    });

    const origFetch = globalThis.fetch;
    globalThis.fetch = mockFetch as unknown as typeof fetch;
    try {
      const libRes = await req(env, "GET", "/v1/me/simkl/library?refresh=1", undefined, adminToken);
      expect(libRes.status).toBe(200);
      expect(libRes.json.ok).toBe(true);
      expect(libRes.json.connected).toBe(true);
      expect(libRes.json.username).toBe("Didier Corminboeuf");
      expect(libRes.json.stats).toEqual({
        moviesWatched: 48,
        episodesWatched: 360,
        totalHoursWatched: 120,
      });
      expect(libRes.json.watching).toHaveLength(1);
      expect(libRes.json.watching[0].title).toBe("Severance");
      expect(libRes.json.watching[0].nextToWatch).toBe("S01E06");
      expect(libRes.json.watchlist).toHaveLength(1);
      expect(libRes.json.watchlist[0].title).toBe("Dune: Part Three");
      expect(libRes.json.watched).toHaveLength(2);
      expect(libRes.json.favorites).toHaveLength(1);
      expect(libRes.json.favorites[0].title).toBe("Arrival");
      expect(libRes.json.watchedKeys).toContain("tt0816692");
      expect(libRes.json.watchedKeys).toContain("tt22248376");
      expect(libRes.json.refreshedSecrets).toBeUndefined();
    } finally {
      globalThis.fetch = origFetch;
    }

    // Also verify helper parsers directly
    const parsedStats = parseSimklUserStats({ total_mins: 180, movies: { completed: { count: 2 } }, tv: { completed: { watched_episodes_count: 10 } } });
    expect(parsedStats).toEqual({ moviesWatched: 2, episodesWatched: 10, totalHoursWatched: 3 });

    const parsedEmpty = parseSimklAllItemsPayload({});
    expect(parsedEmpty.watched).toHaveLength(0);

    // Missing credentials cleanly report connected: false without throwing
    const disconnected = await fetchUserSimklLibrary({}, "Didier");
    expect(disconnected.ok).toBe(true);
    expect(disconnected.connected).toBe(false);
  });

  it("handles /search/ai with Gemini 3.5 Flash-Lite, x-goog-api-key header, parallel TMDB resolution, and graceful fallback", async () => {
    const env = makeEnv();

    // 1. Rejects empty and >160-character queries with 400
    const emptyRes = await req(env, "GET", "/search/ai?q=%20%20&lang=en");
    expect(emptyRes.status).toBe(400);
    expect(emptyRes.json.ok).toBe(false);

    const tooLong = "a".repeat(161);
    const longRes = await req(env, "GET", `/search/ai?q=${tooLong}&lang=en`);
    expect(longRes.status).toBe(400);
    expect(longRes.json.ok).toBe(false);

    // 2. Missing GEMINI_API_KEY gracefully degrades with HTTP 200 + fallback: true
    const missingKeyRes = await req(env, "GET", "/search/ai?q=Intrestelar&lang=en");
    expect(missingKeyRes.status).toBe(200);
    expect(missingKeyRes.json.results).toEqual([]);
    expect(missingKeyRes.json.fallback).toBe(true);

    // 3. Configured opaque AQ. key calls native Gemini endpoint with x-goog-api-key ONLY (never Authorization: Bearer)
    const envWithKeys = {
      ...env,
      GEMINI_API_KEY: "AQ.fake_test_opaque_key_123",
      TMDB_API_KEY: "tmdb_test_v3_key",
    };

    const calls: Array<{ url: string; headers: Record<string, string> }> = [];
    const mockFetch = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const u = String(input);
      const rawHeaders = (init?.headers ?? {}) as Record<string, string>;
      calls.push({ url: u, headers: rawHeaders });

      if (u.includes("generativelanguage.googleapis.com")) {
        return new Response(
          JSON.stringify({
            candidates: [
              {
                content: {
                  parts: [
                    {
                      text: JSON.stringify({
                        mode: "typo_fix",
                        correctedQuery: "Interstellar",
                        candidates: [
                          { title: "Interstellar", year: 2014, mediaType: "movie" },
                          { title: "Interstellar", year: 2014, mediaType: "movie" },
                          { title: "The Martian", year: 2015, mediaType: "movie" },
                        ],
                      }),
                    },
                  ],
                },
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }

      if (u.includes("api.themoviedb.org/3/search/movie") && u.includes("Interstellar")) {
        return new Response(
          JSON.stringify({
            results: [
              {
                id: 157336,
                title: "Interstellar",
                overview: "A team of explorers travel through a wormhole in space.",
                release_date: "2014-11-05",
                vote_average: 8.44,
                vote_count: 35000,
                popularity: 180,
                poster_path: "/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
                backdrop_path: "/rAiYTfKGqDCRIIqo664sY9XZIvQ.jpg",
                genre_ids: [12, 18, 878],
                original_language: "en",
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }

      if (u.includes("api.themoviedb.org/3/search/movie") && u.includes("The+Martian")) {
        return new Response(
          JSON.stringify({
            results: [
              {
                id: 286217,
                title: "The Martian",
                overview: "An astronaut becomes stranded on Mars.",
                release_date: "2015-09-30",
                vote_average: 7.7,
                vote_count: 19000,
                popularity: 110,
                poster_path: "/5BHuvQ6p9kfc091Z8RiFNhCwL4b.jpg",
                backdrop_path: "/sy3e2e4JwdAtd2oZGA2uUilZe8j.jpg",
                genre_ids: [18, 12, 878],
                original_language: "en",
              },
            ],
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }

      return new Response("Not Found", { status: 404 });
    });

    const origFetch = globalThis.fetch;
    globalThis.fetch = mockFetch as unknown as typeof fetch;
    try {
      const resp = await handleRequest(
        new Request("https://andromeda.test/search/ai?q=Intrestelar&lang=en", { method: "GET" }),
        envWithKeys
      );
      expect(resp.status).toBe(200);
      expect(resp.headers.get("Cache-Control")).toBe("public, max-age=86400");
      const json = (await resp.json()) as {
        ok: boolean;
        mode: string;
        correctedQuery: string | null;
        results: Array<{ id: string; tmdbId: number; title: string; type: string; genres: string[] }>;
        fallback: boolean;
      };
      expect(json.ok).toBe(true);
      expect(json.mode).toBe("typo_fix");
      expect(json.correctedQuery).toBe("Interstellar");
      expect(json.fallback).toBe(false);
      expect(json.results).toHaveLength(2);
      expect(json.results[0].id).toBe("tmdb:157336");
      expect(json.results[0].title).toBe("Interstellar");
      expect(json.results[0].type).toBe("movie");
      expect(json.results[0].genres).toContain("Science Fiction");
      expect(json.results[1].id).toBe("tmdb:286217");

      const geminiCall = calls.find((c) => c.url.includes("generativelanguage.googleapis.com"));
      expect(geminiCall).toBeDefined();
      expect(geminiCall!.url).toBe(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
      );
      expect(geminiCall!.headers["x-goog-api-key"]).toBe("AQ.fake_test_opaque_key_123");
      expect(geminiCall!.headers["Authorization"]).toBeUndefined();
    } finally {
      globalThis.fetch = origFetch;
    }

    // 4. Upstream 429/401 gracefully returns HTTP 200 + { results: [], fallback: true }
    globalThis.fetch = vi.fn(async () => new Response("Rate limited", { status: 429 })) as unknown as typeof fetch;
    try {
      const rateLimited = await req(envWithKeys, "GET", "/search/ai?q=movies+like+dune&lang=fr");
      expect(rateLimited.status).toBe(200);
      expect(rateLimited.json.results).toEqual([]);
      expect(rateLimited.json.fallback).toBe(true);
    } finally {
      globalThis.fetch = origFetch;
    }
  });

  it("enforces Feedback & Problem Report submission, anti-spam rate limiting, and strict Admin RBAC", async () => {
    const env = makeEnv();

    // 1. Admin login & create a standard viewer account + redeem viewer session
    const adminLogin = await req(env, "POST", "/v1/admin/login", {
      passcode: env.ADMIN_PASSWORD,
      deviceName: "Admin Mac",
    });
    expect(adminLogin.status).toBe(200);
    const adminToken = String(adminLogin.json.adminToken);

    const createUser = await req(
      env,
      "POST",
      "/v1/admin/users",
      { username: "Alex", avatarColorHex: "#8AB4F8" },
      adminToken
    );
    expect(createUser.status).toBe(201);
    const inviteCode = String(createUser.json.code);
    const createdUserId = String((createUser.json.user as Record<string, unknown>).id);

    const redeem = await req(env, "POST", "/v1/auth/redeem", {
      code: inviteCode,
      deviceName: "Andromeda Google TV",
    });
    expect(redeem.status).toBe(200);
    const viewerToken = String(redeem.json.sessionToken);

    // 2. Unauthenticated POST /feedback is rejected with 401
    const unauthSubmit = await req(env, "POST", "/feedback", {
      category: "bug",
      message: "Unauth test",
    });
    expect(unauthSubmit.status).toBe(401);

    // 3. Invalid category / empty message rejected with 400
    const badCat = await req(
      env,
      "POST",
      "/feedback",
      { category: "invalid_cat", message: "hello" },
      viewerToken
    );
    expect(badCat.status).toBe(400);

    const emptyMsg = await req(
      env,
      "POST",
      "/feedback",
      { category: "playback", message: "   " },
      viewerToken
    );
    expect(emptyMsg.status).toBe(400);

    // 4. Viewer submits report with spoofed user_id — server must bind verified session user_id
    const submit1 = await req(
      env,
      "POST",
      "/feedback",
      {
        user_id: "spoofed_admin_id",
        category: "playback",
        subject: "Stream stuck buffering",
        message: "1080p stream freezes after 30s on Chromecast.",
        profileName: "Alex Living Room",
        platform: "android-tv",
        appVersion: "1.2.2",
        appLanguage: "en",
      },
      viewerToken
    );
    expect(submit1.status).toBe(201);
    const report1 = submit1.json.report as Record<string, unknown>;
    expect(report1.userId).toBe(createdUserId);
    expect(report1.username).toBe("Alex");
    expect(report1.profileName).toBe("Alex Living Room");
    expect(report1.category).toBe("playback");
    expect(report1.platform).toBe("android-tv");
    expect(report1.status).toBe("open");
    expect(report1.isRead).toBe(false);
    const report1Id = String(report1.id);

    // 5. Strict Admin RBAC: viewer token MUST receive 403 Forbidden on every /admin/feedback endpoint
    expect((await req(env, "GET", "/admin/feedback", undefined, viewerToken)).status).toBe(403);
    expect((await req(env, "GET", "/admin/feedback/unread-count", undefined, viewerToken)).status).toBe(403);
    expect(
      (await req(env, "PATCH", `/admin/feedback/${report1Id}`, { isRead: true }, viewerToken)).status
    ).toBe(403);
    expect((await req(env, "DELETE", `/admin/feedback/${report1Id}`, undefined, viewerToken)).status).toBe(403);

    // 6. Rate limiting: 4 more reports succeed (total 5), 6th within 10 min returns 429
    for (let i = 2; i <= 5; i++) {
      const okRep = await req(
        env,
        "POST",
        "/feedback",
        {
          category: "live_sports",
          message: `Report #${i}`,
          platform: "macos",
          appVersion: "1.2.2",
          appLanguage: "fr",
        },
        viewerToken
      );
      expect(okRep.status).toBe(201);
    }
    const rateLimitedRep = await req(
      env,
      "POST",
      "/feedback",
      { category: "bug", message: "Report #6 should be blocked" },
      viewerToken
    );
    expect(rateLimitedRep.status).toBe(429);
    expect(rateLimitedRep.json.code).toBe("rate_limited");

    // 7. Admin unread-count & list endpoints work cleanly
    const unreadRes = await req(env, "GET", "/admin/feedback/unread-count", undefined, adminToken);
    expect(unreadRes.status).toBe(200);
    expect(unreadRes.json.unreadCount).toBe(5);
    expect(unreadRes.json.openCount).toBe(5);
    expect((unreadRes.json.latestReport as Record<string, unknown>).username).toBe("Alex");

    const listAll = await req(env, "GET", "/admin/feedback?unreadOnly=1", undefined, adminToken);
    expect(listAll.status).toBe(200);
    expect((listAll.json.reports as unknown[]).length).toBe(5);

    // 8. Admin PATCH updates read status, workflow status, and internal note
    const patchRes = await req(
      env,
      "PATCH",
      `/admin/feedback/${report1Id}`,
      { isRead: true, status: "in_progress", adminNote: "Checking TorBox CDN logs" },
      adminToken
    );
    expect(patchRes.status).toBe(200);
    const patched = patchRes.json.report as Record<string, unknown>;
    expect(patched.isRead).toBe(true);
    expect(patched.status).toBe("in_progress");
    expect(patched.adminNote).toBe("Checking TorBox CDN logs");
    expect(patchRes.json.unreadCount).toBe(4);
    expect(patchRes.json.openCount).toBe(4);

    // Filtered list by status=in_progress returns only the updated report
    const inProgList = await req(env, "GET", "/admin/feedback?status=in_progress", undefined, adminToken);
    expect(inProgList.status).toBe(200);
    expect((inProgList.json.reports as Array<Record<string, unknown>>).map((r) => r.id)).toEqual([report1Id]);

    // 9. Admin DELETE removes the report cleanly
    const delRes = await req(env, "DELETE", `/admin/feedback/${report1Id}`, undefined, adminToken);
    expect(delRes.status).toBe(200);
    expect(delRes.json.deletedId).toBe(report1Id);
    expect(delRes.json.unreadCount).toBe(4);
    expect((await req(env, "DELETE", `/admin/feedback/${report1Id}`, undefined, adminToken)).status).toBe(404);
  });

  it("relays TorBox API, TorBox streams, and Torrentio/Comet with zero IP headers & tracks daily usage", async () => {
    resetWorkerUsageStateForTests();
    const env = makeEnv();
    const db = env.DB as unknown as MockD1Database;
    const login = await req(env, "POST", "/v1/admin/login", { passcode: env.ADMIN_PASSWORD, deviceName: "Test" });
    expect(login.status).toBe(200);
    const adminToken = String(login.json.adminToken);

    const fetchMock = vi.spyOn(globalThis, "fetch").mockImplementation(async (input, init) => {
      const urlStr = typeof input === "string" ? input : input instanceof URL ? input.toString() : input.url;
      const headers = new Headers(init?.headers);

      if (urlStr.startsWith("https://api.torbox.app/")) {
        expect(headers.get("CF-Connecting-IP")).toBeNull();
        expect(headers.get("X-Forwarded-For")).toBeNull();
        expect(headers.get("True-Client-IP")).toBeNull();
        expect(headers.get("X-Real-IP")).toBeNull();
        expect(headers.get("X-Andromeda-Session")).toBeNull();
        expect(headers.get("Authorization")).toBe("Bearer tb_secret_123");
        return new Response(JSON.stringify({ success: true, data: { email: "test@torbox.app" } }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }

      if (urlStr.startsWith("https://tb-cdn.io/")) {
        expect(headers.get("CF-Connecting-IP")).toBeNull();
        expect(headers.get("X-Forwarded-For")).toBeNull();
        expect(headers.get("Range")).toBe("bytes=0-10");
        expect(headers.get("If-Range")).toBe('"etag-1"');
        return new Response("01234567890", {
          status: 206,
          headers: {
            "Content-Type": "video/mp4",
            "Content-Range": "bytes 0-10/100000000",
            "Content-Length": "11",
            "Accept-Ranges": "bytes",
          },
        });
      }

      if (urlStr.startsWith("https://torrentio.strem.fun/")) {
        expect(headers.get("CF-Connecting-IP")).toBeNull();
        expect(headers.get("X-Forwarded-For")).toBeNull();
        if (urlStr.includes("ratebanner")) {
          return Response.json({ streams: [{ title: "Rate limited", url: "https://example.org/error.mp4" }] });
        }
        if (urlStr.includes("ratelimited")) {
          return new Response("Too Many Requests", {
            status: 429,
            headers: { "Retry-After": "30" },
          });
        }
        if (urlStr.includes("blocked")) {
          return new Response("<!DOCTYPE html><html><title>Just a moment...</title></html>", {
            status: 403,
            headers: { "Content-Type": "text/html" },
          });
        }
        return new Response(JSON.stringify({ streams: [{ name: "TB+ 1080p", url: "https://tb-cdn.io/video.mp4" }] }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }

      if (urlStr.startsWith("https://comet.elfhosted.com/")) {
        expect(headers.get("CF-Connecting-IP")).toBeNull();
        if (urlStr.includes("challenge")) {
          return new Response("<!doctype html><html><body>Attention Required</body></html>", {
            status: 200,
            headers: { "Content-Type": "text/html" },
          });
        }
        return new Response(JSON.stringify({ streams: [] }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }

      return new Response("Unexpected upstream URL: " + urlStr, { status: 500 });
    });

    try {
      // 1. TorBox API relay requires auth, rejects traversal, strips IP headers, forwards upstream auth
      const unauthTb = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/torbox/api/v1/api/user/me"),
        env
      );
      expect(unauthTb.status).toBe(401);

      const travTb = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/torbox/api/%5csecret", {
          headers: { "X-Andromeda-Session": adminToken },
        }),
        env
      );
      expect(travTb.status).toBe(400);

      const okTb = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/torbox/api/v1/api/user/me?settings=false", {
          headers: {
            "X-Andromeda-Session": adminToken,
            "X-Upstream-Authorization": "Bearer tb_secret_123",
            "CF-Connecting-IP": "1.2.3.4",
            "X-Forwarded-For": "1.2.3.4",
            "True-Client-IP": "1.2.3.4",
            "X-Real-IP": "1.2.3.4",
          },
        }),
        env
      );
      expect(okTb.status).toBe(200);
      expect((await okTb.json()) as Record<string, unknown>).toMatchObject({ success: true });

      // 2. Batch sign TorBox stream URLs (non-TorBox hosts return null)
      const batch = await req(
        env,
        "POST",
        "/v1/stream/sign-batch",
        { urls: [
          "https://tb-cdn.io/movie.mp4",
          "https://node.tb-cdn.invalid/movie.mp4",
          ...["cx", "pw", "sh", "st", "to", "earth"].map(tld => `https://node.tb-cdn.${tld}/movie.mp4`),
        ] },
        adminToken
      );
      expect(batch.status).toBe(200);
      const proxiedList = batch.json.proxiedUrls as Array<string | null>;
      expect(proxiedList[0]).toContain("/proxy/torbox/stream?url=");
      expect(proxiedList[1]).toBeNull();
      expect(proxiedList).toHaveLength(8);
      for (const url of proxiedList.slice(2)) expect(url).toContain("/proxy/torbox/stream?url=");

      // 3. TorBox stream relay enforces allowlist & preserves 206 Range + If-Range
      const evilStream = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/torbox/stream?url=" + encodeURIComponent("https://evil.example/x.mp4"), {
          headers: { Authorization: `Bearer ${adminToken}` },
        }),
        env
      );
      expect(evilStream.status).toBe(403);

      const signedStream = await handleRequest(
        new Request(String(proxiedList[0]), {
          headers: {
            Range: "bytes=0-10",
            "If-Range": '"etag-1"',
            "CF-Connecting-IP": "5.6.7.8",
            "X-Forwarded-For": "5.6.7.8",
          },
        }),
        env
      );
      expect(signedStream.status).toBe(206);
      expect(signedStream.headers.get("Content-Range")).toBe("bytes 0-10/100000000");
      expect(signedStream.headers.get("Accept-Ranges")).toBe("bytes");
      expect(signedStream.headers.get("Content-Type")).toBe("video/mp4");
      expect(await signedStream.text()).toBe("01234567890");

      // 4. Torrentio & Comet relay + caching + 429 cooldown + structured upstream_blocked detection
      const torrentioOk = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/addon/torrentio/stream/movie/tt1234567.json", {
          headers: { Authorization: `Bearer ${adminToken}`, "CF-Connecting-IP": "9.9.9.9" },
        }),
        env
      );
      expect(torrentioOk.status).toBe(200);
      expect(torrentioOk.headers.get("X-Andromeda-Relay-Cache")).toBe("MISS");
      expect(await torrentioOk.json()).toMatchObject({ streams: [{ name: "TB+ 1080p" }] });

      const callsBeforeCacheHit = fetchMock.mock.calls.length;
      const torrentioCached = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/addon/torrentio/stream/movie/tt1234567.json", {
          headers: { Authorization: `Bearer ${adminToken}` },
        }),
        env
      );
      expect(torrentioCached.status).toBe(200);
      expect(torrentioCached.headers.get("X-Andromeda-Relay-Cache")).toBe("HIT");
      expect(fetchMock.mock.calls.length).toBe(callsBeforeCacheHit);

      for (const suffix of ["?variant=2", "?ratebanner", "?ratebanner"]) {
        const response = await handleRequest(
          new Request("https://andromeda-cloud.test/proxy/addon/torrentio/stream/movie/tt1234567.json" + suffix, {
            headers: { Authorization: `Bearer ${adminToken}` },
          }), env
        );
        expect(response.status).toBe(200);
        expect(response.headers.get("X-Andromeda-Relay-Cache")).toBe("MISS");
      }

      const torrentioBlocked = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/addon/torrentio/blocked/stream/movie/tt1234567.json", {
          headers: { Authorization: `Bearer ${adminToken}` },
        }),
        env
      );
      expect(torrentioBlocked.status).toBe(502);
      expect(await torrentioBlocked.json()).toMatchObject({ error: "upstream_blocked", provider: "torrentio" });

      const torrentioRateLimited = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/addon/torrentio/ratelimited/stream/movie/tt1234567.json", {
          headers: { Authorization: `Bearer ${adminToken}` },
        }),
        env
      );
      expect(torrentioRateLimited.status).toBe(502);
      expect(await torrentioRateLimited.json()).toMatchObject({
        error: "upstream_blocked",
        provider: "torrentio",
        upstreamStatus: 429,
      });

      const callsBeforeCooldown = fetchMock.mock.calls.length;
      const torrentioCooldownHit = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/addon/torrentio/after429/stream/movie/tt9999999.json", {
          headers: { Authorization: `Bearer ${adminToken}` },
        }),
        env
      );
      expect(torrentioCooldownHit.status).toBe(502);
      expect(await torrentioCooldownHit.json()).toMatchObject({
        error: "upstream_blocked",
        provider: "torrentio",
        upstreamStatus: 429,
        cachedCooldown: true,
      });
      expect(fetchMock.mock.calls.length).toBe(callsBeforeCooldown);

      const cometChallenge = await handleRequest(
        new Request("https://andromeda-cloud.test/proxy/addon/comet/challenge/stream/movie/tt1234567.json", {
          headers: { Authorization: `Bearer ${adminToken}` },
        }),
        env
      );
      expect(cometChallenge.status).toBe(502);
      expect(await cometChallenge.json()).toMatchObject({ error: "upstream_blocked", provider: "comet" });

      // 5. Daily usage endpoint reports ok / warning_70 / critical_90 / limit_reached accurately
      const today = new Date().toISOString().slice(0, 10);
      const usageOk = await req(env, "GET", "/admin/worker-usage", undefined, adminToken);
      expect(usageOk.status).toBe(200);
      expect(usageOk.json.dailyLimit).toBe(100_000);
      expect(usageOk.json.status).toBe("ok");
      expect(Number(usageOk.json.requestsToday)).toBeGreaterThanOrEqual(8);

      db.workerDailyUsage.set(today, { day_utc: today, request_count: 72_000, updated_at: Date.now() });
      const usageWarn = await req(env, "GET", "/admin/worker-usage", undefined, adminToken);
      expect(usageWarn.json.status).toBe("warning_70");

      db.workerDailyUsage.set(today, { day_utc: today, request_count: 91_000, updated_at: Date.now() });
      const usageCrit = await req(env, "GET", "/admin/worker-usage", undefined, adminToken);
      expect(usageCrit.json.status).toBe("critical_90");

      db.workerDailyUsage.set(today, { day_utc: today, request_count: 100_000, updated_at: Date.now() });
      const usageLimit = await req(env, "GET", "/admin/worker-usage", undefined, adminToken);
      expect(usageLimit.json.status).toBe("limit_reached");

      // 6. Phone Admin PWA contains Worker Usage card and threshold monitor
      const phoneHtml = await handleRequest(new Request("https://andromeda-cloud.test/admin/phone"), env);
      expect(phoneHtml.status).toBe(200);
      const html = await phoneHtml.text();
      expect(html).toContain("Cloudflare Worker Usage");
      expect(html).toContain("/admin/worker-usage");
      expect(html).toContain("andromeda_usage_alert_");
    } finally {
      fetchMock.mockRestore();
    }
  });
});
