#!/usr/bin/env bash
# Upload the 23 transcoded 64k mono podcast MP3s + manifest.json from r2-staging/
# to the Cloudflare R2 bucket `paurush-media` (https://paurush-media.evertraillabs.in/).
#
# Prereq (one-time): npx wrangler login   (or export CLOUDFLARE_API_TOKEN + CLOUDFLARE_ACCOUNT_ID)
set -euo pipefail

BUCKET="${R2_BUCKET:-paurush-media}"
STAGING="${1:-r2-staging}"

if [[ ! -d "$STAGING/podcasts/audio" ]]; then
  echo "Missing $STAGING/podcasts/audio — run: python3 tools/publish_cloudflare_r2.py --base-url https://paurush-media.evertraillabs.in/" >&2
  exit 1
fi

echo "Uploading 23 podcasts to R2 bucket '$BUCKET'..."
for f in "$STAGING"/podcasts/audio/*.mp3; do
  key="podcasts/audio/$(basename "$f")"
  echo "  -> $key ($(du -h "$f" | cut -f1))"
  npx --yes wrangler r2 object put "$BUCKET/$key" \
    --remote \
    --file "$f" \
    --content-type "audio/mpeg" \
    --cache-control "public, max-age=31536000, immutable"
done

echo "  -> manifest.json"
npx --yes wrangler r2 object put "$BUCKET/manifest.json" \
  --remote \
  --file "$STAGING/manifest.json" \
  --content-type "application/json" \
  --cache-control "public, max-age=300"

echo "Done! Verify with:"
echo "  curl -sI https://paurush-media.evertraillabs.in/manifest.json"
echo "  curl -sI -H 'Range: bytes=0-1023' https://paurush-media.evertraillabs.in/podcasts/audio/better-man-episode1.mp3"
