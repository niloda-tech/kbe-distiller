#!/bin/bash
# Example: Exercise the embedding-cli with text embedding and scoring
set -e
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

MODEL_PATH="${EMBEDDING_MODEL_PATH:-$ROOT_DIR/gateway-service/src/main/resources/models/all-MiniLM-L6-v2}"

if [ ! -f "$MODEL_PATH/model.onnx" ]; then
    echo "ERROR: ONNX model not found at $MODEL_PATH"
    echo "Either set EMBEDDING_MODEL_PATH or run gateway-service/download-model.sh first."
    exit 1
fi

echo "=== Embedding CLI Examples ==="
echo "Model: $MODEL_PATH"
echo ""

# --- Example 1: Embed a cat description ---
echo "--- Example 1: Embed a cat description (first 10 dims shown) ---"
"$ROOT_DIR/gradlew" -p "$ROOT_DIR" :embedding-cli:run --quiet \
    --args="embed --model-path $MODEL_PATH --text 'a fluffy kitten purring on my lap'" 2>/dev/null \
    | python3 -c "
import json, sys
data = json.load(sys.stdin)
dims = data['embedding'][:10]
print(f'Embedding dims: {len(data[\"embedding\"])}')
print(f'First 10: {[round(d, 4) for d in dims]}')
"
echo ""

# --- Example 2: Score various descriptions against cat references ---
echo "--- Example 2: Score descriptions against cat references ---"

DESCRIPTIONS=(
    "a fluffy kitten purring on my lap"
    "my cat knocked a glass off the table at 3am"
    "a golden retriever fetching a ball in the park"
    "the quarterly earnings report exceeded expectations"
    "She is white with one blue eye and one green eye"
)

for desc in "${DESCRIPTIONS[@]}"; do
    score=$("$ROOT_DIR/gradlew" -p "$ROOT_DIR" :embedding-cli:run --quiet \
        --args="score --model-path $MODEL_PATH --text '$desc'" 2>/dev/null)
    printf "  %-55s -> %s\n" "\"$desc\"" "$score"
done
echo ""

# --- Example 3: Embed text from a file ---
echo "--- Example 3: Embed text from a file ---"
echo "The old barn cat stretched lazily in a patch of sunlight." > /tmp/embed-input.txt
"$ROOT_DIR/gradlew" -p "$ROOT_DIR" :embedding-cli:run --quiet \
    --args="score --model-path $MODEL_PATH --file /tmp/embed-input.txt" 2>/dev/null
echo ""
rm -f /tmp/embed-input.txt

echo "=== Done ==="
