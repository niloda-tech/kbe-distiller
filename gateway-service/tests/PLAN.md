# Plan: Formalized Cat Identifier Testing Process

## Context
The current test (`test_cat_endpoint.py`) has 200 descriptions hardcoded in a single file with no separation between data, execution, and analysis. Some test cases are arguably mislabeled — descriptions like "He stares at the wall for no apparent reason" are labeled as cat but could describe any pet. We need a structured process that validates test quality before measuring model accuracy.

## New File Structure

```
gateway-service/
  tests/
    cat_test_cases.json       # Test data with metadata per case
    cat_test_validate.py      # Step 1: Audit labels before running
    cat_test_runner.py        # Step 2: Execute tests, write results
    cat_test_analyze.py       # Step 3: Report on results
    results/                  # Timestamped output JSONs (gitignored)
```

Old files (`test_cat_endpoint.py`, `test_cat_endpoint.sh`) stay for reference.

---

## 1. `cat_test_cases.json` — Structured Test Data

Each of the 200 existing cases gets migrated with metadata:

```json
{
  "version": "1.0",
  "targets": { "cat_recall": 70, "non_cat_specificity": 90, "overall": 80 },
  "cases": [
    {
      "id": "cat_001",
      "description": "My cat loves to sleep on the windowsill all day",
      "expected_is_cat": true,
      "category": "direct_mention",
      "difficulty": "easy",
      "ambiguous": false,
      "notes": "Explicitly says 'cat'"
    }
  ]
}
```

**Cat categories**: `direct_mention` (20), `behavior_only` (20), `physical_only` (10), `conversational` (20), `indirect` (30)
**Non-cat categories**: `dog` (25), `fish` (10), `bird` (10), `rabbit` (10), `rodent` (10), `reptile` (10), `farm_animal` (10), `exotic` (15)
**Difficulty**: `easy` (explicit species/breed), `medium` (behavioral/physical signals), `hard` (cultural stereotypes, no keywords)

### Label re-examination during migration

Review every case and mark `"ambiguous": true` for descriptions that don't contain species-identifying language and could plausibly describe other animals. Candidates from the current cat list:

- "He stares at the wall for no apparent reason" — any pet
- "He scratches at the door when he wants to go outside" — dogs do this
- "She brings me dead birds as presents" — dogs also do this
- "He is curious about everything and investigates every box" — ferrets, dogs
- "She turns her nose up at expensive food but loves the cheap stuff" — any pet
- "He rolls onto his back but it is a trap if you try to pet his belly" — dogs do this
- "She only drinks water from the faucet not her bowl" — some dogs
- "He has claimed the sunny spot on the carpet as his territory" — any pet
- "She sleeps curled up in a perfect circle on my pillow" — dogs, rabbits
- "He weighs fifteen pounds and the vet says he needs to go on a diet" — any pet
- "She is white with one blue eye and one green eye" — dogs, rabbits
- "He acts like he owns the place and we are just his servants" — borderline (very cat-stereotypical phrasing)

Also review non-cat cases for keyword leakage (e.g., "litter" in rabbit descriptions → `medium` difficulty).

---

## 2. `cat_test_validate.py` — Pre-Run Audit

Loads `cat_test_cases.json` and flags quality issues. Runs before the test runner.

**Validation rules:**
1. **No species identifiers** — cat-labeled case has no feline/breed/cat-behavior keywords → flag as potentially ambiguous
2. **Keyword leakage** — non-cat case contains cat keywords (litter, fur, tail, etc.) → flag as tricky
3. **Category consistency** — `direct_mention` cases must contain a direct species/breed mention; `behavior_only` cases should not
4. **Duplicate detection** — normalized text comparison for near-duplicates

**CLI:**
```bash
python3 cat_test_validate.py                 # Report only
python3 cat_test_validate.py --fix           # Auto-mark flagged cases as ambiguous
python3 cat_test_validate.py --strict        # Exit code 1 if any unfixed flags (for CI)
```

**Output:** Human-readable report listing each flagged case with reason and suggestion.

---

## 3. `cat_test_runner.py` — Test Execution

**CLI:**
```bash
python3 cat_test_runner.py                           # Run all 200
python3 cat_test_runner.py --category indirect        # Filter by category
python3 cat_test_runner.py --difficulty hard           # Filter by difficulty
python3 cat_test_runner.py --exclude-ambiguous         # Skip ambiguous cases
python3 cat_test_runner.py --url http://host:port/identify-cat
```

**Execution flow:**
1. Load and filter cases from JSON
2. Print "Running N cases (X cat, Y non-cat)"
3. Call endpoint for each case, measure response time
4. Handle connection errors gracefully (record error, don't crash)
5. Write structured results to `tests/results/results_YYYYMMDD_HHMMSS.json`
6. Print brief pass/fail summary to stdout

**Output JSON includes** per case: `case_id`, `description`, `expected_is_cat`, `actual_is_cat`, `cat_likelihood`, `scores`, `passed`, `response_time_ms`, `error`

---

## 4. `cat_test_analyze.py` — Results Analysis

**CLI:**
```bash
python3 cat_test_analyze.py results/results_20260311.json
python3 cat_test_analyze.py results/results_20260311.json --compare results/results_20260310.json
```

**Report sections:**
- **Overall metrics**: accuracy, recall, specificity, precision, F1 — each with target and PASS/FAIL
- **Per-category breakdown**: accuracy per cat category and per non-cat animal type
- **Per-difficulty breakdown**: easy/medium/hard accuracy
- **Ambiguous cases**: separate section showing their performance (excluded from strict scoring)
- **Likelihood distribution**: min/avg/max for cat vs non-cat
- **Error details**: false negatives and false positives with scores
- **Run comparison** (optional): delta per metric, newly passing/failing case IDs

---

## 5. Update `.gitignore`

Add `gateway-service/tests/results/` to prevent committing result files.

---

## Verification
1. `python3 tests/cat_test_validate.py` — should flag ~10-15 ambiguous cases
2. `python3 tests/cat_test_runner.py` — should produce a results JSON in `tests/results/`
3. `python3 tests/cat_test_analyze.py tests/results/<latest>.json` — should show passing targets
4. `python3 tests/cat_test_runner.py --exclude-ambiguous` then analyze — accuracy should improve when ambiguous cases are excluded
