#!/usr/bin/env python3
"""Execute cat identifier tests via Anthropic Messages API and write results compatible with cat_test_analyze.py."""

from __future__ import annotations

import argparse
import json
import os
import re
import time
import urllib.request
import urllib.error
from datetime import datetime
from pathlib import Path

DATA_FILE = Path(__file__).parent / "cat_test_cases.json"
RESULTS_DIR = Path(__file__).parent / "results"
ENV_FILE = Path(__file__).parents[1] / ".env"
API_URL = "https://api.anthropic.com/v1/messages"

DEFAULT_MODEL = "claude-opus-4-6"

SYSTEM_PROMPT = (
    "You are a cat identifier. Given a pet description, determine whether it describes a cat.\n"
    "Respond with ONLY valid JSON, no markdown fences, no extra text:\n"
    '{"is_cat": true/false, "confidence": 0-100}\n'
    "confidence: how sure you are that the description is or is not about a cat (0=no idea, 100=certain)."
)


def load_api_key():
    """Load ANTHROPIC_KEY from .env file or environment."""
    # Check env first
    key = os.environ.get("ANTHROPIC_KEY") or os.environ.get("ANTHROPIC_API_KEY")
    if key:
        return key

    # Fall back to .env file
    if ENV_FILE.exists():
        with open(ENV_FILE) as f:
            for line in f:
                line = line.strip()
                if line.startswith("#") or "=" not in line:
                    continue
                k, v = line.split("=", 1)
                if k.strip() in ("ANTHROPIC_KEY", "ANTHROPIC_API_KEY"):
                    return v.strip().strip("'\"")

    return None


def load_cases(category=None, difficulty=None, exclude_ambiguous=False):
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


def call_claude(description, model, api_key):
    """Call Anthropic Messages API and return (parsed_response, elapsed_ms, error)."""
    payload = json.dumps({
        "model": model,
        "max_tokens": 100,
        "system": SYSTEM_PROMPT,
        "messages": [
            {"role": "user", "content": f"Is this a cat? Description: {description}"}
        ],
    }).encode("utf-8")

    req = urllib.request.Request(
        API_URL,
        data=payload,
        headers={
            "Content-Type": "application/json",
            "x-api-key": api_key,
            "anthropic-version": "2023-06-01",
        },
    )

    start = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            elapsed = (time.perf_counter() - start) * 1000
            body = json.loads(resp.read())

        # Extract text from response
        text = body["content"][0]["text"]

        # Strip markdown fences if model wraps them
        text = re.sub(r"^```(?:json)?\s*", "", text.strip())
        text = re.sub(r"\s*```$", "", text.strip())

        inner = json.loads(text)
        return inner, elapsed, None

    except urllib.error.HTTPError as e:
        elapsed = (time.perf_counter() - start) * 1000
        err_body = e.read().decode("utf-8", errors="replace")[:200]
        return None, elapsed, f"HTTP {e.code}: {err_body}"
    except urllib.error.URLError as e:
        elapsed = (time.perf_counter() - start) * 1000
        return None, elapsed, f"URL error: {e}"
    except json.JSONDecodeError as e:
        elapsed = (time.perf_counter() - start) * 1000
        return None, elapsed, f"JSON parse error: {e}"
    except (TimeoutError, Exception) as e:
        elapsed = (time.perf_counter() - start) * 1000
        return None, elapsed, str(e)


def run(cases, model, api_key):
    cat_count = sum(1 for c in cases if c["expected_is_cat"])
    non_cat_count = len(cases) - cat_count
    print(f"Running {len(cases)} cases ({cat_count} cat, {non_cat_count} non-cat) via Claude API ({model})")

    results = []
    passed = 0
    failed = 0
    errors = 0

    for i, case in enumerate(cases, 1):
        resp, elapsed, err = call_claude(case["description"], model, api_key)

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
            is_cat = resp.get("is_cat")
            confidence = resp.get("confidence", 0)
            result["actual_is_cat"] = is_cat
            result["cat_likelihood"] = confidence if is_cat else (100 - confidence)
            result["scores"] = {"llm_confidence": confidence}
            result["passed"] = is_cat == case["expected_is_cat"]
            if result["passed"]:
                passed += 1
            else:
                failed += 1
        else:
            errors += 1

        results.append(result)

        if i % 10 == 0 or i == len(cases):
            print(f"  ...{i}/{len(cases)}  (pass={passed} fail={failed} err={errors})")

    return results


def save_results(cases_data, results, model):
    RESULTS_DIR.mkdir(exist_ok=True)
    ts = datetime.now().strftime("%Y%m%d_%H%M%S")
    outpath = RESULTS_DIR / f"results_llm_{ts}.json"

    output = {
        "timestamp": datetime.now().isoformat(),
        "method": f"anthropic-api ({model})",
        "total_cases": len(results),
        "targets": cases_data.get("targets", {}),
        "results": results,
    }

    with open(outpath, "w") as f:
        json.dump(output, f, indent=2)
        f.write("\n")

    return outpath


def print_summary(results):
    total = len(results)
    passed = sum(1 for r in results if r["passed"] is True)
    failed = sum(1 for r in results if r["passed"] is False)
    errs = sum(1 for r in results if r["error"])

    cat_results = [r for r in results if r["expected_is_cat"]]
    non_cat_results = [r for r in results if not r["expected_is_cat"]]

    cat_pass = sum(1 for r in cat_results if r["passed"])
    non_cat_pass = sum(1 for r in non_cat_results if r["passed"])

    print()
    print(f"{'='*50}")
    print(f"  LLM SUMMARY")
    print(f"{'='*50}")
    print(f"  Total:    {total}")
    if total:
        print(f"  Passed:   {passed}  ({passed/total*100:.1f}%)")
    print(f"  Failed:   {failed}")
    print(f"  Errors:   {errs}")
    if cat_results:
        print(f"  Cat recall:        {cat_pass}/{len(cat_results)} ({cat_pass/len(cat_results)*100:.1f}%)")
    if non_cat_results:
        print(f"  Non-cat specificity: {non_cat_pass}/{len(non_cat_results)} ({non_cat_pass/len(non_cat_results)*100:.1f}%)")


def main():
    parser = argparse.ArgumentParser(description="Run cat identifier tests via Claude LLM API")
    parser.add_argument("--model", default=DEFAULT_MODEL, help=f"Claude model (default: {DEFAULT_MODEL})")
    parser.add_argument("--category", help="Filter by category")
    parser.add_argument("--difficulty", help="Filter by difficulty (easy/medium/hard)")
    parser.add_argument("--exclude-ambiguous", action="store_true", help="Skip ambiguous cases")
    args = parser.parse_args()

    api_key = load_api_key()
    if not api_key:
        print("Error: ANTHROPIC_KEY not found. Set it in gateway-service/.env or as an environment variable.")
        return

    cases_data, cases = load_cases(args.category, args.difficulty, args.exclude_ambiguous)

    if not cases:
        print("No cases match the given filters.")
        return

    results = run(cases, args.model, api_key)
    outpath = save_results(cases_data, results, args.model)
    print_summary(results)
    print(f"\nResults written to {outpath}")
    print(f"Analyze with: python3 tests/cat_test_analyze.py {outpath}")


if __name__ == "__main__":
    main()
