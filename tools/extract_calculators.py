#!/usr/bin/env python3
"""Extract the English calculator bundle from the decompiled Kegel Men 1.7.0
Hermes pseudo-JS and regenerate app/src/main/assets/calculators.json.

Provenance (verified 2026-12-23): the original app embeds one literal data
bundle per language (11 languages, schema_version 1, count 9). In
hermes-dec/kegel-pseudo.js the bundle index module is 4138
(getCalculators/getCalculatorBySlug, lines ~1514026-1514200) and the English
bundle is module 4141, function body at lines ~1516923-1518270, opening with
{'schema_version': 1, ..., 'language': 'en'}. The bundle is pure data:
register assignments (rN = <literal> / new Array(n), rN[key] = rM).

This script locates that module by its 'language': 'en' header (not by line
number), whitelists every statement shape, evaluates only those data
statements with node, then curates the result into our seed schema:
specs/questions/options/scores/tiers/disclaimers/sources are kept; the
original's content_sections, faqs, cta (quiz.kege... marketing link),
medical_reviewer and timestamps are dropped. Wording is otherwise verbatim
from the bundle — clinical instruments (IIEF-5, PEDT, IPSS) must stay exact;
any copy adaptation belongs in a reviewed edit of calculators.json, not here.

Usage:
  python3 tools/extract_calculators.py [--pseudo PATH] [--out FILE]
                                       [--raw-out FILE]
Defaults: pseudo = ~/workspace/decompiled/kegel-men-1.7.0/hermes-dec/kegel-pseudo.js
          out    = app/src/main/assets/calculators.json (relative to repo root)
Requires: node on PATH (used only to evaluate whitelisted data literals).
"""
import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

# One data statement per line in the pseudo-JS. Anything else aborts.
STATEMENT = re.compile(
    r"^\s*r\d+(?:\[(?:'[^']*'|\d+)\])?\s*=\s*"
    r'(?:\{.*\}|\[.*\]|\'.*\'|".*"|new Array\(\d+\)|r\d+|null|true|false|-?\d+(?:\.\d+)?);$'
)
# Final export plumbing lines we drop before evaluation.
DROP = re.compile(r"^\s*(?:r0 = a4;|r0\['exports'\] = r1;|r0 = undefined;|return r0;)\s*$")


def find_english_module(lines):
    """Return (start, end) line indices of the 'language': 'en' bundle body."""
    header = None
    for i, line in enumerate(lines):
        if "'schema_version': 1" in line and "'language': 'en'" in line:
            header = i
            break
    if header is None:
        sys.exit("English calculator bundle header not found")
    # Body starts at the function line just above the header, ends at the
    # 'return r0;' that closes it.
    start = header
    while "function(a0, a1, a2, a3, a4, a5, a6)" not in lines[start]:
        start -= 1
    end = header
    while lines[end].strip() != "return r0;":
        end += 1
    return start, end


def evaluate(lines, start, end):
    body = []
    for i in range(start + 1, end + 1):
        line = lines[i].rstrip("\n")
        if DROP.match(line):
            continue
        if not STATEMENT.match(line):
            sys.exit(f"refusing non-data statement at line {i + 1}: {line[:160]}")
        body.append(line)
    js = (
        "let r0,r1,r2,r3,r4,r5,r6,r7,r8,r9,r10,r11,r12,r13,r14,r15,r16,r17,r18,r19,r20;\n"
        + "\n".join(body)
        + "\nprocess.stdout.write(JSON.stringify(r1));\n"
    )
    proc = subprocess.run(["node", "-e", js], capture_output=True, text=True)
    if proc.returncode != 0:
        sys.exit(f"node evaluation failed: {proc.stderr[:2000]}")
    return json.loads(proc.stdout)


def curate(bundle):
    calculators = []
    for calc in bundle["calculators"]:
        calculators.append({
            "slug": calc["slug"],
            "name": calc["name"],
            "badge": calc.get("hero_badge", ""),
            "oneLineDescription": calc.get("one_line_description", ""),
            "longDescription": calc.get("long_description", ""),
            # Source URLs dropped (offline app, seed convention); title+author
            # keep the citation identifiable.
            "sources": [
                {"title": s.get("title", ""), "author": s.get("author", "")}
                for s in calc.get("sources") or []
            ],
            "spec": calc["spec"],
        })
    return {
        "schemaVersion": bundle["schema_version"],
        "language": bundle["language"],
        "count": len(calculators),
        # CALC_DISCLAIMER, English i18n table (pseudo.js line 256734), shown
        # on the original's list + detail screens.
        "disclaimer": "These are self-assessments, not a medical diagnosis. "
                      "Talk to a doctor about symptoms that persist.",
        "engine": bundle["engine"],
        "calculators": calculators,
    }


def main():
    repo = Path(__file__).resolve().parent.parent
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--pseudo", default=str(
        Path.home() / "workspace/decompiled/kegel-men-1.7.0/hermes-dec/kegel-pseudo.js"))
    ap.add_argument("--out", default=str(repo / "app/src/main/assets/calculators.json"))
    ap.add_argument("--raw-out", help="also write the full uncurated bundle here")
    args = ap.parse_args()

    with open(args.pseudo, encoding="utf-8", errors="replace") as f:
        lines = f.readlines()
    start, end = find_english_module(lines)
    print(f"English bundle: pseudo.js lines {start + 1}-{end + 1} (module 4141)")
    bundle = evaluate(lines, start, end)
    assert bundle["language"] == "en" and bundle["count"] == 9, bundle.keys()
    if args.raw_out:
        Path(args.raw_out).write_text(json.dumps(bundle, indent=2, ensure_ascii=False))
    seed = curate(bundle)
    Path(args.out).write_text(json.dumps(seed, indent=2, ensure_ascii=False) + "\n")
    for c in seed["calculators"]:
        spec = c["spec"]
        n = len(spec["inputs"]) if "inputs" in spec else 2
        print(f"  {c['slug']}: model={spec['model']} inputs={n} "
              f"clampMax={spec.get('clampMax')}")
    print(f"wrote {args.out}")


if __name__ == "__main__":
    main()
