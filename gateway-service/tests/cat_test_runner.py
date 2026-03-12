#!/usr/bin/env python3
"""Execute cat identifier tests and write structured results."""

from __future__ import annotations

import argparse
import json
import time
import urllib.request
import urllib.error
from datetime import datetime
from pathlib import Path
from typing import Optional

DATA_FILE = Path(__file__).parent / "cat_test_cases.json"
RESULTS_DIR = Path(__file__).parent / "results"
DEFAULT_URL = "http://localhost:8080/identify-cat"


def load_cases(
    category: str | None = None,
    difficulty: str | None = None,
    exclude_ambiguous: bool = False,
) -> tuple[dict, list[dict]]:
    with open(DATA_FILE) as f:
        data = json.load(f)
    cases = data["cases"]

    if category:
        cases = [c for c in cases if c["category"] == category]
    if difficulty:
        cases = [c for c in cases if c["difficulty"] == difficulty]
    if exclude_ambiguous:
        cases = [c for c in cases if not c.get("ambiguous")]

    return data, cases


def call_endpoint(url: str, description: str) -> tuple[dict | None, float, str | None]:
    """Returns (response_dict, response_time_ms, error_string)."""
    payload = json.dumps({"description": description}).encode("utf-8")
    req = urllib.request.Request(url, data=payload, headers={"Content-Type": "application/json"})
    start = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            elapsed = (time.perf_counter() - start) * 1000
            body = json.loads(resp.read())
            return body, elapsed, None
    except (urllib.error.URLError, urllib.error.HTTPError, TimeoutError, json.JSONDecodeError) as e:
        elapsed = (time.perf_counter() - start) * 1000
        return None, elapsed, str(e)


def run(url: str, cases: list[dict]) -> list[dict]:
    cat_count = sum(1 for c in cases if c["expected_is_cat"])
    non_cat_count = len(cases) - cat_count
    print(f"Running {len(cases)} cases ({cat_count} cat, {non_cat_count} non-cat)")

    results = []
    passed = 0
    failed = 0
    errors = 0

    for i, case in enumerate(cases, 1):
        resp, elapsed, err = call_endpoint(url, case["description"])

        result = {
            "case_id": case["id"],
            "description": case["description"],
            "expected_is_cat": case["expected_is_cat"],
            "category": case["category"],
            "difficulty": case["difficulty"],
            "ambiguous": case.get("ambiguous", False),
            "actual_is_cat": None,
            "cat_likelihood": None,
            "scores": None,
            "passed": None,
            "response_time_ms": round(elapsed, 1),
            "error": err,
        }

        if resp:
            result["actual_is_cat"] = resp.get("is_cat")
            result["cat_likelihood"] = resp.get("cat_likelihood")
            result["scores"] = resp.get("scores")
            result["passed"] = resp.get("is_cat") == case["expected_is_cat"]
            if result["passed"]:
                passed += 1
            else:
                failed += 1
        else:
            errors += 1

        results.append(result)

        if i % 25 == 0 or i == len(cases):
            print(f"  ...{i}/{len(cases)}  (pass={passed} fail={failed} err={errors})")

    return results


def save_results(cases_data: dict, cases: list[dict], results: list[dict], url: str) -> Path:
    RESULTS_DIR.mkdir(exist_ok=True)
    ts = datetime.now().strftime("%Y%m%d_%H%M%S")
    outpath = RESULTS_DIR / f"results_{ts}.json"

    output = {
        "timestamp": datetime.now().isoformat(),
        "url": url,
        "total_cases": len(results),
        "targets": cases_data.get("targets", {}),
        "results": results,
    }

    with open(outpath, "w") as f:
        json.dump(output, f, indent=2)
        f.write("\n")

    return outpath


def print_summary(results: list[dict]):
    total = len(results)
    passed = sum(1 for r in results if r["passed"] is True)
    failed = sum(1 for r in results if r["passed"] is False)
    errors = sum(1 for r in results if r["error"])

    cat_results = [r for r in results if r["expected_is_cat"]]
    non_cat_results = [r for r in results if not r["expected_is_cat"]]

    cat_pass = sum(1 for r in cat_results if r["passed"])
    non_cat_pass = sum(1 for r in non_cat_results if r["passed"])

    print()
    print(f"{'='*50}")
    print(f"  SUMMARY")
    print(f"{'='*50}")
    print(f"  Total:    {total}")
    print(f"  Passed:   {passed}  ({passed/total*100:.1f}%)" if total else "")
    print(f"  Failed:   {failed}")
    print(f"  Errors:   {errors}")
    if cat_results:
        print(f"  Cat recall:        {cat_pass}/{len(cat_results)} ({cat_pass/len(cat_results)*100:.1f}%)")
    if non_cat_results:
        print(f"  Non-cat specificity: {non_cat_pass}/{len(non_cat_results)} ({non_cat_pass/len(non_cat_results)*100:.1f}%)")


def main():
    parser = argparse.ArgumentParser(description="Run cat identifier tests")
    parser.add_argument("--url", default=DEFAULT_URL, help="Endpoint URL")
    parser.add_argument("--category", help="Filter by category")
    parser.add_argument("--difficulty", help="Filter by difficulty (easy/medium/hard)")
    parser.add_argument("--exclude-ambiguous", action="store_true", help="Skip ambiguous cases")
    args = parser.parse_args()

    cases_data, cases = load_cases(args.category, args.difficulty, args.exclude_ambiguous)

    if not cases:
        print("No cases match the given filters.")
        return

    results = run(args.url, cases)
    outpath = save_results(cases_data, cases, results, args.url)
    print_summary(results)
    print(f"\nResults written to {outpath}")


if __name__ == "__main__":
    main()
