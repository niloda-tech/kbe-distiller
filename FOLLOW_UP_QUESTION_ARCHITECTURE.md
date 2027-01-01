> Design note. "logic-engine" refers to the former Python service; inference now runs inside the gateway.

# Follow-Up Question Architecture

An extension to the KBE-Distiller fuzzy classification pipeline that resolves uncertain classifications through targeted follow-up questions rather than forcing a binary decision on ambiguous input.

## Overview

The current pipeline is single-pass: user input enters, the fuzzy engine scores and classifies, and a result is returned. When the engine is confident, this works well. When it is not — scores clustered near the decision threshold, multiple dimensions ambiguous — the system guesses rather than asking for clarification.

This document describes a multi-turn loop that replaces guessing with targeted questioning.

```
user input
    |
    v
+-------------------+
| Score & Classify   |  gateway-service scores input, logic-engine defuzzifies
+-------------------+
    |
    +--> confident? --YES--> needs confirmation? --NO--> return classification
    |                                |
    |                               YES (thin evidence or single-token reliance)
    |                                |
    NO (uncertain)                   v
    |                        +---------------+
    v                        | Confirm       |  "this looks like [X] because [Y]. right?"
+-------------------+        +---------------+
| Inspect Ambiguity  |              |
+-------------------+        user confirms? --YES--> return confirmed classification
    |                               |
    v                              NO (user corrects)
+-------------------+               |
| Select Question    |              v
+-------------------+        apply correction as new evidence,
    |                        decay prior turn's evidence,
    v                        re-enter loop
+-------------------+               |
| Ask User           | <-----------+
+-------------------+
    |
    v
+-------------------+
| Rescore            |  incorporate new evidence, re-run fuzzy engine
+-------------------+
    |
    +--> confident? --YES--> needs confirmation? ---> (see above)
    |
    NO (and turns < max)
    |
    +--> loop back to Inspect Ambiguity
    |
    (turns >= max)
    |
    v
return best-effort classification with uncertainty flag
```

## Pipeline Stages

### 1. Score & Classify (existing)

The current single-pass pipeline runs unchanged as the first step:

- `scoreDescription(text)` produces a score map across all dimensions (target keywords, behavioral signals, physical signals, anti-target signals).
- `buildRuleSet(scores)` constructs a `FuzzyRuleSet` with linguistic variables and rules.
- The logic-engine defuzzifies and returns a numeric likelihood.

No changes are needed to the scoring or inference logic. The extension operates on top of the existing output.

### 2. Confidence Gating

After the first pass, evaluate whether the result is confident enough to return immediately.

**Confidence criteria:**
- The defuzzified likelihood is well above or well below the decision threshold (e.g., > 60 or < 20 on a 0–100 scale).
- No single scoring dimension dominates while others are near zero (lopsided evidence).
- The anti-signal dimension is either clearly low or clearly high — not in the ambiguous middle.

**Uncertain zone:**
- Likelihood between the low-confidence and high-confidence boundaries (e.g., 20–60).
- One or more dimensions scored in the "medium" membership range without corroborating evidence on other dimensions.

If confident, return the classification. If uncertain, proceed to ambiguity inspection.

### 3. Ambiguity Inspection

Determine *why* the engine is uncertain by inspecting the per-dimension scores and their fuzzy memberships.

**Dimension analysis:**
- For each scoring dimension, compute membership in each linguistic term (low, medium, high).
- Flag dimensions where membership is split across terms (e.g., 0.4 medium and 0.3 high) — these are the ambiguous dimensions.

**Confusable pair identification:**
- If anti-signal scored medium, the input may belong to a competing subject. Identify which competing-subject tokens matched.
- If target-signal scored medium with low anti-signal, the input may be the target subject described indirectly. Identify which target evidence is present and which is missing.
- If all dimensions scored low, the input lacks sufficient signal for any classification.

The output of this stage is a set of **active confusable pairs**: pairs of subjects (target vs. specific competitor, or target vs. unknown) where the engine cannot distinguish between them given current evidence.

### 4. Question Selection

For each active confusable pair, look up a **discriminating question** — one whose answer would maximally shift the fuzzy scores toward one subject or the other.

**Question bank structure:**
```
ConfusablePair:
    subject_a: String           // e.g., target subject
    subject_b: String           // e.g., competing subject or "unknown"
    questions: List<Question>

Question:
    text: String                // the question to ask the user
    dimension: String           // which scoring dimension this resolves
    value_if_yes: Double        // score boost if the user confirms
    value_if_no: Double         // score boost (possibly negative) if the user denies
    priority: Double            // expected information gain
```

**Selection criteria:**
- Prioritize questions that resolve the most ambiguous dimension.
- Prefer questions about the highest-weight dimension first (target keywords > behavioral > physical).
- Avoid redundant questions — if a dimension is already confident, skip questions about it.
- If multiple confusable pairs are active, prefer a question that discriminates across the most pairs simultaneously.

**One question per turn.** Asking multiple questions degrades the user experience. Select the single highest-value question.

### 5. User Interaction

The agent presents the question and receives the user's response.

**Response handling:**
- Affirmative responses add the `value_if_yes` evidence to the relevant dimension.
- Negative responses add the `value_if_no` evidence (which may boost the competing subject's anti-signal).
- Ambiguous or "I don't know" responses add no evidence; the system selects the next-best question.

The new evidence is appended to the existing score map, not recomputed from scratch. The original text-based scores are preserved.

### 6. Rescore

Re-run the fuzzy engine with the updated score map:

- Add question-derived evidence to the relevant dimension scores.
- Cap dimensions at their maximum (10.0) to prevent runaway accumulation.
- Rebuild the rule set and call the logic-engine for a new defuzzified output.

Evaluate confidence again. If confident, return. If not, loop back to ambiguity inspection.

### 7. Confirmation

Confidence gating treats the engine's score as trustworthy once it crosses a threshold. But the score is only as good as the evidence it was built from, and users supply imperfect information. A user may describe something vaguely, omit a key detail, or use a word that means one thing to them and another to the scoring engine. They may not realize the gap until a follow-up question forces them to think more precisely about what they meant.

Confirmation is not a separate stage bolted onto the end — it is part of the same question loop. The system should treat even a "confident" classification as provisional when the evidence trail is short or lopsided, and use a confirmation turn to validate before committing.

**When to confirm:**
- The classification crossed the confidence threshold but was driven by a single high-weight token (e.g., one keyword match carried the entire score). A single piece of evidence is more likely to be a misunderstanding than three independent pieces.
- The user's answers during the question loop contradicted their original input. If the initial text scored high on one dimension but the user's follow-up answer pulled it back down, the user may have been imprecise in their original description.
- The classification flipped direction during the loop (e.g., started leaning toward the target, then shifted toward a competitor after a follow-up answer). Direction changes signal that the user's mental model and the engine's model are misaligned.

**How confirmation works:**
- The system states its current classification and the key evidence behind it: "Based on what you've described, this sounds like [subject] — mainly because of [top contributing signals]. Is that right?"
- A confirming response finalizes the classification. No score changes are needed.
- A correcting response is treated as high-weight counter-evidence. The system resets the dimension that was wrong, applies the correction, and re-enters the question loop. This is not a failure — it is the loop working as designed. The user saw the system's reasoning, recognized the misunderstanding, and provided better information.
- A partial correction ("sort of, but...") is treated as a new piece of free-text input. The system re-scores the correction text and merges the new evidence into the existing score map, then re-evaluates confidence.

**Evidence decay on correction:**
When a user corrects a prior answer, the evidence from that answer should not linger at full strength. Apply a decay factor (e.g., 0.5×) to evidence from corrected turns so that the new answer dominates without completely erasing the context of the original.

### 8. Termination

The loop terminates when:
- **Confirmed classification** — the user explicitly confirmed the result during a confirmation turn.
- **Confident classification without confirmation need** — likelihood is well outside the uncertain zone AND supported by multiple independent evidence dimensions (no single-token reliance).
- **Maximum turns reached** — a configurable limit (e.g., 3 questions + 1 confirmation) prevents infinite loops.
- **No remaining questions** — the question bank is exhausted for the active confusable pairs.
- **User declines** — the user opts out of further questioning.

On termination without confidence, return the best-effort classification with an `uncertain: true` flag and the current scores, allowing the caller to decide how to handle ambiguity.

## Data Model Extensions

New types needed beyond the existing `FuzzyRuleSet` / `InferenceResult` models:

```
ClassificationSession:
    session_id: String
    original_text: String
    current_scores: Map<String, Double>
    turn_count: Int
    max_turns: Int
    status: "confident" | "uncertain" | "asking" | "confirming" | "confirmed"
    active_confusable_pairs: List<ConfusablePair>
    question_history: List<AskedQuestion>
    awaiting_confirmation: Boolean
    classification_flipped: Boolean  // true if direction changed during the loop

AskedQuestion:
    question: Question
    response: "yes" | "no" | "unknown"
    evidence_applied: Map<String, Double>
    corrected: Boolean              // true if user later contradicted this answer
    decay_factor: Double            // 1.0 normally, reduced (e.g., 0.5) after correction

ConfusablePair:
    subject_a: String
    subject_b: String
    ambiguous_dimensions: List<String>

Question:
    text: String
    dimension: String
    value_if_yes: Double
    value_if_no: Double
    priority: Double
```

## API Changes

The `/identify` endpoint gains an optional session-based interaction mode:

**Single-pass (default, backward compatible):**
```
POST /identify
{ "description": "..." }
→ { "likelihood": 78.5, "is_target": true, "scores": {...} }
```

**Multi-turn (session mode):**
```
POST /identify
{ "description": "...", "session": true, "max_turns": 3 }
→ { "session_id": "abc", "status": "asking", "question": "Does it ...?", "scores": {...} }

POST /identify/answer
{ "session_id": "abc", "answer": "yes" }
→ { "session_id": "abc", "status": "confident", "likelihood": 85.2, "is_target": true, "scores": {...} }
```

## Service Responsibilities

| Component | Role |
|---|---|
| **gateway-service** | Manages session state, performs text scoring, selects questions, applies answer evidence, orchestrates the turn loop |
| **logic-engine** | Stateless fuzzy inference — receives a `FuzzyRuleSet`, returns defuzzified outputs. Called once per turn. No changes needed. |
| **question bank** | Static configuration (JSON/YAML) mapping confusable pairs to ranked questions. Loaded by gateway-service at startup. |

## Design Principles

- **The fuzzy engine stays stateless.** Session state lives in the gateway. The logic-engine sees a fresh `FuzzyRuleSet` on every call and does not know whether it is the first pass or the fifth.
- **Evidence is additive.** Each question's answer adds to the existing scores. The original text-based scores are never discarded or recomputed.
- **One question per turn.** Minimizes user burden. The system should resolve most cases in 1–2 questions.
- **Graceful degradation.** If the user declines to answer or the question bank runs out, the system returns its best guess with an uncertainty flag rather than failing.
- **Backward compatible.** Callers that do not opt into session mode get the existing single-pass behavior with no changes.
