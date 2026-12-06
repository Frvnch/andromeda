#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
WORKER_DIR="$SCRIPT_DIR/../cloud-worker"

cd "$WORKER_DIR"

echo "=== Andromeda Cloud (Cloudflare Workers + D1) Setup & Deploy ==="
echo ""

if [ ! -d node_modules ]; then
  echo "Installing worker dependencies..."
  npm install
fi

echo "Checking Cloudflare authentication..."
if ! npx wrangler whoami >/dev/null 2>&1; then
  echo "Opening Cloudflare login in your browser..."
  npx wrangler login
fi

# Create D1 database if wrangler.toml still has placeholder ID
if grep -q "REPLACE_WITH_D1_DATABASE_ID" wrangler.toml; then
  echo "Creating Cloudflare D1 database 'andromeda-cloud-db'..."
  OUT="$(npx wrangler d1 create andromeda-cloud-db 2>&1 || true)"
  echo "$OUT"
  DB_ID="$(echo "$OUT" | grep -Eo '[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' | head -n 1 || true)"
  if [ -z "$DB_ID" ]; then
    echo "Looking up existing 'andromeda-cloud-db'..."
    DB_ID="$(npx wrangler d1 list | grep -A 1 'andromeda-cloud-db' | grep -Eo '[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' | head -n 1 || true)"
  fi
  if [ -z "$DB_ID" ]; then
    echo "ERROR: Could not automatically detect D1 database_id. Paste it into cloud-worker/wrangler.toml and re-run."
    exit 1
  fi
  sed -i '' "s/REPLACE_WITH_D1_DATABASE_ID/$DB_ID/g" wrangler.toml
  echo "Saved D1 database_id ($DB_ID) into wrangler.toml."
fi

echo ""
echo "Applying D1 database schema..."
npx wrangler d1 execute andromeda-cloud-db --remote --file=./schema.sql

echo ""
echo "Setting Admin Passcode (you will use this to sign into the Admin panel in Andromeda):"
npx wrangler secret put ADMIN_PASSWORD

echo ""
echo "Generating & uploading 256-bit Vault Encryption Key (protects TorBox & Simkl tokens at rest)..."
openssl rand -hex 32 | npx wrangler secret put VAULT_ENCRYPTION_KEY

echo ""
echo "Deploying Andromeda Cloud Worker..."
npx wrangler deploy

echo ""
echo "Done! Copy the *.workers.dev URL printed above into Settings -> Admin in Andromeda."
