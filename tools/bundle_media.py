#!/usr/bin/env python3
"""Bundle small media assets from the owner's original app into app assets.

Sources (owner-supplied, see docs/assets-inventory.md for provenance):
  --raw        decompiled res/raw dir of Kegel Men 1.7.0
               (default ~/workspace/decompiled/kegel-men-1.7.0/
                com.digitallence.kegelmanapp/resources/res/raw)
  --resources  guest-downloaded resource tree
               (default ~/workspace/your_files/kegel-resources)

Outputs under app/src/main/assets/media/ :
  audio/cues/    voice/tick phase cues + EN counts 1-20 (mono 56k mp3)
  audio/gongs/   breathing gong tracks (stereo 80k mp3)
  video/         find-muscle / PM story / exercise mp4 (720w, CRF 27)
  covers/        podcast (512px) + article (800px) covers as WebP q80,
                 one per content_seed.json coverPath

Re-running overwrites outputs deterministically. Requires ffmpeg + Pillow.
Prints a JSON inventory (source -> asset, bytes) to stdout.
"""
import argparse
import json
import os
import subprocess
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "app/src/main/assets")
MEDIA = os.path.join(ASSETS, "media")

# semantic asset name -> original res/raw file
CUES = {
    "squeeze.mp3": "sqstart2.mp3",        # voice squeeze-start cue (~2.0s)
    "relax.mp3": "relax.mp3",             # voice relax cue (~2.2s)
    "get-ready.mp3": "exercisestart.mp3", # exercise-start cue (~0.6s)
    "complete.mp3": "challengecomplete.mp3",
    "tick.mp3": "count.mp3",              # short count tick (~0.17s)
    "flick.mp3": "sound3.mp3",            # short UI/phase blip (~0.21s)
}
COUNTS = {f"count-{n:02d}.mp3": f"en{n}.mp3" for n in range(1, 21)}
GONGS = {
    "478.mp3": "gong478.mp3",
    "diaphragm.mp3": "gongdiaphragmrefreshing.mp3",
    "kegel-breathing-4-8.mp3": "kegelbreathing48.mp3",
    "nostril.mp3": "gongnotrill.mp3",
    "pursed-lips.mp3": "gongpursedlips.mp3",
}
VIDEOS = {
    "find-muscle.mp4": "src_assets_videos_pelvicflooranim.mp4",
    "find-muscle-test.mp4": "src_assets_video_pm_test.mp4",
    "exercise-demo.mp4": "src_assets_videos_exercise.mp4",
    "pm-story-1.mp4": "src_assets_video_pm_story_1.mp4",
    "pm-story-2.mp4": "src_assets_video_pm_story2.mp4",
    "pm-story-3.mp4": "src_assets_video_pm_story3.mp4",
    "pm-story-4.mp4": "src_assets_video_pm_story_4.mp4",
}


def run(cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL,
                   stderr=subprocess.DEVNULL)


def transcode_audio(src, dst, channels, bitrate):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    run(["ffmpeg", "-v", "error", "-y", "-i", src, "-vn",
         "-ac", str(channels), "-ar", "44100",
         "-codec:a", "libmp3lame", "-b:a", bitrate, dst])


def transcode_video(src, dst):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    run(["ffmpeg", "-v", "error", "-y", "-i", src,
         "-vf", "scale=720:-2", "-codec:v", "libx264", "-crf", "27",
         "-preset", "medium", "-profile:v", "high", "-pix_fmt", "yuv420p",
         "-codec:a", "aac", "-b:a", "64k", "-ac", "2",
         "-movflags", "+faststart", dst])


def covers(resources, inventory):
    from PIL import Image
    seed = json.load(open(os.path.join(ASSETS, "content_seed.json")))
    for kind, key, width in (("podcasts", "podcasts", 512),
                             ("articles", "articles", 800)):
        for item in seed[key]:
            cover = item["coverPath"]  # podcasts/covers/x | blogs/covers/y
            if not cover:
                continue
            candidates = [
                os.path.join(resources, cover),
                os.path.join(resources,
                             cover.replace("blogs/covers/", "blogs/images/")),
            ]
            src = next((c for c in candidates if os.path.exists(c)), None)
            if src is None:
                print(f"MISSING cover source for {cover}", file=sys.stderr)
                continue
            name = os.path.splitext(os.path.basename(cover))[0] + ".webp"
            dst = os.path.join(MEDIA, "covers", kind, name)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            im = Image.open(src).convert("RGB")
            if im.width > width:
                im = im.resize((width, round(im.height * width / im.width)),
                               Image.LANCZOS)
            im.save(dst, "WEBP", quality=80, method=6)
            inventory.append(entry(src, dst))


def entry(src, dst):
    return {"source": src, "asset": os.path.relpath(dst, ASSETS),
            "sourceBytes": os.path.getsize(src),
            "assetBytes": os.path.getsize(dst)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw", default=os.path.expanduser(
        "~/workspace/decompiled/kegel-men-1.7.0/"
        "com.digitallence.kegelmanapp/resources/res/raw"))
    ap.add_argument("--resources", default=os.path.expanduser(
        "~/workspace/your_files/kegel-resources"))
    args = ap.parse_args()

    inventory = []
    for group, mapping, channels, bitrate in (
            ("audio/cues", {**CUES, **COUNTS}, 1, "56k"),
            ("audio/gongs", GONGS, 2, "80k")):
        for name, orig in sorted(mapping.items()):
            src = os.path.join(args.raw, orig)
            dst = os.path.join(MEDIA, group, name)
            transcode_audio(src, dst, channels, bitrate)
            inventory.append(entry(src, dst))
    for name, orig in sorted(VIDEOS.items()):
        src = os.path.join(args.raw, orig)
        dst = os.path.join(MEDIA, "video", name)
        transcode_video(src, dst)
        inventory.append(entry(src, dst))
    covers(args.resources, inventory)

    total = sum(e["assetBytes"] for e in inventory)
    print(json.dumps({"files": len(inventory), "totalBytes": total,
                      "inventory": inventory}, indent=1))


if __name__ == "__main__":
    main()
