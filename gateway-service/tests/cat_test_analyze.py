#!/usr/bin/env python3
"""Analyze cat identifier test results with detailed breakdowns."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path


def load_results(path: str) -> dict:
    with open(path) as f:
        return json.load(f)


def calc_metrics(results: list[dict]) -> dict:
    """Calculate classification metrics from results."""
    tp = sum(1 for r in results if r["expected_is_cat"] and r["actual_is_cat"])
    tn = sum(1 for r in results if not r["expected_is_cat"] and not r["actual_is_cat"])
    fp = sum(1 for r in results if not r["expected_is_cat"] and r["actual_is_cat"])
    fn = sum(1 for r in results if r["expected_is_cat"] and not r["actual_is_cat"])
    total = tp + tn + fp + fn

    accuracy = (tp + tn) / total * 100 if total else 0
    recall = tp / (tp + fn) * 100 if (tp + fn) else 0
    specificity = tn / (tn + fp) * 100 if (tn + fp) else 0
    precision = tp / (tp + fp) * 100 if (tp + fp) else 0
    f1 = 2 * precision * recall / (precision + recall) if (precision + recall) else 0

    return {
        "tp": tp, "tn": tn, "fp": fp, "fn": fn,
        "accuracy": accuracy,
        "recall": recall,
        "specificity": specificity,
        "precision": precision,
        "f1": f1,
    }


def print_overall(metrics: dict, targets: dict):
    print(f"{'='*70}")
    print(f"  OVERALL METRICS")
    print(f"{'='*70}")
    print(f"  TP={metrics['tp']}  TN={metrics['tn']}  FP={metrics['fp']}  FN={metrics['fn']}")
    print()

    rows = [
        ("Accuracy", metrics["accuracy"], targets.get("overall")),
        ("Recall (cat detection)", metrics["recall"], targets.get("cat_recall")),
        ("Specificity (non-cat)", metrics["specificity"], targets.get("non_cat_specificity")),
        ("Precision", metrics["precision"], None),
        ("F1 Score", metrics["f1"], None),
    ]

    for label, value, target in rows:
        status = ""
        if target is not None:
            status = "  PASS" if value >= target else "  FAIL"
            target_str = f"  (target: {target}%)"
        else:
            target_str = ""
        print(f"  {label:<25} {value:6.1f}%{target_str}{status}")


def print_category_breakdown(results: list[dict]):
    print(f"\n{'='*70}")
    print(f"  PER-CATEGORY BREAKDOWN")
    print(f"{'='*70}")

    cats = {}
    for r in results:
        cats.setdefault(r["category"], []).append(r)

    # Cat categories first, then non-cat
    cat_cats = {k: v for k, v in cats.items() if v[0]["expected_is_cat"]}
    noncat_cats = {k: v for k, v in cats.items() if not v[0]["expected_is_cat"]}

    if cat_cats:
        print("\n  Cat categories:")
        for cat, items in sorted(cat_cats.items()):
            correct = sum(1 for r in items if r["passed"])
            print(f"    {cat:<20} {correct}/{len(items)}  ({correct/len(items)*100:.0f}%)")

    if noncat_cats:
        print("\n  Non-cat categories:")
        for cat, items in sorted(noncat_cats.items()):
            correct = sum(1 for r in items if r["passed"])
            print(f"    {cat:<20} {correct}/{len(items)}  ({correct/len(items)*100:.0f}%)")


def print_difficulty_breakdown(results: list[dict]):
    print(f"\n{'='*70}")
    print(f"  PER-DIFFICULTY BREAKDOWN")
    print(f"{'='*70}")

    diffs = {}
    for r in results:
        diffs.setdefault(r["difficulty"], []).append(r)

    for diff in ["easy", "medium", "hard"]:
        if diff in diffs:
            items = diffs[diff]
            correct = sum(1 for r in items if r["passed"])
            print(f"  {diff:<10} {correct}/{len(items)}  ({correct/len(items)*100:.0f}%)")


def print_ambiguous_section(results: list[dict]):
    ambiguous = [r for r in results if r.get("ambiguous")]
    if not ambiguous:
        return

    print(f"\n{'='*70}")
    print(f"  AMBIGUOUS CASES ({len(ambiguous)} cases — excluded from strict scoring)")
    print(f"{'='*70}")

    correct = sum(1 for r in ambiguous if r["passed"])
    print(f"  Accuracy: {correct}/{len(ambiguous)} ({correct/len(ambiguous)*100:.0f}%)")

    for r in ambiguous:
        status = "PASS" if r["passed"] else "FAIL"
        lk = r["cat_likelihood"]
        lk_str = f"{lk:5.1f}%" if lk is not None else "  N/A"
        print(f"  [{status}] [{lk_str}] {r['case_id']}: {r['description'][:60]}")


def print_likelihood_distribution(results: list[dict]):
    print(f"\n{'='*70}")
    print(f"  LIKELIHOOD DISTRIBUTION")
    print(f"{'='*70}")

    valid = [r for r in results if r["cat_likelihood"] is not None]
    cat_lk = [r["cat_likelihood"] for r in valid if r["expected_is_cat"]]
    noncat_lk = [r["cat_likelihood"] for r in valid if not r["expected_is_cat"]]

    if cat_lk:
        print(f"  Cat descriptions:     min={min(cat_lk):5.1f}  avg={sum(cat_lk)/len(cat_lk):5.1f}  max={max(cat_lk):5.1f}")
    if noncat_lk:
        print(f"  Non-cat descriptions: min={min(noncat_lk):5.1f}  avg={sum(noncat_lk)/len(noncat_lk):5.1f}  max={max(noncat_lk):5.1f}")


def print_errors(results: list[dict]):
    fn = [r for r in results if r["expected_is_cat"] and r["passed"] is False]
    fp = [r for r in results if not r["expected_is_cat"] and r["passed"] is False]
    conn_errors = [r for r in results if r["error"]]

    if not fn and not fp and not conn_errors:
        return

    print(f"\n{'='*70}")
    print(f"  ERROR DETAILS")
    print(f"{'='*70}")

    if fn:
        print(f"\n  FALSE NEGATIVES ({len(fn)} cats missed):")
        for r in fn:
            scores = r.get("scores") or {}
            lk = r["cat_likelihood"]
            lk_str = f"{lk:5.1f}%" if lk is not None else "  N/A"
            s = f"feline={scores.get('feline_keywords', 0):.0f} behav={scores.get('behavior_score', 0):.0f} phys={scores.get('physical_score', 0):.0f}"
            print(f"    [{lk_str}] {s} | {r['case_id']}: {r['description'][:60]}")

    if fp:
        print(f"\n  FALSE POSITIVES ({len(fp)} non-cats misidentified):")
        for r in fp:
            scores = r.get("scores") or {}
            lk = r["cat_likelihood"]
            lk_str = f"{lk:5.1f}%" if lk is not None else "  N/A"
            s = f"feline={scores.get('feline_keywords', 0):.0f} behav={scores.get('behavior_score', 0):.0f} phys={scores.get('physical_score', 0):.0f}"
            print(f"    [{lk_str}] {s} | {r['case_id']}: {r['description'][:60]}")

    if conn_errors:
        print(f"\n  CONNECTION ERRORS ({len(conn_errors)}):")
        for r in conn_errors:
            print(f"    {r['case_id']}: {r['error']}")


def print_comparison(current: dict, previous: dict):
    print(f"\n{'='*70}")
    print(f"  RUN COMPARISON")
    print(f"{'='*70}")

    cur_results = [r for r in current["results"] if not r.get("ambiguous")]
    prev_results = [r for r in previous["results"] if not r.get("ambiguous")]

    cur_m = calc_metrics(cur_results)
    prev_m = calc_metrics(prev_results)

    print(f"  {'Metric':<25} {'Previous':>10} {'Current':>10} {'Delta':>10}")
    print(f"  {'-'*55}")
    for key in ["accuracy", "recall", "specificity", "precision", "f1"]:
        delta = cur_m[key] - prev_m[key]
        sign = "+" if delta >= 0 else ""
        print(f"  {key:<25} {prev_m[key]:9.1f}% {cur_m[key]:9.1f}% {sign}{delta:9.1f}%")

    # Find newly passing / newly failing
    cur_by_id = {r["case_id"]: r for r in current["results"]}
    prev_by_id = {r["case_id"]: r for r in previous["results"]}

    newly_passing = []
    newly_failing = []
    for cid in cur_by_id:
        if cid in prev_by_id:
            if cur_by_id[cid]["passed"] and not prev_by_id[cid]["passed"]:
                newly_passing.append(cid)
            elif not cur_by_id[cid]["passed"] and prev_by_id[cid]["passed"]:
                newly_failing.append(cid)

    if newly_passing:
        print(f"\n  Newly passing ({len(newly_passing)}): {', '.join(newly_passing)}")
    if newly_failing:
        print(f"\n  Newly failing ({len(newly_failing)}): {', '.join(newly_failing)}")
    if not newly_passing and not newly_failing:
        print(f"\n  No individual case changes.")


def main():
    parser = argparse.ArgumentParser(description="Analyze cat test results")
    parser.add_argument("results_file", help="Path to results JSON file")
    parser.add_argument("--compare", help="Path to previous results JSON for comparison")
    args = parser.parse_args()

    data = load_results(args.results_file)
    results = data["results"]
    targets = data.get("targets", {})

    # Separate ambiguous for strict scoring
    strict_results = [r for r in results if not r.get("ambiguous")]
    valid_results = [r for r in results if r["error"] is None]
    strict_valid = [r for r in strict_results if r["error"] is None]

    print(f"\nResults file: {args.results_file}")
    print(f"Timestamp: {data.get('timestamp', 'unknown')}")
    print(f"Total cases: {len(results)}  (strict: {len(strict_results)}, ambiguous: {len(results) - len(strict_results)})")
    print()

    # Overall metrics (strict — excluding ambiguous)
    metrics = calc_metrics(strict_valid)
    print_overall(metrics, targets)
    print_category_breakdown(valid_results)
    print_difficulty_breakdown(valid_results)
    print_ambiguous_section(valid_results)
    print_likelihood_distribution(valid_results)
    print_errors(valid_results)

    if args.compare:
        prev_data = load_results(args.compare)
        print_comparison(data, prev_data)

    print()


if __name__ == "__main__":
    main()
