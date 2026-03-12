#!/usr/bin/env python3
"""Pre-run audit of cat_test_cases.json — flags quality issues before test execution."""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

DATA_FILE = Path(__file__).parent / "cat_test_cases.json"

# Keywords that strongly indicate cats
CAT_KEYWORDS = {
    "cat", "cats", "kitten", "kittens", "kitty", "feline", "tomcat", "moggy",
    "meow", "meows", "purr", "purrs", "purring", "catnip", "litter box",
    "scratching post", "cat tree",
}

# Cat breed names
CAT_BREEDS = {
    "siamese", "persian", "maine coon", "ragdoll", "bengal", "sphynx",
    "abyssinian", "tortoiseshell", "calico", "tabby", "birman", "burmese",
    "manx", "russian blue", "scottish fold", "british shorthair",
}

# Cat-specific behaviors (not shared with other animals)
CAT_BEHAVIORS = {
    "kneads", "kneading", "biscuits", "slow blink", "headbutt", "headbutts",
    "hisses", "chirps", "chatters", "zoomies at 3am", "knocks.*off",
    "sits on.*keyboard", "pushed.*glass off", "retractable claws",
}

# Keywords that might leak into non-cat descriptions
LEAKY_KEYWORDS = {
    "litter", "fur", "tail", "whiskers", "claws", "purr", "meow",
    "scratching", "groom", "pounce",
}


def load_cases() -> dict:
    with open(DATA_FILE) as f:
        return json.load(f)


def normalize(text: str) -> str:
    return re.sub(r"[^a-z0-9 ]", "", text.lower()).strip()


def has_any(text: str, keywords: set) -> list[str]:
    """Return list of keywords found in text."""
    text_lower = text.lower()
    found = []
    for kw in keywords:
        if re.search(r"\b" + re.escape(kw) + r"\b", text_lower):
            found.append(kw)
    return found


def validate(cases_data: dict) -> list[dict]:
    """Return list of flagged issues."""
    flags = []
    cases = cases_data["cases"]

    # Build normalized text set for duplicate detection
    seen = {}
    for case in cases:
        norm = normalize(case["description"])
        if norm in seen:
            flags.append({
                "case_id": case["id"],
                "description": case["description"],
                "rule": "duplicate",
                "detail": f"Near-duplicate of {seen[norm]}",
                "suggestion": "Remove or differentiate this case",
            })
        else:
            seen[norm] = case["id"]

    for case in cases:
        cid = case["id"]
        desc = case["description"]
        expected_cat = case["expected_is_cat"]
        category = case["category"]
        ambiguous = case.get("ambiguous", False)

        if expected_cat:
            # Rule 1: Cat-labeled case with no species identifiers
            breed_hits = has_any(desc, CAT_BREEDS)
            keyword_hits = has_any(desc, CAT_KEYWORDS)
            behavior_hits = has_any(desc, CAT_BEHAVIORS)

            if not breed_hits and not keyword_hits and not behavior_hits and not ambiguous:
                flags.append({
                    "case_id": cid,
                    "description": desc,
                    "rule": "no_species_identifier",
                    "detail": "No feline keywords, breeds, or cat-specific behaviors found",
                    "suggestion": "Mark as ambiguous: true",
                })

            # Rule 3: Category consistency — direct_mention must have species/breed
            if category == "direct_mention" and not breed_hits and not keyword_hits:
                flags.append({
                    "case_id": cid,
                    "description": desc,
                    "rule": "category_inconsistency",
                    "detail": "direct_mention case has no direct species/breed mention",
                    "suggestion": f"Reclassify to behavior_only or indirect",
                })

            if category == "behavior_only" and (breed_hits or keyword_hits):
                flags.append({
                    "case_id": cid,
                    "description": desc,
                    "rule": "category_inconsistency",
                    "detail": f"behavior_only case has species identifiers: {breed_hits + keyword_hits}",
                    "suggestion": "Reclassify to direct_mention or conversational",
                })

        else:
            # Rule 2: Non-cat case with cat keyword leakage
            leaky = has_any(desc, LEAKY_KEYWORDS)
            if leaky:
                flags.append({
                    "case_id": cid,
                    "description": desc,
                    "rule": "keyword_leakage",
                    "detail": f"Non-cat case contains cat-associated keywords: {leaky}",
                    "suggestion": f"Set difficulty to medium or hard; verify label",
                })

    return flags


def apply_fixes(cases_data: dict, flags: list[dict]) -> int:
    """Auto-mark flagged cases as ambiguous. Returns count of fixes."""
    fix_ids = {f["case_id"] for f in flags if f["rule"] == "no_species_identifier"}
    fixed = 0
    for case in cases_data["cases"]:
        if case["id"] in fix_ids and not case.get("ambiguous"):
            case["ambiguous"] = True
            fixed += 1
    if fixed:
        with open(DATA_FILE, "w") as f:
            json.dump(cases_data, f, indent=2)
            f.write("\n")
    return fixed


def print_report(flags: list[dict]):
    if not flags:
        print("All cases passed validation. No issues found.")
        return

    by_rule = {}
    for f in flags:
        by_rule.setdefault(f["rule"], []).append(f)

    print(f"{'='*70}")
    print(f"  VALIDATION REPORT — {len(flags)} issue(s) found")
    print(f"{'='*70}")

    for rule, items in by_rule.items():
        print(f"\n--- {rule.upper()} ({len(items)} cases) ---")
        for item in items:
            print(f"  {item['case_id']}: {item['description'][:70]}")
            print(f"    Detail: {item['detail']}")
            print(f"    Suggestion: {item['suggestion']}")


def main():
    parser = argparse.ArgumentParser(description="Validate cat test cases")
    parser.add_argument("--fix", action="store_true", help="Auto-mark flagged cases as ambiguous")
    parser.add_argument("--strict", action="store_true", help="Exit code 1 if any unfixed flags")
    args = parser.parse_args()

    cases_data = load_cases()
    flags = validate(cases_data)
    print_report(flags)

    if args.fix:
        fixed = apply_fixes(cases_data, flags)
        print(f"\nApplied {fixed} fix(es) — marked as ambiguous in {DATA_FILE.name}")

    if args.strict and flags:
        no_species = [f for f in flags if f["rule"] == "no_species_identifier"]
        if no_species:
            print(f"\nSTRICT MODE: {len(no_species)} unresolved no_species_identifier flags — exiting with code 1")
            sys.exit(1)

    print("\nDone.")


if __name__ == "__main__":
    main()
