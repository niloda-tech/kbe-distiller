#!/bin/bash
# Example: Exercise the fuzzy-cli with a temperature-to-fan-speed rule set
set -e
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

echo "=== Fuzzy CLI Examples ==="
echo ""

# --- Example 1: Simple temperature -> fan speed ---
echo "--- Example 1: Temperature 70°F -> Fan Speed ---"
cat > /tmp/fuzzy-temp.json << 'EOF'
{
  "linguistic_variables": [
    {
      "name": "temperature", "min_val": 0.0, "max_val": 100.0,
      "terms": [
        { "name": "cold",  "type": "triangular", "params": [0, 0, 40] },
        { "name": "warm",  "type": "triangular", "params": [20, 50, 80] },
        { "name": "hot",   "type": "triangular", "params": [60, 100, 100] }
      ]
    },
    {
      "name": "fan_speed", "min_val": 0.0, "max_val": 100.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 40] },
        { "name": "medium", "type": "triangular", "params": [20, 50, 80] },
        { "name": "high",   "type": "triangular", "params": [60, 100, 100] }
      ]
    }
  ],
  "rules": [
    "IF temperature IS cold THEN fan_speed IS low",
    "IF temperature IS warm THEN fan_speed IS medium",
    "IF temperature IS hot  THEN fan_speed IS high"
  ],
  "inputs": { "temperature": 70.0 }
}
EOF
"$ROOT_DIR/gradlew" -p "$ROOT_DIR" :fuzzy-cli:run --quiet --args="--file /tmp/fuzzy-temp.json" 2>/dev/null
echo ""

# --- Example 2: Cat identification scores ---
echo "--- Example 2: Cat Identification (strong cat signals) ---"
cat > /tmp/fuzzy-cat.json << 'EOF'
{
  "linguistic_variables": [
    {
      "name": "feline_keywords", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 4, 7] },
        { "name": "high",   "type": "triangular", "params": [5, 10, 10] }
      ]
    },
    {
      "name": "behavior_score", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 4, 7] },
        { "name": "high",   "type": "triangular", "params": [5, 10, 10] }
      ]
    },
    {
      "name": "physical_score", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 4, 7] },
        { "name": "high",   "type": "triangular", "params": [5, 10, 10] }
      ]
    },
    {
      "name": "anti_cat_score", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 3, 5] },
        { "name": "high",   "type": "triangular", "params": [3, 10, 10] }
      ]
    },
    {
      "name": "cat_likelihood", "min_val": 0.0, "max_val": 100.0,
      "terms": [
        { "name": "unlikely", "type": "triangular", "params": [0, 0, 30] },
        { "name": "possible", "type": "triangular", "params": [15, 50, 85] },
        { "name": "likely",   "type": "triangular", "params": [55, 100, 100] }
      ]
    }
  ],
  "rules": [
    "IF feline_keywords IS high AND anti_cat_score IS low THEN cat_likelihood IS likely",
    "IF feline_keywords IS medium AND behavior_score IS high AND anti_cat_score IS low THEN cat_likelihood IS likely",
    "IF behavior_score IS high AND physical_score IS high AND anti_cat_score IS low THEN cat_likelihood IS likely",
    "IF feline_keywords IS medium AND anti_cat_score IS low THEN cat_likelihood IS possible",
    "IF anti_cat_score IS high THEN cat_likelihood IS unlikely",
    "IF feline_keywords IS low AND behavior_score IS low AND physical_score IS low THEN cat_likelihood IS unlikely"
  ],
  "inputs": {
    "feline_keywords": 10.0,
    "behavior_score": 6.0,
    "physical_score": 4.0,
    "anti_cat_score": 0.0
  }
}
EOF
"$ROOT_DIR/gradlew" -p "$ROOT_DIR" :fuzzy-cli:run --quiet --args="--file /tmp/fuzzy-cat.json" 2>/dev/null
echo ""

# --- Example 3: Anti-cat suppression ---
echo "--- Example 3: Cat Identification (dog signals suppress) ---"
cat > /tmp/fuzzy-anticat.json << 'EOF'
{
  "linguistic_variables": [
    {
      "name": "feline_keywords", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 4, 7] },
        { "name": "high",   "type": "triangular", "params": [5, 10, 10] }
      ]
    },
    {
      "name": "behavior_score", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 4, 7] },
        { "name": "high",   "type": "triangular", "params": [5, 10, 10] }
      ]
    },
    {
      "name": "physical_score", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 4, 7] },
        { "name": "high",   "type": "triangular", "params": [5, 10, 10] }
      ]
    },
    {
      "name": "anti_cat_score", "min_val": 0.0, "max_val": 10.0,
      "terms": [
        { "name": "low",    "type": "triangular", "params": [0, 0, 2] },
        { "name": "medium", "type": "triangular", "params": [1, 3, 5] },
        { "name": "high",   "type": "triangular", "params": [3, 10, 10] }
      ]
    },
    {
      "name": "cat_likelihood", "min_val": 0.0, "max_val": 100.0,
      "terms": [
        { "name": "unlikely", "type": "triangular", "params": [0, 0, 30] },
        { "name": "possible", "type": "triangular", "params": [15, 50, 85] },
        { "name": "likely",   "type": "triangular", "params": [55, 100, 100] }
      ]
    }
  ],
  "rules": [
    "IF feline_keywords IS high AND anti_cat_score IS low THEN cat_likelihood IS likely",
    "IF feline_keywords IS medium AND anti_cat_score IS low THEN cat_likelihood IS possible",
    "IF anti_cat_score IS high THEN cat_likelihood IS unlikely",
    "IF anti_cat_score IS medium AND feline_keywords IS low THEN cat_likelihood IS unlikely",
    "IF feline_keywords IS low AND behavior_score IS low AND physical_score IS low THEN cat_likelihood IS unlikely"
  ],
  "inputs": {
    "feline_keywords": 5.0,
    "behavior_score": 5.0,
    "physical_score": 5.0,
    "anti_cat_score": 10.0
  }
}
EOF
"$ROOT_DIR/gradlew" -p "$ROOT_DIR" :fuzzy-cli:run --quiet --args="--file /tmp/fuzzy-anticat.json" 2>/dev/null
echo ""

# Cleanup
rm -f /tmp/fuzzy-temp.json /tmp/fuzzy-cat.json /tmp/fuzzy-anticat.json
echo "=== Done ==="
