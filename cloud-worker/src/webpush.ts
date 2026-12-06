/**
 * Zero-dependency Web Push (RFC 8291 aes128gcm + RFC 8292 VAPID ES256) built purely on Web Crypto API.
 * Talks directly to Apple Push (web.push.apple.com) and Google FCM (fcm.googleapis.com)
 * with zero third-party relays and zero shared-IP rate-limit issues.
 */

export interface VapidJwk {
  kty: "EC";
  crv: "P-256";
  x: string;
  y: string;
  d: string;
}

export interface PushSubscriptionRecord {
  id: string;
  endpoint: string;
  p256dh: string;
  auth: string;
  device_label: string;
}

export interface WebPushSendResult {
  ok: boolean;
  status: number;
  gone: boolean;
  error?: string;
}

const TE = new TextEncoder();

export function bytesToBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

export function base64UrlToBytes(input: string): Uint8Array {
  const padded = input.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (input.length % 4)) % 4);
  const binary = atob(padded);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
  return out;
}

function concatBytes(...chunks: Uint8Array[]): Uint8Array {
  let total = 0;
  for (const c of chunks) total += c.length;
  const out = new Uint8Array(total);
  let offset = 0;
  for (const c of chunks) {
    out.set(c, offset);
    offset += c.length;
  }
  return out;
}

function pad32(bytes: Uint8Array): Uint8Array {
  if (bytes.length === 32) return bytes;
  if (bytes.length > 32) return bytes.slice(bytes.length - 32);
  const out = new Uint8Array(32);
  out.set(bytes, 32 - bytes.length);
  return out;
}

export function publicKeyB64UrlFromVapidJwk(jwk: VapidJwk): string {
  const x = pad32(base64UrlToBytes(jwk.x));
  const y = pad32(base64UrlToBytes(jwk.y));
  const uncompressed = new Uint8Array(65);
  uncompressed[0] = 0x04;
  uncompressed.set(x, 1);
  uncompressed.set(y, 33);
  return bytesToBase64Url(uncompressed);
}

export async function generateVapidKeys(): Promise<{ jwk: VapidJwk; publicKeyB64Url: string }> {
  const pair = (await crypto.subtle.generateKey(
    { name: "ECDSA", namedCurve: "P-256" },
    true,
    ["sign", "verify"]
  )) as CryptoKeyPair;

  const exported = (await crypto.subtle.exportKey("jwk", pair.privateKey)) as JsonWebKey;
  if (!exported.x || !exported.y || !exported.d) {
    throw new Error("Failed to export VAPID P-256 JWK");
  }
  const jwk: VapidJwk = {
    kty: "EC",
    crv: "P-256",
    x: exported.x,
    y: exported.y,
    d: exported.d,
  };
  return { jwk, publicKeyB64Url: publicKeyB64UrlFromVapidJwk(jwk) };
}

export async function buildVapidAuthHeader(
  endpoint: string,
  subject: string,
  vapidJwk: VapidJwk
): Promise<string> {
  const aud = new URL(endpoint).origin;
  const exp = Math.floor(Date.now() / 1000) + 12 * 3600; // 12h (Apple APNs requires <= 24h)
  const headerB64 = bytesToBase64Url(TE.encode(JSON.stringify({ typ: "JWT", alg: "ES256" })));
  const payloadB64 = bytesToBase64Url(TE.encode(JSON.stringify({ aud, exp, sub: subject })));
  const signingInput = `${headerB64}.${payloadB64}`;

  const privateKey = await crypto.subtle.importKey(
    "jwk",
    { ...vapidJwk, key_ops: ["sign"], ext: true },
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"]
  );

  // Web Crypto ECDSA returns IEEE P1363 raw 64-byte (r || s) format expected by ES256 JWS.
  const sigBuf = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    privateKey,
    TE.encode(signingInput)
  );
  const sigB64 = bytesToBase64Url(new Uint8Array(sigBuf));
  const jwt = `${signingInput}.${sigB64}`;
  const pubKey = publicKeyB64UrlFromVapidJwk(vapidJwk);
  return `vapid t=${jwt}, k=${pubKey}`;
}

async function hmacSha256(keyBytes: Uint8Array, data: Uint8Array): Promise<Uint8Array> {
  const key = await crypto.subtle.importKey(
    "raw",
    keyBytes as unknown as BufferSource,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = await crypto.subtle.sign("HMAC", key, data as unknown as BufferSource);
  return new Uint8Array(sig);
}

/**
 * Encrypts a Web Push payload strictly according to RFC 8291 / RFC 8188 (aes128gcm).
 */
export async function encryptWebPushPayload(
  plaintextUtf8: string,
  uaPublicB64Url: string,
  authSecretB64Url: string
): Promise<Uint8Array> {
  const uaPublicBytes = base64UrlToBytes(uaPublicB64Url);
  const authSecret = base64UrlToBytes(authSecretB64Url);
  if (uaPublicBytes.length !== 65 || uaPublicBytes[0] !== 0x04) {
    throw new Error("Invalid push subscription p256dh public key");
  }
  if (authSecret.length !== 16) {
    throw new Error("Invalid push subscription auth secret");
  }

  // Ephemeral application-server ECDH P-256 keypair
  const asPair = (await crypto.subtle.generateKey(
    { name: "ECDH", namedCurve: "P-256" },
    true,
    ["deriveBits"]
  )) as CryptoKeyPair;

  const asPublicRaw = new Uint8Array(await crypto.subtle.exportKey("raw", asPair.publicKey));
  const uaPublicKey = await crypto.subtle.importKey(
    "raw",
    uaPublicBytes as unknown as BufferSource,
    { name: "ECDH", namedCurve: "P-256" },
    false,
    []
  );

  const ecdhSecret = new Uint8Array(
    await crypto.subtle.deriveBits({ name: "ECDH", public: uaPublicKey }, asPair.privateKey, 256)
  );

  // RFC 8291 Section 3.3: IKM = HKDF(salt=auth_secret, ikm=ecdh_secret, info="WebPush: info\0" || ua_pub || as_pub, L=32)
  const prkKey = await hmacSha256(authSecret, ecdhSecret);
  const keyInfo = concatBytes(TE.encode("WebPush: info\0"), uaPublicBytes, asPublicRaw);
  const ikm = await hmacSha256(prkKey, concatBytes(keyInfo, new Uint8Array([0x01])));

  // RFC 8188 Section 2.2 / 2.3: derive CEK (16 bytes) and NONCE (12 bytes) using random 16-byte salt
  const salt = new Uint8Array(16);
  crypto.getRandomValues(salt);
  const prk = await hmacSha256(salt, ikm);
  const cekFull = await hmacSha256(prk, concatBytes(TE.encode("Content-Encoding: aes128gcm\0"), new Uint8Array([0x01])));
  const cek = cekFull.slice(0, 16);
  const nonceFull = await hmacSha256(prk, concatBytes(TE.encode("Content-Encoding: nonce\0"), new Uint8Array([0x01])));
  const nonce = nonceFull.slice(0, 12);

  // RFC 8188 final record delimiter 0x02 appended to plaintext
  const plaintextBytes = TE.encode(plaintextUtf8);
  const paddedRecord = concatBytes(plaintextBytes, new Uint8Array([0x02]));

  const aesKey = await crypto.subtle.importKey(
    "raw",
    cek as unknown as BufferSource,
    { name: "AES-GCM", length: 128 },
    false,
    ["encrypt"]
  );
  const ciphertext = new Uint8Array(
    await crypto.subtle.encrypt(
      { name: "AES-GCM", iv: nonce as unknown as BufferSource },
      aesKey,
      paddedRecord as unknown as BufferSource
    )
  );

  // RFC 8188 Header: salt (16) || rs=4096 (4 BE) || idlen=65 (1) || asPublicRaw (65)
  const header = new Uint8Array(16 + 4 + 1 + 65);
  header.set(salt, 0);
  new DataView(header.buffer).setUint32(16, 4096, false);
  header[20] = 65;
  header.set(asPublicRaw, 21);

  return concatBytes(header, ciphertext);
}

export async function sendWebPushNotification(
  sub: PushSubscriptionRecord,
  payload: { title: string; body: string; url: string; tag?: string },
  vapidJwk: VapidJwk,
  subject: string,
  timeoutMs = 5000
): Promise<WebPushSendResult> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(new Error(`Web Push timed out after ${timeoutMs}ms`)), timeoutMs);
  const startedAt = Date.now();
  try {
    const encryptedBody = await encryptWebPushPayload(JSON.stringify(payload), sub.p256dh, sub.auth);
    const authorization = await buildVapidAuthHeader(sub.endpoint, subject, vapidJwk);

    const resp = await fetch(sub.endpoint, {
      method: "POST",
      headers: {
        Authorization: authorization,
        TTL: "86400",
        Urgency: "high",
        "Content-Encoding": "aes128gcm",
        "Content-Type": "application/octet-stream",
        "Content-Length": String(encryptedBody.byteLength),
      },
      body: encryptedBody as unknown as BodyInit,
      signal: controller.signal,
    });
    const text = await resp.text().catch(() => "");
    const elapsed = Date.now() - startedAt;

    if (resp.status >= 200 && resp.status < 300) {
      console.log(`[webpush] delivered id=${sub.id} status=${resp.status} ms=${elapsed}`);
      return { ok: true, status: resp.status, gone: false };
    }
    const gone = resp.status === 404 || resp.status === 410;
    console.warn(
      `[webpush] failed id=${sub.id} status=${resp.status} gone=${gone} ms=${elapsed} body=${text.slice(0, 140)}`
    );
    return {
      ok: false,
      status: resp.status,
      gone,
      error: `Push server returned HTTP ${resp.status}${text ? `: ${text.slice(0, 100)}` : ""}`,
    };
  } catch (e) {
    const elapsed = Date.now() - startedAt;
    const msg = e instanceof Error ? e.message : "Web Push delivery failed";
    console.warn(`[webpush] exception id=${sub.id} ms=${elapsed} err=${msg}`);
    return { ok: false, status: 0, gone: false, error: msg };
  } finally {
    clearTimeout(timer);
  }
}
