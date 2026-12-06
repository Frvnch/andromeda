const CROCKFORD = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

export function normalizeInviteCode(raw: string): string {
  const upper = raw.trim().toUpperCase().replace(/[\s-]+/g, "");
  const withoutPrefix = upper.startsWith("ANDR") ? upper.slice(4) : upper;
  let normalized = "";
  for (const ch of withoutPrefix) {
    if (ch === "O") normalized += "0";
    else if (ch === "I" || ch === "L") normalized += "1";
    else normalized += ch;
  }
  return `ANDR${normalized}`;
}

export function generateOneTimeInviteCode(): string {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  let body = "";
  for (let i = 0; i < 8; i++) {
    body += CROCKFORD[bytes[i] % CROCKFORD.length];
  }
  return `ANDR-${body.slice(0, 4)}-${body.slice(4, 8)}`;
}

export function maskUsedInviteCode(displayCode: string): string {
  const clean = displayCode.trim();
  if (clean.length < 4) return "ANDR-••••-••••";
  return `ANDR-••••-${clean.slice(-4)}`;
}

export function randomId(prefix: string, byteLen = 10): string {
  const bytes = new Uint8Array(byteLen);
  crypto.getRandomValues(bytes);
  return `${prefix}_${bytesToHex(bytes)}`;
}

export function randomTokenHex(byteLen = 32): string {
  const bytes = new Uint8Array(byteLen);
  crypto.getRandomValues(bytes);
  return bytesToHex(bytes);
}

export async function sha256Hex(input: string): Promise<string> {
  const data = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return bytesToHex(new Uint8Array(digest));
}

export function timingSafeEqual(a: string, b: string): boolean {
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  const maxLen = Math.max(ab.length, bb.length);
  let diff = ab.length ^ bb.length;
  for (let i = 0; i < maxLen; i++) {
    diff |= (ab[i] ?? 0) ^ (bb[i] ?? 0);
  }
  return diff === 0;
}

async function deriveAesKey(masterSecret: string): Promise<CryptoKey> {
  const keyMaterial = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(`andromeda-vault-v1:${masterSecret}`)
  );
  return crypto.subtle.importKey(
    "raw",
    keyMaterial,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"]
  );
}

export async function encryptSecret(plaintext: string, masterSecret: string): Promise<string> {
  if (!plaintext) return "";
  const key = await deriveAesKey(masterSecret);
  const iv = new Uint8Array(12);
  crypto.getRandomValues(iv);
  const cipherBuf = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv },
    key,
    new TextEncoder().encode(plaintext)
  );
  return `v1:${bytesToBase64(iv)}:${bytesToBase64(new Uint8Array(cipherBuf))}`;
}

export async function decryptSecret(stored: string, masterSecret: string): Promise<string> {
  if (!stored || !stored.startsWith("v1:")) return "";
  const parts = stored.split(":");
  if (parts.length !== 3) return "";
  try {
    const key = await deriveAesKey(masterSecret);
    const iv = base64ToBytes(parts[1]);
    const cipherBytes = base64ToBytes(parts[2]);
    const plainBuf = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv: iv as unknown as BufferSource },
      key,
      cipherBytes as unknown as BufferSource
    );
    return new TextDecoder().decode(plainBuf);
  } catch {
    return "";
  }
}

function bytesToHex(bytes: Uint8Array): string {
  let out = "";
  for (const b of bytes) {
    out += b.toString(16).padStart(2, "0");
  }
  return out;
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary);
}

function base64ToBytes(b64: string): Uint8Array {
  const binary = atob(b64);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
  return out;
}
