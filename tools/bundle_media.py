#!/usr/bin/env python3
"""Bundle curated offline media assets from kegel-alpha-resources into APK assets.

Sources (local owner-supplied resource tree):
  --raw        kegel-alpha-resources/kegel-men/bundled/
               com.digitallence.kegelmanapp/resources/res/raw
  --resources  kegel-alpha-resources/kegel-men/downloaded-resources

Outputs under app/src/main/assets/media/ :
  audio/cues/        voice/tick phase cues + EN counts 1-20 (mono 56k mp3)
  audio/gongs/       breathing gong tracks (stereo 80k mp3)
  video/             7 pelvic anatomy/story/test/demo clips (720w CRF 27, muted)
  video/fitness/     11 curated pelvic-health fitness loops (720w CRF 26, muted)
  covers/podcasts/   23 podcast covers (512px WebP q80)
  covers/articles/   52 article covers (800px WebP q80)
  covers/guides/     8 guide covers (640px WebP q80)
  covers/programs/   2 curated body-program covers (640px WebP q80)
  covers/challenges/ 9 challenge covers (512px WebP q80)
  covers/exercises/  11 curated exercise thumbnails (480px WebP q80)

Re-running overwrites outputs deterministically. Requires ffmpeg + Pillow.
Prints a JSON summary to stdout.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "app/src/main/assets")
MEDIA = os.path.join(ASSETS, "media")

DEFAULT_RAW = os.path.join(
    REPO,
    "kegel-alpha-resources/kegel-men/bundled/"
    "com.digitallence.kegelmanapp/resources/res/raw",
)
DEFAULT_RESOURCES = os.path.join(
    REPO,
    "kegel-alpha-resources/kegel-men/downloaded-resources",
)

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
PELVIC_VIDEOS = {
    "find-muscle.mp4": "src_assets_videos_pelvicflooranim.mp4",
    "find-muscle-test.mp4": "src_assets_video_pm_test.mp4",
    "exercise-demo.mp4": "src_assets_videos_exercise.mp4",
    "pm-story-1.mp4": "src_assets_video_pm_story_1.mp4",
    "pm-story-2.mp4": "src_assets_video_pm_story2.mp4",
    "pm-story-3.mp4": "src_assets_video_pm_story3.mp4",
    "pm-story-4.mp4": "src_assets_video_pm_story_4.mp4",
}

# 11 curated pelvic-health fitness exercise loops (across 2 focused routines)
FITNESS_VIDEOS = {
    "id1-2.mp4": "fitness-videos/id1-2.mp4",     # Child's Pose
    "id2-1.mp4": "fitness-videos/id2-1.mp4",     # Cat-Cow
    "id4-1.mp4": "fitness-videos/id4-1.mp4",     # Knees to Chest
    "id5-1.mp4": "fitness-videos/id5-1.mp4",     # Pelvic Tilt
    "id8-1.mp4": "fitness-videos/id8-1.mp4",     # Garland Pose (Deep Squat)
    "id11-1.mp4": "fitness-videos/id11-1.mp4",   # Pelvic Tilt with Glute Bridge
    "id15-1.mp4": "fitness-videos/id15-1.mp4",   # Bird Dog
    "id17-1.mp4": "fitness-videos/id17-1.mp4",   # Plank
    "id18-1.mp4": "fitness-videos/id18-1.mp4",   # Sumo Squat
    "id27-1.mp4": "fitness-videos/id27-1.mp4",   # Downward Dog
    "id32-1.mp4": "fitness-videos/id32-1.mp4",   # Split Tabletop
}

GUIDE_COVERS = {
    "guide-01.webp": "community/images/id1.jpg",
    "guide-02.webp": "community/images/id2.jpg",
    "guide-03.webp": "community/images/id3-v2.jpg",
    "guide-04.webp": "community/images/id4.jpg",
    "guide-05.webp": "community/images/id5.jpg",
    "guide-06.webp": "community/images/id6.jpg",
    "guide-07.webp": "community/images/id7.jpg",
    "guide-08.webp": "community/images/id8.jpg",
}

PROGRAM_COVERS = {
    "pelvic-release.webp": "plan/images/stretch-plan.jpg",
    "pelvic-core.webp": "plan/images/abs-plan.jpg",
}

CHALLENGE_COVERS = {
    "challenge-1.webp": "plan/images/nosmoking-2.jpg",
    "challenge-2.webp": "plan/images/stopwatchingporn-2.jpg",
    "challenge-3.webp": "plan/images/eat-smart-2.jpg",
    "challenge-4.webp": "plan/images/powerfull-2.jpg",
    "challenge-5.webp": "plan/images/hot-cold-compress-2.jpg",
    "challenge-6.webp": "plan/images/good-sleep-2.jpg",
    "challenge-7.webp": "plan/images/phone-away-2.jpg",
    "challenge-8.webp": "plan/images/no-sugar-2.jpg",
    "challenge-9.webp": "plan/images/dont-masturbate-2.jpg",
}

EXERCISE_THUMBS = {
    f"id{n}.webp": f"plan/images/id{n}.jpg"
    for n in (1, 2, 4, 5, 8, 11, 15, 17, 18, 27, 32)
}


def run(cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL,
                   stderr=subprocess.DEVNULL)


def transcode_audio(src, dst, channels, bitrate):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    run(["ffmpeg", "-v", "error", "-y", "-i", src, "-vn",
         "-ac", str(channels), "-ar", "44100",
         "-codec:a", "libmp3lame", "-b:a", bitrate, dst])


def transcode_video_muted(src, dst, crf=26):
    """Transcode to 720px wide H.264 faststart, stripping silent audio (-an)."""
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    run(["ffmpeg", "-v", "error", "-y", "-i", src, "-an",
         "-vf", "scale=720:-2", "-codec:v", "libx264", "-crf", str(crf),
         "-preset", "medium", "-profile:v", "high", "-pix_fmt", "yuv420p",
         "-movflags", "+faststart", dst])


def save_webp(src, dst, max_width, quality=80):
    from PIL import Image
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    im = Image.open(src).convert("RGB")
    if im.width > max_width:
        im = im.resize((max_width, round(im.height * max_width / im.width)),
                       Image.LANCZOS)
    im.save(dst, "WEBP", quality=quality, method=6)


def bundle_seed_covers(resources, inventory):
    seed = json.load(open(os.path.join(ASSETS, "content_seed.json")))
    for kind, key, width in (("podcasts", "podcasts", 512),
                             ("articles", "articles", 800)):
        for item in seed[key]:
            cover = item["coverPath"]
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
            save_webp(src, dst, width)
            inventory.append(entry(src, dst))


def bundle_mapped_covers(resources, subdir, mapping, width, inventory):
    for dst_name, rel_src in sorted(mapping.items()):
        src = os.path.join(resources, rel_src)
        if not os.path.exists(src):
            print(f"MISSING cover source {src}", file=sys.stderr)
            continue
        dst = os.path.join(MEDIA, "covers", subdir, dst_name)
        save_webp(src, dst, width)
        inventory.append(entry(src, dst))


def entry(src, dst):
    return {
        "source": os.path.relpath(src, REPO),
        "asset": os.path.relpath(dst, ASSETS),
        "sourceBytes": os.path.getsize(src),
        "assetBytes": os.path.getsize(dst),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw", default=DEFAULT_RAW)
    ap.add_argument("--resources", default=DEFAULT_RESOURCES)
    ap.add_argument("--clean", action="store_true",
                    help="Remove existing assets/media before bundling")
    args = ap.parse_args()

    if args.clean and os.path.exists(MEDIA):
        shutil.rmtree(MEDIA)

    inventory = []
    # 1. Audio cues + breathing gongs
    for group, mapping, channels, bitrate in (
            ("audio/cues", {**CUES, **COUNTS}, 1, "56k"),
            ("audio/gongs", GONGS, 2, "80k")):
        for name, orig in sorted(mapping.items()):
            src = os.path.join(args.raw, orig)
            dst = os.path.join(MEDIA, group, name)
            transcode_audio(src, dst, channels, bitrate)
            inventory.append(entry(src, dst))

    # 2. Pelvic anatomy / story / test / exercise-demo videos (muted)
    for name, orig in sorted(PELVIC_VIDEOS.items()):
        src = os.path.join(args.raw, orig)
        dst = os.path.join(MEDIA, "video", name)
        transcode_video_muted(src, dst, crf=27)
        inventory.append(entry(src, dst))

    # 3. Curated fitness loop videos (11 high-impact pelvic-health exercises, muted)
    for name, rel_src in sorted(FITNESS_VIDEOS.items()):
        src = os.path.join(args.resources, rel_src)
        dst = os.path.join(MEDIA, "video", "fitness", name)
        transcode_video_muted(src, dst, crf=26)
        inventory.append(entry(src, dst))

    # 4. Covers: podcasts, articles, guides, programs, challenges, exercises
    bundle_seed_covers(args.resources, inventory)
    bundle_mapped_covers(args.resources, "guides", GUIDE_COVERS, 640, inventory)
    bundle_mapped_covers(args.resources, "programs", PROGRAM_COVERS, 640, inventory)
    bundle_mapped_covers(args.resources, "challenges", CHALLENGE_COVERS, 512, inventory)
    bundle_mapped_covers(args.resources, "exercises", EXERCISE_THUMBS, 480, inventory)

    by_group = {}
    for e in inventory:
        parts = e["asset"].split("/")
        grp = "/".join(parts[:3]) if len(parts) >= 3 else "/".join(parts[:2])
        g = by_group.setdefault(grp, {"files": 0, "bytes": 0})
        g["files"] += 1
        g["bytes"] += e["assetBytes"]

    total = sum(e["assetBytes"] for e in inventory)
    print(json.dumps({
        "files": len(inventory),
        "totalBytes": total,
        "totalMiB": round(total / (1024 * 1024), 2),
        "groups": by_group,
    }, indent=2))


if __name__ == "__main__":
    main()
