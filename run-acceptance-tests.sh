#!/bin/bash
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

SPECS_DIR="$SCRIPT_DIR/specs"
IR_DIR="$SCRIPT_DIR/acceptance-pipeline/ir"
GENERATED_DIR="$SCRIPT_DIR/gateway-service/src/test/kotlin/com/kbedistiller/generated"
PARSER="$SCRIPT_DIR/acceptance-pipeline/parser.main.kts"
GENERATOR="$SCRIPT_DIR/acceptance-pipeline/generator.main.kts"

echo "=== Acceptance Test Pipeline ==="
echo ""

# --- Stage 0: Check prerequisites ---
if ! command -v kotlin &> /dev/null; then
    echo "ERROR: 'kotlin' command not found. Install Kotlin or ensure it is on PATH."
    exit 1
fi

if [ ! -d "$SPECS_DIR" ]; then
    echo "ERROR: Specs directory not found: $SPECS_DIR"
    exit 1
fi

SPEC_FILES=$(find "$SPECS_DIR" -name "*.gwt" -type f 2>/dev/null)
if [ -z "$SPEC_FILES" ]; then
    echo "ERROR: No .gwt spec files found in $SPECS_DIR"
    exit 1
fi

# --- Stage 0.5: Check if regeneration is needed ---
NEEDS_REGEN=false

for spec in $SPEC_FILES; do
    spec_base=$(basename "$spec" .gwt)
    ir_file="$IR_DIR/${spec_base}.ir.json"

    if [ ! -f "$ir_file" ] || [ "$spec" -nt "$ir_file" ]; then
        NEEDS_REGEN=true
        break
    fi
done

# Also check if generated test files exist
if [ ! -d "$GENERATED_DIR" ] || [ -z "$(ls -A "$GENERATED_DIR" 2>/dev/null)" ]; then
    NEEDS_REGEN=true
fi

if [ "$NEEDS_REGEN" = false ] && [ "${FORCE_REGEN:-}" != "true" ]; then
    echo "Specs unchanged since last generation. Skipping parse+generate."
    echo "  (Set FORCE_REGEN=true to force regeneration)"
    echo ""
else
    # --- Stage 1: Parse specs into IR ---
    echo "[1/3] Parsing specs..."
    mkdir -p "$IR_DIR"
    kotlin "$PARSER"
    echo ""

    # --- Stage 2: Generate test files from IR ---
    echo "[2/3] Generating test files..."
    mkdir -p "$GENERATED_DIR"
    # Clean previously generated tests
    rm -f "$GENERATED_DIR"/*.kt
    kotlin "$GENERATOR"
    echo ""
fi

# --- Stage 3: Run generated tests ---
echo "[3/3] Running acceptance tests..."

# Run only the generated acceptance tests via Gradle (root wrapper, qualified task)
"$SCRIPT_DIR/gradlew" :gateway-service:test --tests "com.kbedistiller.generated.*" --info 2>&1 | tail -50

echo ""
echo "=== Acceptance Test Pipeline Complete ==="
