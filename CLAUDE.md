# CLAUDE.md -- Project Context for Claude Code

## Project Overview

KBE-Distiller is a Kotlin/Ktor monorepo. The `gateway-service` exposes a REST API
for fuzzy-logic-based cat identification from text descriptions.

## Build and Test

```bash
cd gateway-service
./gradlew build       # compile + test
./gradlew test        # run all tests
```

- Language: Kotlin (JVM 21)
- Framework: Ktor (Netty)
- Build: Gradle with version catalogs
- Test framework: kotlin.test + JUnit Platform

## Acceptance Tests

Acceptance tests are `.gwt` files in `specs/` in Given/When/Then format.

### Pipeline

1. **Parse:** `kotlin acceptance-pipeline/parser.main.kts`
   Reads `.gwt` files from `specs/`, outputs JSON IR to `acceptance-pipeline/ir/`.

2. **Generate:** `kotlin acceptance-pipeline/generator.main.kts`
   Reads IR from `acceptance-pipeline/ir/`, outputs Kotlin test classes to
   `gateway-service/src/test/kotlin/com/kbedistiller/generated/`.

3. **Run:** `cd gateway-service && ./gradlew test --tests "com.kbedistiller.generated.*"`

Full pipeline: `./run-acceptance-tests.sh`

### Rules

- Never modify a spec `.gwt` file without explicit permission.
- Never modify generated tests -- only delete and regenerate via the pipeline.
- Generated tests and IR files are gitignored -- do not commit them.
- Before a push, run the full acceptance test pipeline.
- On failure, report the spec file name and line number.

## Key Source Locations

- Application entry: `gateway-service/src/main/kotlin/com/kbedistiller/Application.kt`
- Cat identification logic: `gateway-service/src/main/kotlin/com/kbedistiller/services/CatIdentifierService.kt`
- Routes: `gateway-service/src/main/kotlin/com/kbedistiller/routes/CatIdentifyRoutes.kt`
- Models: `gateway-service/src/main/kotlin/com/kbedistiller/models/Models.kt`
- Fuzzy inference: `gateway-service/src/main/kotlin/com/kbedistiller/FuzzyInferenceService.kt`
- Embedding service: `gateway-service/src/main/kotlin/com/kbedistiller/EmbeddingService.kt`
- Existing tests: `gateway-service/src/test/kotlin/com/kbedistiller/`
