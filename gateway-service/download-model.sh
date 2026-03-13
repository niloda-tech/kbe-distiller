#!/usr/bin/env bash
# Downloads the all-MiniLM-L6-v2 ONNX model and tokenizer from HuggingFace.
# Run from the gateway-service directory.

set -euo pipefail

MODEL_DIR="src/main/resources/models/all-MiniLM-L6-v2"
mkdir -p "$MODEL_DIR"

echo "Downloading tokenizer.json..."
curl -L -o "$MODEL_DIR/tokenizer.json" \
  "https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/main/tokenizer.json"

echo "Downloading model.onnx (~90 MB)..."
curl -L -o "$MODEL_DIR/model.onnx" \
  "https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/main/onnx/model.onnx"

echo "Done. Model files saved to $MODEL_DIR/"
ls -lh "$MODEL_DIR/"
