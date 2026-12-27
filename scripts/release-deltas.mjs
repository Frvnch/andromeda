import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { createHash } from "node:crypto";
import { execFileSync } from "node:child_process";
import { pathToFileURL } from "node:url";

const BLOCK = 32 * 1024;
const MAGIC = Buffer.from("ADDELTA1");
const sha = bytes => createHash("sha256").update(bytes).digest("hex");

function checksum(buf, index) {
  let low = 0;
  let high = 0;
  for (let i = 0; i < BLOCK; i++) {
    low += buf[index + i];
    high += (BLOCK - i) * buf[index + i];
  }
  return [low & 65535, high & 65535];
}

/** Match complete base blocks anywhere in the new artifact, including after an insertion. */
export function buildDelta(base, target) {
  const blocks = new Map();
  for (let offset = 0; offset + BLOCK <= base.length; offset += BLOCK) {
    const [low, high] = checksum(base, offset);
    const key = low | (high << 16);
    const matches = blocks.get(key) || [];
    matches.push(offset);
    blocks.set(key, matches);
  }
  const header = Buffer.alloc(16);
  MAGIC.copy(header);
  header.writeBigUInt64BE(BigInt(target.length), 8);
  const parts = [header];

  function addLiteral(start, end) {
    if (start >= end) return;
    const command = Buffer.alloc(5);
    command[0] = 1;
    command.writeUInt32BE(end - start, 1);
    parts.push(command, target.subarray(start, end));
  }

  let offset = 0;
  let literalStart = 0;
  let [low, high] = target.length >= BLOCK ? checksum(target, 0) : [0, 0];
  while (offset + BLOCK <= target.length) {
    const matches = blocks.get(low | (high << 16));
    const old = matches?.find(position => base.subarray(position, position + BLOCK)
      .equals(target.subarray(offset, offset + BLOCK)));
    if (old !== undefined) {
      addLiteral(literalStart, offset);
      const command = Buffer.alloc(13);
      command.writeUInt32BE(BLOCK, 1);
      command.writeBigUInt64BE(BigInt(old), 5);
      parts.push(command);
      offset += BLOCK;
      literalStart = offset;
      if (offset + BLOCK <= target.length) [low, high] = checksum(target, offset);
    } else {
      const removed = target[offset];
      low = (low - removed + (target[offset + BLOCK] ?? 0)) & 65535;
      high = (high - BLOCK * removed + low) & 65535;
      offset++;
    }
  }
  addLiteral(literalStart, target.length);
  return Buffer.concat(parts);
}

function releaseTag(artifact, repo, name) {
  const url = new URL(artifact.downloadUrl || artifact.url);
  const prefix = `/${repo}/releases/download/`;
  if (url.origin !== "https://github.com" || !url.pathname.startsWith(prefix)) return null;
  const [tag, file, extra] = url.pathname.slice(prefix.length).split("/");
  return !extra && file === name && /^v\d+\.\d+\.\d+(?:-build\d+)?$/.test(tag) ? tag : null;
}

function appendDeltas(assets, baselinePath, repo) {
  if (!fs.existsSync(baselinePath)) return;
  const manifestPath = path.join(assets, "latest.json");
  const manifest = JSON.parse(fs.readFileSync(manifestPath, "utf8"));
  const baseline = JSON.parse(fs.readFileSync(baselinePath, "utf8"));
  const scratch = fs.mkdtempSync(path.join(os.tmpdir(), "andromeda-release-delta-"));
  try {
    for (const [platform, name] of [
      ["mac", "Andromeda-macOS.zip"],
      ["windows", "Andromeda-Windows-Setup.exe"],
      ["androidTv", "Andromeda-TV.apk"],
    ]) {
      const prior = baseline.platforms?.[platform];
      const target = manifest.platforms?.[platform];
      const targetPath = path.join(assets, name);
      if (!prior?.sha256 || !target?.sha256 || !fs.existsSync(targetPath)) continue;
      const fromVersionCode = prior.versionCode || baseline.versionCode;
      const targetCode = target.versionCode || manifest.versionCode;
      if (fromVersionCode < 29 || fromVersionCode >= targetCode) continue;
      try {
        const tag = releaseTag(prior, repo, name);
        if (!tag) continue;
        execFileSync("gh", ["release", "download", tag, "--repo", repo, "--pattern", name, "--dir", scratch],
          { stdio: ["ignore", "ignore", "inherit"] });
        const baseBytes = fs.readFileSync(path.join(scratch, name));
        const targetBytes = fs.readFileSync(targetPath);
        if (sha(baseBytes) !== prior.sha256 || sha(targetBytes) !== target.sha256) {
          throw new Error("release artifact checksum mismatch");
        }
        const delta = buildDelta(baseBytes, targetBytes);
        if (delta.length >= targetBytes.length * 0.85) continue;
        const filename = `${name}.from-${fromVersionCode}.delta`;
        const url = new URL(filename, target.downloadUrl || target.url).href;
        const sha256 = sha(delta);
        fs.writeFileSync(path.join(assets, filename), delta);
        fs.appendFileSync(path.join(assets, "SHA256SUMS.txt"), `${sha256}  ${filename}\n`);
        target.deltas = [{ fromVersionCode, baseSha256: prior.sha256, url, sha256, sizeBytes: delta.length }];
        console.log(`Added ${platform} delta from build ${fromVersionCode} (${delta.length} bytes).`);
      } catch (error) {
        console.warn(`Skipping optional ${platform} delta: ${error.message}`);
      }
    }
    fs.writeFileSync(manifestPath, `${JSON.stringify(manifest, null, 2)}\n`);
  } finally {
    fs.rmSync(scratch, { recursive: true, force: true });
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  appendDeltas(process.argv[2], process.argv[3], process.argv[4]);
}
