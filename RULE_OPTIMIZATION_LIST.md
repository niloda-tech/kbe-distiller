# Rule Optimization Strategies

Techniques for improving fuzzy rule-based classifiers through iterative testing and calibration.

## 1. Weighted Discrimination

Replace flat keyword lists (every hit = equal) with weighted token maps where each token's score reflects how uniquely associated it is with the target subject. Highly discriminative terms should contribute far more than ambiguous ones.

## 2. Anti-Signal Suppression

Add a negative scoring dimension with tokens for competing/confusable subjects. When a competing subject's signals are present, they suppress false positive classifications even if some target-subject tokens also match.

## 3. Guard Clauses on Positive Rules

Gate every positive rule with `AND (anti_signal IS low)` so that even high target scores can't fire when counter-signals are present. This prevents shared vocabulary from producing false positives.

## 4. Dead-Zone Elimination

Add single-dimension rules for cases where only one scoring axis reaches medium. Without these, descriptions that score moderately on a single dimension but low on all others fall through every rule condition and produce no output.

## 5. Asymmetric Thresholds

Use a lower activation threshold for the anti-signal dimension than for positive dimensions. A single competing-subject indicator should immediately activate suppression, while positive classification should require more accumulated evidence.

## 6. Scaling Calibration

When switching from count-based to weight-based scoring, raw weighted sums may be too conservative to reach fuzzy membership thresholds. Apply a scaling factor to map the new score range onto the thresholds the rules were designed for.

## 7. Stemming Control

Use permissive matching (naive stemming) for positive signals to maximize recall, but strict word-boundary matching for anti-signals to avoid collisions. Target-subject compound words should not trigger anti-signal tokens that happen to be substrings (e.g., a compound term containing a competing species name).

## 8. Negative Lookbehind for Ambiguous Tokens

When a token is legitimate in both target and competing contexts, use regex negative lookbehind to distinguish them. Match the token only when it is NOT preceded by a target-subject qualifier, preserving it as an anti-signal only in competing-subject contexts.

## 9. Regex Phrase Patterns

Replace rigid multi-word phrase matching with regex to handle natural language variation. Intervening words, flexible word order, and optional morphology should not prevent a match on a meaningful phrase.

## 10. Weight Demotion for False-Positive-Causing Tokens

Rather than removing tokens that cause false positives, demote their weight to near-noise levels (e.g., 0.3). This preserves their weak signal when combined with other evidence while preventing them from triggering classification on their own.

## 11. Spelling-Variant Regex

Add regex patterns with quantifiers to catch common misspellings, elongations, and informal variants of key terms. Social media and casual text frequently distort spelling in predictable ways (repeated letters, swapped vowels).

## 12. Failure-Driven Iteration

Follow a strict loop: run tests, categorize failures by root cause (anti-signal collision, missing phrase, threshold gap, ambiguous input), make a targeted fix for each category, and retest. Avoid speculative changes — every edit should address a specific observed failure.

## 13. Negation Handling

"not a [target]" or "doesn't [target behavior]" should suppress rather than boost scores. Without negation detection, the target keyword still matches and inflates the score.

## 14. Input Normalization

Strip emojis, normalize unicode, expand contractions, and handle hashtags/mentions before scoring. Inconsistent input formatting causes silent matching failures.

## 15. Text Length Normalization

Longer texts naturally hit more keywords. Consider normalizing scores by text length or capping per-token contributions to prevent verbose descriptions from inflating scores relative to terse ones.

## 16. Diminishing Returns

The 5th keyword match on the same dimension adds less diagnostic value than the 1st. Consider logarithmic or square-root scaling to prevent one dense cluster of synonyms from saturating a dimension.

## 17. Cross-Dimension Boosting

Evidence on multiple dimensions simultaneously (e.g., both behavioral AND physical) is more diagnostic than the same total score on one dimension. Rules can reward multi-dimension convergence with stronger conclusions.

## 18. Hierarchical Token Grouping

Group semantically related tokens (e.g., all terms in a single subcategory) and cap per-group contribution. This prevents a single category of evidence from dominating the score when the description happens to list many items from one group.

## 19. Confidence-Based Abstention

When scores fall in a narrow band around the decision threshold, return an "uncertain" classification rather than forcing a binary decision. This separates "clear no" from "insufficient evidence."

## 20. Negation Lookbehind on Anti-Signals

Anti-signals should also respect negation. "She's not a [competitor]" shouldn't activate suppression — the speaker is explicitly ruling out the competitor, which is actually weak evidence FOR the target.

## 21. Regression Guardrails

Track per-case pass/fail across iterations. Flag any case that previously passed but now fails — a fix that introduces regressions may not show up in aggregate accuracy.

## 22. Test Set Stratification

Ensure test cases are distributed across difficulty levels, input styles, and failure modes. Accuracy on an easy-skewed test set masks weakness on hard cases.

## 23. Co-occurrence Context Windows

Two tokens appearing near each other in text are stronger evidence than the same two tokens appearing far apart. A proximity bonus rewards meaningful collocations over coincidental co-occurrence.
