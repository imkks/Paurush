#!/usr/bin/env python3
"""Transcode the 23 podcast episodes for Cloudflare R2 and generate manifest.json.

All training media (cues, gongs, curated fitness/pelvic videos, covers) lives
inside the APK (see tools/bundle_media.py). Only long-form podcast audio is
hosted on Cloudflare R2 so the app stays lean and 100% offline-capable for
daily training.

Usage:
  python3 tools/publish_cloudflare_r2.py [--bitrate 64k] [--base-url https://...]
                                         [--manifest-version N]

Publish order matters: upload media objects first, manifest.json last
(short cache TTL). Bump --manifest-version whenever any item path/size/
sha256 changes; the app's remote-manifest update rejects downgrades and
same-version mutations and falls back to the cached/bundled manifest.
"""
import argparse
import concurrent.futures
import hashlib
import json
import os
import subprocess
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
DEFAULT_PODCASTS = (
    REPO / "kegel-alpha-resources/kegel-men/downloaded-resources/podcasts/audio"
)
SEED_PATH = REPO / "app/src/main/assets/content_seed.json"
MANIFEST_PATH = REPO / "app/src/main/assets/manifest.json"
STAGING_DIR = REPO / "r2-staging"


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def transcode_one(args):
    item, src_dir, dst_dir, bitrate = args
    rel_path = item["audioPath"]  # podcasts/audio/<file>.mp3
    fname = os.path.basename(rel_path)
    src = src_dir / fname
    dst = dst_dir / rel_path
    dst.parent.mkdir(parents=True, exist_ok=True)
    if not src.exists():
        raise FileNotFoundError(f"Missing podcast source: {src}")
    subprocess.run(
        [
            "ffmpeg", "-v", "error", "-y", "-i", str(src), "-vn",
            "-ac", "1", "-ar", "44100",
            "-codec:a", "libmp3lame", "-b:a", bitrate,
            str(dst),
        ],
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    size_bytes = dst.stat().st_size
    digest = sha256_file(dst)
    return {
        "id": item["id"],
        "title": item["title"],
        "path": rel_path,
        "sizeBytes": size_bytes,
        "sha256": digest,
        "rawBytes": src.stat().st_size,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--podcasts", type=Path, default=DEFAULT_PODCASTS)
    ap.add_argument("--staging", type=Path, default=STAGING_DIR)
    ap.add_argument("--bitrate", default="64k", help="Mono MP3 bitrate (default 64k)")
    ap.add_argument(
        "--base-url",
        default="https://paurush-media.evertraillabs.in/",
        help="Public Cloudflare R2 base URL (trailing slash added if missing)",
    )
    ap.add_argument("--workers", type=int, default=max(2, (os.cpu_count() or 4) // 2))
    ap.add_argument(
        "--manifest-version", type=int, default=None,
        help="manifestVersion to write (default: keep the bundled manifest's "
             "version; bump it whenever item hashes/paths change — the app "
             "rejects same-version mutations and downgrades)",
    )
    args = ap.parse_args()

    seed = json.loads(SEED_PATH.read_text(encoding="utf-8"))
    podcasts = seed["podcasts"]
    jobs = [(p, args.podcasts, args.staging, args.bitrate) for p in podcasts]

    results = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        for res in pool.map(transcode_one, jobs):
            results.append(res)

    base_url = args.base_url.rstrip("/") + "/"
    manifest_items = [
        {
            "id": r["id"],
            "title": r["title"],
            "path": r["path"],
            "sizeBytes": r["sizeBytes"],
            "sha256": r["sha256"],
        }
        for r in results
    ]

    # Preserve version + any non-podcast packs from the bundled manifest so
    # re-running this script cannot silently downgrade the manifest or drop
    # a pack (e.g. fitness-videos) that a later publish added.
    existing = {}
    if MANIFEST_PATH.exists():
        try:
            existing = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            existing = {}
    existing_packs = existing.get("packs", [])
    podcasts_version = next(
        (p.get("version", 1) for p in existing_packs if p.get("id") == "podcasts"), 1
    )
    other_packs = [p for p in existing_packs if p.get("id") != "podcasts"]
    manifest = {
        "manifestVersion": args.manifest_version
        if args.manifest_version is not None
        else existing.get("manifestVersion", 1),
        "baseUrl": base_url,
        "packs": [
            {
                "id": "podcasts",
                "version": podcasts_version,
                "items": manifest_items,
            },
            *other_packs,
        ],
    }

    # Update seed sizeMb so Library UI displays accurate download sizes
    by_id = {r["id"]: r for r in results}
    for p in seed["podcasts"]:
        r = by_id.get(p["id"])
        if r:
            p["sizeMb"] = round(r["sizeBytes"] / 1_000_000, 1)
    SEED_PATH.write_text(json.dumps(seed, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    manifest_text = json.dumps(manifest, ensure_ascii=False, indent=1) + "\n"
    MANIFEST_PATH.write_text(manifest_text, encoding="utf-8")
    (args.staging / "manifest.json").write_text(manifest_text, encoding="utf-8")

    raw_tot = sum(r["rawBytes"] for r in results)
    out_tot = sum(r["sizeBytes"] for r in results)
    print(json.dumps({
        "episodes": len(results),
        "bitrate": args.bitrate,
        "rawMB": round(raw_tot / 1_000_000, 2),
        "transcodedMB": round(out_tot / 1_000_000, 2),
        "baseUrl": base_url,
        "stagingDir": str(args.staging),
    }, indent=2))


if __name__ == "__main__":
    main()
