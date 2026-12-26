#!/usr/bin/env node
/**
 * Zero-dependency Ed25519 update signing & SHA-256 helper for Andromeda macOS & Android TV releases.
 * No paid Apple Developer certificate required — uses standard Ed25519 (verified via JDK 17 Signature("Ed25519")).
 *
 * Usage:
 *   node scripts/sign-update.mjs keygen [out-dir]
 *   node scripts/sign-update.mjs pubkey <private-key-pem>
 *   node scripts/sign-update.mjs sign <artifact-file> <private-key-pem> [--out <sig-file>]
 *   node scripts/sign-update.mjs sign-sha256 <artifact-file> <private-key-pem> [--out <sig-file>]
 *   node scripts/sign-update.mjs verify <artifact-file> <base64-sig-or-file> <public-key-b64-der>
 *   node scripts/sign-update.mjs verify-sha256 <artifact-file> <base64-sig-or-file> <public-key-b64-der>
 *   node scripts/sign-update.mjs sha256 <artifact-file>
 *
 * Optional environment variable:
 *   ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD  Passphrase for encrypted PKCS8 Ed25519 private keys.
 */
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

const [, , cmd, ...rest] = process.argv;

function loadPrivateKey(privPath) {
  let raw = fs.readFileSync(privPath, "utf8").trim();
  // Support base64-encoded PEM stored in CI secrets as well as raw PEM text
  if (!raw.includes("BEGIN ") && !raw.includes("PRIVATE KEY")) {
    const decoded = Buffer.from(raw.replace(/\s+/g, ""), "base64").toString("utf8").trim();
    if (decoded.includes("PRIVATE KEY")) {
      raw = decoded;
    }
  }
  const passphrase = process.env.ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD || undefined;
  return crypto.createPrivateKey(passphrase ? { key: raw, passphrase } : raw);
}

if (cmd === "keygen") {
  const outDir = path.resolve(rest[0] || path.join(process.env.HOME || ".", ".andromeda-keys"));
  fs.mkdirSync(outDir, { recursive: true, mode: 0o700 });
  const { publicKey, privateKey } = crypto.generateKeyPairSync("ed25519");
  const passphrase = process.env.ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD || "";
  const privPem = passphrase
    ? privateKey.export({ type: "pkcs8", format: "pem", cipher: "aes-256-cbc", passphrase })
    : privateKey.export({ type: "pkcs8", format: "pem" });
  const pubDerB64 = publicKey.export({ type: "spki", format: "der" }).toString("base64");
  const privPath = path.join(outDir, "andromeda-update-ed25519.pem");
  const pubPath = path.join(outDir, "andromeda-update-ed25519.pub.b64");
  fs.writeFileSync(privPath, privPem, { mode: 0o600 });
  fs.writeFileSync(pubPath, `${pubDerB64}\n`, { mode: 0o644 });
  console.log("Generated free Ed25519 update signing keypair:");
  console.log("  Private key (KEEP SECRET & BACK UP):", privPath);
  console.log("  Passphrase protected:               ", passphrase ? "yes" : "no");
  console.log("  Public key (SPKI base64):           ", pubDerB64);
  console.log("  Saved public key to:                ", pubPath);
  process.exit(0);
}

if (cmd === "pubkey") {
  const privPath = rest[0];
  if (!privPath || !fs.existsSync(privPath)) {
    console.error("Usage: node scripts/sign-update.mjs pubkey <private-key-pem>");
    process.exit(1);
  }
  const privKey = loadPrivateKey(privPath);
  const pubKey = crypto.createPublicKey(privKey);
  const pubDerB64 = pubKey.export({ type: "spki", format: "der" }).toString("base64");
  process.stdout.write(`${pubDerB64}\n`);
  process.exit(0);
}

const SHA256_SIG_PREFIX = "andromeda-sha256-v1:";

function sha256FileHex(filePath) {
  const hash = crypto.createHash("sha256");
  const fd = fs.openSync(filePath, "r");
  const buf = Buffer.allocUnsafe(64 * 1024);
  try {
    let bytesRead = 0;
    while ((bytesRead = fs.readSync(fd, buf, 0, buf.length, null)) > 0) {
      hash.update(buf.subarray(0, bytesRead));
    }
  } finally {
    fs.closeSync(fd);
  }
  return hash.digest("hex");
}

if (cmd === "sha256") {
  const filePath = rest[0];
  if (!filePath || !fs.existsSync(filePath)) {
    console.error("Usage: node scripts/sign-update.mjs sha256 <artifact-file>");
    process.exit(1);
  }
  process.stdout.write(`${sha256FileHex(filePath)}\n`);
  process.exit(0);
}

if (cmd === "sign" || cmd === "sign-sha256") {
  const [filePath, privPath, ...flags] = rest;
  let outPath = "";
  for (let i = 0; i < flags.length; i++) {
    if (flags[i] === "--out" && flags[i + 1]) {
      outPath = flags[i + 1];
      i++;
    }
  }
  if (!filePath || !privPath || !fs.existsSync(filePath) || !fs.existsSync(privPath)) {
    console.error(`Usage: node scripts/sign-update.mjs ${cmd} <artifact-file> <private-key-pem> [--out <sig-file>]`);
    process.exit(1);
  }
  const data = cmd === "sign-sha256"
    ? Buffer.from(`${SHA256_SIG_PREFIX}${sha256FileHex(filePath)}`, "utf8")
    : fs.readFileSync(filePath);
  const privKey = loadPrivateKey(privPath);
  const sig = crypto.sign(null, data, privKey).toString("base64");
  if (outPath) {
    fs.writeFileSync(outPath, `${sig}\n`, { mode: 0o644 });
  }
  process.stdout.write(`${sig}\n`);
  process.exit(0);
}

if (cmd === "verify" || cmd === "verify-sha256") {
  const [filePath, sigArg, pubDerB64] = rest;
  if (!filePath || !sigArg || !pubDerB64 || !fs.existsSync(filePath)) {
    console.error(`Usage: node scripts/sign-update.mjs ${cmd} <artifact-file> <base64-sig-or-file> <public-key-b64-der>`);
    process.exit(1);
  }
  const sigB64 = fs.existsSync(sigArg) ? fs.readFileSync(sigArg, "utf8").trim() : sigArg.trim();
  const data = cmd === "verify-sha256"
    ? Buffer.from(`${SHA256_SIG_PREFIX}${sha256FileHex(filePath)}`, "utf8")
    : fs.readFileSync(filePath);
  const pubKey = crypto.createPublicKey({
    key: Buffer.from(pubDerB64.trim(), "base64"),
    format: "der",
    type: "spki",
  });
  const ok = crypto.verify(null, data, pubKey, Buffer.from(sigB64, "base64"));
  console.log(ok ? "VALID" : "INVALID");
  process.exit(ok ? 0 : 2);
}

console.error("Unknown command. Use: keygen | pubkey | sign | sign-sha256 | verify | verify-sha256 | sha256");
process.exit(1);
