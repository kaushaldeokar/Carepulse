#!/usr/bin/env sh
# Creates .env from .env.example with fresh random JWT_SECRET and PII_ENCRYPTION_KEY.
# Usage: ./scripts/gen-env.sh [--force]   (refuses to overwrite an existing .env unless --force)
# Warning: changing PII_ENCRYPTION_KEY makes already-stored patient data undecryptable.
set -eu
root="$(cd "$(dirname "$0")/.." && pwd)"
target="$root/.env"

if [ -f "$target" ] && [ "${1:-}" != "--force" ]; then
  echo ".env already exists. Use --force to regenerate (this breaks decryption of existing PII)." >&2
  exit 1
fi

jwt="$(openssl rand -base64 48 | tr -d '\n')"
pii="$(openssl rand -base64 32 | tr -d '\n')"

# '|' as sed delimiter: base64 may contain '/' and '+'
sed -e "s|^JWT_SECRET=.*|JWT_SECRET=$jwt|" \
    -e "s|^PII_ENCRYPTION_KEY=.*|PII_ENCRYPTION_KEY=$pii|" \
    "$root/.env.example" > "$target"
echo "Wrote $target with new random JWT_SECRET and PII_ENCRYPTION_KEY."
