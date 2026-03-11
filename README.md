# kbe-distiller
Knowledge Base Engineering Distiller

A monorepo that uses LLMs to extract engineering judgment into a [Simpful](https://github.com/aresio/simpful) fuzzy inference engine.

## Architecture

```
┌───────────────────────────────────────────────────────┐
│  Client                                               │
│   POST /distill  ──►  gateway-service (Ktor :8080)    │
│                            │                          │
│                            ▼                          │
│                   logic-engine (FastAPI :8000)         │
│                   POST /infer  ──►  Simpful FIS        │
└───────────────────────────────────────────────────────┘
```

| Service | Language / Framework | Port |
|---|---|---|
| `gateway-service` | Kotlin / Ktor | 8080 |
| `logic-engine` | Python / FastAPI + Simpful | 8000 |

## Quick Start

```bash
docker compose up --build
```

### Hello Fuzzy demo

```bash
curl http://localhost:8000/hello-fuzzy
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
├── docker-compose.yml          # Orchestrates both services
├── gateway-service/            # Kotlin (Ktor) orchestrator
│   ├── Dockerfile
│   ├── build.gradle.kts
│   ├── settings.gradle.kts
│   └── src/main/kotlin/com/kbedistiller/
│       └── Application.kt      # POST /distill endpoint
├── logic-engine/               # Python (FastAPI + Simpful)
│   ├── Dockerfile
│   ├── requirements.txt
│   └── main.py                 # POST /infer + GET /hello-fuzzy
└── shared/
    └── fuzzy_rule_set.json     # Canonical JSON Schema for FuzzyRuleSet
```

## Shared Schema

`shared/fuzzy_rule_set.json` defines the `FuzzyRuleSet` contract used by both services.  
Python uses Pydantic models and Kotlin uses `@Serializable` data classes — both generated from the same schema.

## Development

### Python logic engine (local)

```bash
cd logic-engine
pip install -r requirements.txt
uvicorn main:app --reload
```

### Kotlin gateway (local)

```bash
cd gateway-service
./gradlew run
```

