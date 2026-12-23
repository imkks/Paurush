#!/usr/bin/env python3
"""Generate app/src/main/assets/content_seed.json + manifest.json.

Sources (read-only, local): the downloaded-resources folder holding
CATALOGUE.md and api-json/{get-podcasts,get-blogs,get-plan-tab,get-daily-tip}.json.
Only metadata is copied: titles, categories, durations, read times and
*relative file paths* (basename only). No media, no source URLs, no tokens.

Derived / invented content (labelled in the seed's "_meta" block):
  * Tips day 2+ are rotation tips derived from real article titles.
  * Guide read-times are estimated from catalogue character counts.
  * One knowledge feedback line (source feedback was null).
  * Program sets/reps are NOT invented: they come from the plan payload's
    pivot repeat/duration values.
  * Manifest sizes are approximations from CATALOGUE.md MB figures;
    sha256 is an empty placeholder filled at publish time.

Usage: python3 tools/generate_seed.py [--resources DIR] [--out DIR]
"""
import argparse
import html
import json
import re
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
DEFAULT_RESOURCES = Path.home() / "workspace/your_files/kegel-resources"
DEFAULT_OUT = REPO / "app/src/main/assets"


def load_data(resources: Path, name: str):
    with open(resources / "api-json" / name, encoding="utf-8") as fh:
        return json.load(fh)["data"]


def basename(url: str) -> str:
    """Relative filename only — source hosts/URLs never enter the seed."""
    return (url or "").rstrip("/").rsplit("/", 1)[-1]


def strip_html(text: str) -> str:
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", text or ""))).strip()


def parse_catalogue(resources: Path):
    """Podcast audio file+size by title, fitness videos, guide titles."""
    text = (resources / "CATALOGUE.md").read_text(encoding="utf-8")
    podcasts = {}  # normalised title -> (audio file, size MB, order)
    fitness = {}   # path -> (exercise title, size MB)
    guides = []    # (title, chars)
    for line in text.splitlines():
        m = re.match(r"\|\s*(\d+)\s*\|\s*(.+?)\s*\|[^|]*\|[^|]*\|[^|]*\|\s*`podcasts/audio/([^`]+)`\s*\(([\d.]+) MB\)", line)
        if m:
            podcasts[m.group(2).strip().lower()] = (m.group(3), float(m.group(4)), int(m.group(1)))
            continue
        m = re.match(r"-\s*\*\*(.+?)\*\*\s*—\s*`fitness-videos/([^`]+)`\s*\(([\d.]+) MB\)", line)
        if m:
            fitness.setdefault(m.group(2), (m.group(1).strip(), float(m.group(3))))
            continue
        m = re.match(r"-\s*\[\d+\]\s*\*\*(.+?)\*\*\s*\((\d+) chars\)", line)
        if m:
            guides.append((m.group(1).strip(), int(m.group(2))))
    return podcasts, fitness, guides


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--resources", type=Path, default=DEFAULT_RESOURCES)
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT)
    args = ap.parse_args()
    res, out = args.resources, args.out
    cat_podcasts, cat_fitness, cat_guides = parse_catalogue(res)

    # --- Podcasts: 23, catalogue (episode) order -------------------------
    podcasts = []
    for p in load_data(res, "get-podcasts.json"):
        audio, size_mb, order = cat_podcasts[p["title"].strip().lower()]
        podcasts.append((order, {
            "id": f"podcast-{order:02d}",
            "title": p["title"].strip(),
            "category": p["podcast_category"]["title"],
            "durationSec": int(p["duration_seconds"]),
            "sizeMb": size_mb,
            "audioPath": f"podcasts/audio/{audio}",
            "coverPath": f"podcasts/covers/{basename(p['image_url'])}",
        }))
    podcasts = [p for _, p in sorted(podcasts)]

    # --- Articles: 52 -----------------------------------------------------
    blogs = load_data(res, "get-blogs.json")
    categories = {c["identifier"]: c["name"] for c in blogs["categories"]}
    articles = [{
        "id": f"article-{b['identifier']}",
        "title": b["title"].strip(),
        "category": categories.get(b["blog_category_identifier"], "Guides"),
        "readMinutes": int(b["reading_time"]),
        "coverPath": f"blogs/covers/{basename(b['cover_image_url'])}",
    } for b in blogs["blogs"]]
    articles.sort(key=lambda a: (a["category"], a["title"]))

    # --- Plan tab: challenges, knowledge, programs ------------------------
    plan = load_data(res, "get-plan-tab.json")

    def payload_lines(raw, key):
        # advice/benefits arrive as a JSON string of [{"advice": "..."}] /
        # [{"benefit": "..."}]; tolerate a real list or plain strings too.
        try:
            items = json.loads(raw) if isinstance(raw, str) else (raw or [])
        except (ValueError, TypeError):
            return []
        lines = []
        for item in items if isinstance(items, list) else []:
            text = item.get(key, "") if isinstance(item, dict) else str(item)
            text = re.sub(r"\s+", " ", text or "").strip()
            if text:
                lines.append(text)
        return lines

    challenges = [{
        "id": f"challenge-{c['identifier']}",
        "title": c["title"].strip(),
        "days": int(c["duration"]),
        "description": re.sub(r"\s+", " ", c["description"]).strip()[:280],
        "advice": payload_lines(c.get("advice"), "advice"),
        "benefits": payload_lines(c.get("benefits"), "benefit"),
    } for c in sorted(plan["challenges"], key=lambda c: c.get("order") or 0)]

    knowledge = []
    for q in plan["knowledge_test"]:
        options = [o["answer"].strip() for o in q["options"]]
        correct = next(i for i, o in enumerate(q["options"])
                       if str(o["id"]) == str(q["correct_answer"]))
        feedback = (q.get("feedback") or "").strip()
        if not feedback:  # source feedback null for this one question
            feedback = "The pelvic floor sits at the base of the pelvis."
        # Group/level from the original question_id ("F1-L1-Q1"); fall back
        # to group_identifier, then F1-L1.
        m = re.match(r"([A-Za-z]+\d+)-L(\d+)", q.get("question_id") or "")
        group_id = m.group(1).upper() if m else f"F{q.get('group_identifier') or 1}"
        level = int(m.group(2)) if m else 1
        knowledge.append({"question": q["question"].strip(), "options": options,
                          "correctIndex": correct, "feedback": feedback,
                          "groupId": group_id, "level": level})

    programs = []
    fitness_videos = dict(cat_fitness)  # path -> (title, MB); sizes may be 0
    for prog in plan["body_fitness"]:
        exercises = []
        for e in prog["exercises"]:
            for key in ("loop_video_url", "loop_video_url2"):
                if e.get(key):
                    fitness_videos.setdefault(basename(e[key]), (e["name"].strip(), 0.0))
            pivot = e.get("pivot") or {}
            dose = f"{pivot.get('repeat')} reps"
            if pivot.get("bilateral"):
                dose += " / side"
            if pivot.get("duration"):
                dose += f" · ~{pivot['duration']}s"
            # Structured dose (audit §8): duration is the total across
            # both sides when bilateral; hold_at/hold_duration only on
            # hold exercises (Plank, Side Plank).
            exercise = {"name": e["name"].strip(), "dose": dose,
                        "repeat": int(pivot.get("repeat") or 0),
                        "durationSec": int(pivot.get("duration") or 0),
                        "bilateral": bool(pivot.get("bilateral"))}
            if pivot.get("hold_at") is not None:
                exercise["holdAtSec"] = int(pivot["hold_at"])
            if pivot.get("hold_duration") is not None:
                exercise["holdDurationSec"] = int(pivot["hold_duration"])
            exercises.append(exercise)
        programs.append({"name": prog["name"].strip(),
                         "difficulty": int(prog["difficulty"]),
                         "exercises": exercises})

    # --- Guides: 8 community-education titles from the catalogue ---------
    guides = [{
        "id": f"guide-{i + 1:02d}",
        "title": title,
        "category": "Guides",
        "readMinutes": max(1, round(chars / 900)),  # estimated, see _meta
        "coverPath": "",
    } for i, (title, chars) in enumerate(cat_guides)]

    # --- Tips: day 1 real (3 pages condensed), then derived rotation -----
    tip = load_data(res, "get-daily-tip.json")
    pages = sorted(tip["pages"], key=lambda p: p["page"])
    condensed = " ".join(
        " ".join(re.split(r"(?<=[.!?])\s+",
                          strip_html(p["html_content"]).replace("Dr. ", "Dr "))[:2])
        for p in pages)
    tips = [{"day": 1, "title": pages[0]["title"], "body": condensed}]
    # Derived rotation: one article per category, round-robin, 14 more days.
    by_category = {}
    for a in articles:
        by_category.setdefault(a["category"], []).append(a)
    rotation = []
    while len(rotation) < 14:
        for cat in sorted(by_category):
            if by_category[cat] and len(rotation) < 14:
                rotation.append(by_category[cat].pop(0))
    for i, a in enumerate(rotation):
        tips.append({
            "day": i + 2,
            "title": a["title"],
            "body": (f"Today's read ({a['readMinutes']} min, {a['category']}): "
                     f"“{a['title']}”. Open it in Library → Read after your "
                     f"session — one idea, applied today, beats ten saved for later."),
        })

    seed = {
        "_meta": {
            "generatedBy": "tools/generate_seed.py from CATALOGUE.md + api-json metadata (paths only, no media/URLs)",
            "derived": "Tips day 2+ derived from article titles; guide readMinutes estimated from catalogue char counts; one knowledge feedback line authored (source was null).",
            "programs": "Exercise dose structured from plan payload pivot repeat/duration/bilateral/hold_at/hold_duration (duration = total across sides); dose string is display copy.",
        },
        "podcasts": podcasts, "articles": articles, "challenges": challenges,
        "knowledge": knowledge, "tips": tips, "programs": programs, "guides": guides,
    }

    # --- Manifest: placeholder base, approx sizes, empty sha256 ----------
    def item(id_, title, path, size_mb=0.0):
        return {"id": id_, "title": title, "path": path,
                "sizeBytes": int(round(size_mb * 1_000_000)), "sha256": ""}

    manifest = {
        "_comment": "PLACEHOLDER replace with Cloudflare base URL",
        "manifestVersion": 1,
        "baseUrl": "https://example.invalid/mens-health/v1/",
        "packs": [
            {"id": "podcasts", "version": 1, "items": [
                item(p["id"], p["title"], p["audioPath"], p["sizeMb"]) for p in podcasts]},
            {"id": "fitness-videos", "version": 1, "items": [
                item(f"fitness-{Path(f).stem}", title, f"fitness-videos/{f}", mb)
                for f, (title, mb) in sorted(fitness_videos.items())]},
            {"id": "covers", "version": 1, "items":
                [item(f"{p['id']}-cover", p["title"], p["coverPath"]) for p in podcasts] +
                [item(f"{a['id']}-cover", a["title"], a["coverPath"]) for a in articles]},
        ],
    }

    out.mkdir(parents=True, exist_ok=True)
    for name, payload in [("content_seed.json", seed), ("manifest.json", manifest)]:
        path = out / name
        path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        print(f"{name}: {path.stat().st_size} bytes")
    print("counts:", {k: len(seed[k]) for k in
                      ("podcasts", "articles", "challenges", "knowledge", "tips", "programs", "guides")},
          "manifest packs:", {p["id"]: len(p["items"]) for p in manifest["packs"]})


if __name__ == "__main__":
    main()
