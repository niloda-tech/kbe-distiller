# kbe-distiller
Knowledge Base Engineering Distiller

An experiment in expressing engineering judgment as fuzzy rules, using [JFuzzyLogic](https://jfuzzylogic.sourceforge.net/) and text embeddings.

**Today:** a fuzzy inference service you give rule sets to, plus a demo that scores whether a description is of a cat, using hand-weighted keywords and embedding similarity.

**Goal, not yet built:** using an LLM to distill those rule sets from engineering knowledge.

## Architecture

A single Kotlin (Ktor) service. Fuzzy inference (JFuzzyLogic) and text embeddings (all-MiniLM-L6-v2 on ONNX Runtime) run in-process.

| Endpoint | Purpose |
|---|---|
| `GET /health` | Health check |
| `POST /distill` | Run a fuzzy rule set against inputs |
| `POST /identify-cat` | Demo: score how likely a description is of a cat |

## Quick Start

Requires JDK 21.

```bash
(cd gateway-service && ./download-model.sh)   # ~90 MB, needed for embedding scoring and tests
./gradlew :gateway-service:run                # serves on http://localhost:8080
```

### Identify a cat

```bash
curl -X POST http://localhost:8080/identify-cat \
  -H "Content-Type: application/json" \
  -d '{"description": "a fluffy orange tabby kitten that purrs and kneads on my lap"}'
```

### Full inference via the gateway

```bash
curl -X POST http://localhost:8080/distill \
  -H "Content-Type: application/json" \
  -d @- <<'EOF'
{
  "linguistic_variables": [
    {
      "name": "temperature",
      "min_val": 0,
      "max_val": 100,
      "terms": [
        {"name": "cold", "type": "triangular", "params": [0, 0, 50]},
        {"name": "warm", "type": "triangular", "params": [0, 50, 100]},
        {"name": "hot",  "type": "triangular", "params": [50, 100, 100]}
      ]
    },
    {
      "name": "fan_speed",
      "min_val": 0,
      "max_val": 100,
      "terms": [
        {"name": "slow",   "type": "triangular", "params": [0, 0, 50]},
        {"name": "medium", "type": "triangular", "params": [0, 50, 100]},
        {"name": "fast",   "type": "triangular", "params": [50, 100, 100]}
      ]
    }
  ],
  "rules": [
    "IF (temperature IS cold) THEN (fan_speed IS slow)",
    "IF (temperature IS warm) THEN (fan_speed IS medium)",
    "IF (temperature IS hot)  THEN (fan_speed IS fast)"
  ],
  "inputs": {"temperature": 70}
}
EOF
```

## Project Structure

```
.
├── core/              # Fuzzy inference, embeddings, models
├── gateway-service/   # Ktor server
├── fuzzy-cli/         # Command-line fuzzy inference
├── embedding-cli/     # Command-line embeddings
├── examples/          # CLI example scripts
├── specs/             # Given/When/Then acceptance specs
└── shared/            # JSON Schema for FuzzyRuleSet
```

## Tests

```bash
./gradlew :core:test   # run download-model.sh first
```

## Docker

`docker-compose.yml` and `gateway-service/Dockerfile` predate the split into modules and do not currently build.

## License

[Apache 2.0](LICENSE)
