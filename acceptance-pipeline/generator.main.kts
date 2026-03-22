#!/usr/bin/env kotlin

/**
 * GWT Test Generator
 *
 * Reads IR JSON files from acceptance-pipeline/ir/ and generates executable
 * Kotlin test classes that exercise the CatIdentifierService directly.
 *
 * Usage: kotlin generator.main.kts irFile1 irFile2 ...
 *   If no files are given, all *.ir.json files in acceptance-pipeline/ir/ are processed.
 *
 * Output: gateway-service/src/test/kotlin/com/kbedistiller/generated/
 */

import java.io.File

// Shorthand to emit a literal dollar sign in generated Kotlin code
val D = "$"

// ---- Minimal JSON parsing (no dependencies) ----

data class Directive(val type: String, val rawText: String, val lineNumber: Int)
data class Scenario(val name: String, val sourceFile: String, val startLine: Int, val directives: List<Directive>)
data class SpecIR(val featureName: String, val sourceFile: String, val scenarios: List<Scenario>)

fun parseJsonString(json: String, key: String): String {
    val pattern = """"$key"\s*:\s*"((?:[^"\\]|\\.)*)"""".toRegex()
    return pattern.find(json)?.groupValues?.get(1)
        ?.replace("\\\"", "\"")
        ?.replace("\\\\", "\\")
        ?.replace("\\n", "\n")
        ?: ""
}

fun parseJsonInt(json: String, key: String): Int {
    val pattern = """"$key"\s*:\s*(\d+)""".toRegex()
    return pattern.find(json)?.groupValues?.get(1)?.toInt() ?: 0
}

fun splitJsonArray(json: String, arrayKey: String): List<String> {
    val startPattern = """"$arrayKey"\s*:\s*\[""".toRegex()
    val matchResult = startPattern.find(json) ?: return emptyList()
    val startIdx = matchResult.range.last + 1

    var depth = 1
    var i = startIdx
    while (i < json.length && depth > 0) {
        when (json[i]) {
            '[' -> depth++
            ']' -> depth--
        }
        i++
    }
    val content = json.substring(startIdx, i - 1)

    val items = mutableListOf<String>()
    var objDepth = 0
    var objStart = -1
    for (j in content.indices) {
        when (content[j]) {
            '{' -> {
                if (objDepth == 0) objStart = j
                objDepth++
            }
            '}' -> {
                objDepth--
                if (objDepth == 0 && objStart >= 0) {
                    items.add(content.substring(objStart, j + 1))
                    objStart = -1
                }
            }
        }
    }
    return items
}

fun parseIR(jsonText: String): SpecIR {
    val featureName = parseJsonString(jsonText, "featureName")
    val sourceFile = parseJsonString(jsonText, "sourceFile")
    val scenarioJsons = splitJsonArray(jsonText, "scenarios")

    val scenarios = scenarioJsons.map { sJson ->
        val name = parseJsonString(sJson, "name")
        val sFile = parseJsonString(sJson, "sourceFile")
        val startLine = parseJsonInt(sJson, "startLine")
        val directiveJsons = splitJsonArray(sJson, "directives")
        val directives = directiveJsons.map { dJson ->
            Directive(
                type = parseJsonString(dJson, "type"),
                rawText = parseJsonString(dJson, "rawText"),
                lineNumber = parseJsonInt(dJson, "lineNumber")
            )
        }
        Scenario(name, sFile, startLine, directives)
    }

    return SpecIR(featureName, sourceFile, scenarios)
}

// ---- Domain-to-System Mapping ----

data class TestCase(
    val testName: String,
    val scenarioName: String,
    val sourceFile: String,
    val startLine: Int,
    val descriptionExpr: String,
    val assertions: List<String>,
    val unmappedDirectives: List<String>
)

fun sanitizeTestName(scenario: Scenario): String {
    val safeName = scenario.name
        .replace(Regex("[^a-zA-Z0-9 ]"), "")
        .trim()
    // Kotlin backtick names cannot contain . or : so we use a safe format
    val safeFile = scenario.sourceFile.replace(".", "_").replace("-", "_")
    return "${safeName} -- ${safeFile} L${scenario.startLine}"
}

fun mapScenarioToTestCase(scenario: Scenario): TestCase {
    val assertions = mutableListOf<String>()
    val unmapped = mutableListOf<String>()
    var descriptionExpr = "\"\"" // default

    data class ResolvedDirective(val effectiveType: String, val rawText: String, val lineNumber: Int)
    val resolved = mutableListOf<ResolvedDirective>()
    var lastType = "GIVEN"
    for (d in scenario.directives) {
        val effective = if (d.type == "AND") lastType else d.type
        if (d.type != "AND") lastType = d.type
        resolved.add(ResolvedDirective(effective, d.rawText, d.lineNumber))
    }

    for (d in resolved.filter { it.effectiveType == "GIVEN" }) {
        val text = d.rawText.lowercase()
        val desc = mapGivenToDescription(d.rawText, text)
        if (desc != null) {
            descriptionExpr = desc
        } else {
            unmapped.add("GIVEN ${d.rawText} (line ${d.lineNumber})")
        }
    }

    for (d in resolved.filter { it.effectiveType == "THEN" }) {
        val mapped = mapThenToAssertions(d.rawText, d.lineNumber)
        if (mapped != null) {
            assertions.addAll(mapped)
        } else {
            unmapped.add("THEN ${d.rawText} (line ${d.lineNumber})")
        }
    }

    return TestCase(
        testName = sanitizeTestName(scenario),
        scenarioName = scenario.name,
        sourceFile = scenario.sourceFile,
        startLine = scenario.startLine,
        descriptionExpr = descriptionExpr,
        assertions = assertions,
        unmappedDirectives = unmapped
    )
}

fun mapGivenToDescription(rawText: String, lower: String): String? {
    // First, try to extract a literal quoted description: a description of "..."
    val literalMatch = Regex("""a description of\s+"([^"]+)"""").find(rawText)
    if (literalMatch != null) {
        val literal = literalMatch.groupValues[1]
        return "\"${literal.replace("\"", "\\\"")}\""
    }

    // Handle the special "several paragraphs about cooking recipes" case
    if (lower.contains("several paragraphs about cooking recipes") && lower.contains("oh and my cat jumped on the counter")) {
        // Generate a realistic long cooking description ending with the cat reference.
        // Use triple-quoted string in generated code to handle the long text cleanly.
        return "\"\"\"Today I want to share my favorite pasta recipe. Start by boiling a large pot of salted water. While the water heats up, dice two cloves of garlic and a small onion. Saute them in olive oil until golden. Add a can of crushed tomatoes, a pinch of red pepper flakes, and a handful of fresh basil leaves. Let the sauce simmer for about twenty minutes, stirring occasionally so it does not stick to the bottom. For dessert, I recommend a simple lemon tart. Mix the juice of three lemons with sugar and eggs. Pour the filling into a pre-baked shortcrust pastry shell and bake at 350 degrees for 25 minutes. Allow it to cool completely before serving. It pairs wonderfully with a dollop of whipped cream. Another great weeknight dinner is stir-fried vegetables with tofu. Press the tofu to remove excess moisture, then cube it and pan-fry until crispy on all sides. Toss in broccoli, bell peppers, snap peas, and carrots. Finish with a sauce of soy sauce, sesame oil, rice vinegar, and a teaspoon of cornstarch dissolved in water. Oh and my cat jumped on the counter.\"\"\".trimIndent()"
    }

    return when {
        lower.contains("explicitly names a cat") || lower.contains("explicit mention") ->
            "\"I have a cat that loves to sleep on the couch\""

        lower.contains("specific cat breed") ->
            "\"My Siamese is very vocal and follows me everywhere\""

        lower.contains("purring") || lower.contains("kneading") || lower.contains("making biscuits") ->
            "\"The animal is purring loudly and kneading the blanket, making biscuits\""

        lower.contains("whiskers") || lower.contains("retractable claws") || lower.contains("toe beans") ->
            "\"The creature has long whiskers, retractable claws, and adorable toe beans\""

        lower.contains("knocks things off") && lower.contains("3am") ->
            "\"This animal knocks things off the table and does zoomies at 3am\""

        lower.contains("\"siamese\"") ->
            "\"I have a beautiful Siamese cat with blue eyes\""

        lower.contains("\"orange tabby\"") ->
            "\"My orange tabby loves to sit in sunny spots\""

        lower.contains("\"3 year old\"") ->
            "\"My 3 year old cat is very playful\""

        lower.contains("\"kitten\"") ->
            "\"I just adopted a tiny kitten from the shelter\""

        lower.contains("2 year old black maine coon") ->
            "\"My 2 year old black Maine Coon is a gentle giant\""

        lower.contains("golden retriever") ->
            "\"My golden retriever loves fetching balls at the park\""

        lower.contains("parrot") ->
            "\"My parrot is talking and singing in its cage\""

        lower.contains("gecko") ->
            "\"My gecko is basking on a rock under the heat lamp\""

        lower.contains("empty description") ->
            "\"\""

        lower.contains("random nonsense") || lower.contains("gibberish") ->
            "\"xyzzy flurp glork baz wibble wobble\""

        lower.contains("furry pet") || lower.contains("generic") ->
            "\"I have a furry pet at home that likes to play\""

        lower.contains("cat-like traits") && lower.contains("dog breed") ->
            "\"The animal purrs and kneads but it is actually a golden retriever\""

        lower.contains("any description") ->
            "\"A fluffy cat named Whiskers who loves napping\""

        lower.contains("\"my cat\"") && lower.contains("no breed") ->
            "\"my cat\""

        else -> null
    }
}

fun mapThenToAssertions(rawText: String, lineNumber: Int): List<String>? {
    val lower = rawText.lowercase()
    return when {
        lower == "the result indicates the animal is a cat" ->
            listOf(
                "assertTrue(response.is_cat, \"Expected is_cat=true ($lineNumber): ${D}{description}\")"
            )

        lower == "the confidence is high" ->
            listOf(
                "assertTrue(response.cat_likelihood >= 60.0, \"Expected high confidence (>=60), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower == "the result indicates the animal is likely a cat" ->
            listOf(
                "assertTrue(response.cat_likelihood >= 30.0, \"Expected likely cat (>=30), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower.contains("detected breed matches") ->
            listOf(
                "assertNotNull(response.breed, \"Expected a breed to be detected ($lineNumber)\")",
                "assertTrue(response.breed!!.lowercase().contains(\"siamese\"), \"Expected detected breed to contain 'siamese', got ${D}{response.breed} ($lineNumber)\")"
            )

        // "the detected breed is "<breed>"" -- new edge case pattern
        lower.startsWith("the detected breed is") -> {
            val breedMatch = Regex(""""([^"]+)"""").find(rawText)
            val breed = breedMatch?.groupValues?.get(1)?.lowercase() ?: "unknown"
            listOf(
                "assertNotNull(response.breed, \"Expected breed to be present ($lineNumber)\")",
                "assertEquals(\"$breed\", response.breed!!.lowercase(), \"Expected breed '$breed' ($lineNumber)\")"
            )
        }

        // "the result includes "<breed>" as the breed"
        lower.contains("as the breed") -> {
            val breedMatch = Regex(""""([^"]+)"\s+as the breed""").find(rawText)
            val breed = breedMatch?.groupValues?.get(1)?.lowercase() ?: "unknown"
            listOf(
                "assertNotNull(response.breed, \"Expected breed to be present ($lineNumber)\")",
                "assertEquals(\"$breed\", response.breed!!.lowercase(), \"Expected breed '$breed' ($lineNumber)\")"
            )
        }

        lower.contains("as the color") -> {
            val colorMatch = Regex(""""([^"]+)"\s+as the color""").find(rawText)
            val color = colorMatch?.groupValues?.get(1)?.lowercase() ?: "unknown"
            listOf(
                "assertNotNull(response.color, \"Expected color to be present ($lineNumber)\")",
                "assertEquals(\"$color\", response.color!!.lowercase(), \"Expected color '$color' ($lineNumber)\")"
            )
        }

        // "the result includes a color" -- just assert color is non-null
        lower == "the result includes a color" ->
            listOf(
                "assertNotNull(response.color, \"Expected color to be present ($lineNumber), but was null\")"
            )

        // "the result includes an age reflecting N months" -- extract month info
        lower.contains("includes an age reflecting") -> {
            val ageMatch = Regex("""reflecting\s+(\d+)\s+(months?)""", RegexOption.IGNORE_CASE).find(rawText)
            if (ageMatch != null) {
                val num = ageMatch.groupValues[1]
                listOf(
                    "assertNotNull(response.age, \"Expected age to be present ($lineNumber)\")",
                    "assertTrue(response.age!!.contains(\"$num\") && response.age!!.lowercase().contains(\"month\"), \"Expected age reflecting $num months, got ${D}{response.age} ($lineNumber)\")"
                )
            } else {
                listOf(
                    "assertNotNull(response.age, \"Expected age to be present ($lineNumber)\")"
                )
            }
        }

        lower.contains("as the age") -> {
            val ageMatch = Regex(""""([^"]+)"\s+as the age""").find(rawText)
            val age = ageMatch?.groupValues?.get(1)?.lowercase() ?: "unknown"
            listOf(
                "assertNotNull(response.age, \"Expected age to be present ($lineNumber)\")",
                "assertTrue(response.age!!.lowercase().contains(\"${age.split(" ").first()}\"), \"Expected age containing '$age', got ${D}{response.age} ($lineNumber)\")"
            )
        }

        lower.contains("age indicator") && lower.contains("young") ->
            listOf(
                "assertNotNull(response.age, \"Expected age indicator present ($lineNumber)\")",
                "assertTrue(response.age!!.lowercase().contains(\"kitten\") || response.age!!.lowercase().contains(\"young\"), \"Expected young age indicator, got ${D}{response.age} ($lineNumber)\")"
            )

        lower.contains("breed, color, and age") || (lower.contains("breed") && lower.contains("color") && lower.contains("age")) ->
            listOf(
                "assertNotNull(response.breed, \"Expected breed to be present ($lineNumber)\")",
                "assertNotNull(response.color, \"Expected color to be present ($lineNumber)\")",
                "assertNotNull(response.age, \"Expected age to be present ($lineNumber)\")"
            )

        // "the result indicates the animal is not a cat" or "not a cat"
        lower.contains("not a cat") || lower.contains("is not a cat") ->
            listOf(
                "assertFalse(response.is_cat, \"Expected is_cat=false ($lineNumber): ${D}{description}\")"
            )

        // "the confidence reflects the mixed signals" -- expect moderate, uncertain range
        lower.contains("confidence reflects") && lower.contains("mixed signals") ->
            listOf(
                "assertTrue(response.cat_likelihood in 20.0..70.0, \"Expected mixed-signal confidence (20-70), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower.contains("confidence") && lower.contains("low") ->
            listOf(
                "assertTrue(response.cat_likelihood < 30.0, \"Expected low confidence (<30), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower.contains("no cat was identified") ->
            listOf(
                "assertFalse(response.is_cat, \"Expected is_cat=false for no-match ($lineNumber)\")"
            )

        lower.contains("no match was found") ->
            listOf(
                "assertTrue(response.cat_likelihood < 20.0, \"Expected very low likelihood for no-match (<20), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        // "the result does not confidently assert it is a real cat" or "... it is a cat"
        lower.contains("does not confidently assert") ->
            listOf(
                "assertTrue(response.cat_likelihood < 60.0, \"Expected non-confident result (<60), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower.contains("confidence reflects uncertainty") ->
            listOf(
                "assertTrue(response.cat_likelihood in 10.0..60.0, \"Expected uncertain confidence (10-60), got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower.contains("confidence level") ->
            listOf(
                "assertTrue(response.cat_likelihood in 0.0..100.0, \"Expected cat_likelihood in 0-100, got ${D}{response.cat_likelihood} ($lineNumber)\")"
            )

        lower.contains("yes-or-no") || lower.contains("cat determination") ->
            listOf(
                "// is_cat is a Boolean field -- always present by type system ($lineNumber)"
            )

        (lower.contains("aspects") && lower.contains("contributed")) || lower.contains("assessment") ->
            listOf(
                "assertTrue(response.scores.isNotEmpty(), \"Expected scores map to be non-empty ($lineNumber)\")",
                "assertTrue(response.scores.containsKey(\"feline_keywords\"), \"Expected 'feline_keywords' in scores ($lineNumber)\")",
                "assertTrue(response.scores.containsKey(\"behavior_score\"), \"Expected 'behavior_score' in scores ($lineNumber)\")",
                "assertTrue(response.scores.containsKey(\"physical_score\"), \"Expected 'physical_score' in scores ($lineNumber)\")"
            )

        lower.contains("no breed") ->
            listOf(
                "assertNull(response.breed, \"Expected breed to be null ($lineNumber), got ${D}{response.breed}\")"
            )

        lower.contains("no color") ->
            listOf(
                "assertNull(response.color, \"Expected color to be null ($lineNumber), got ${D}{response.color}\")"
            )

        lower.contains("no age") ->
            listOf(
                "assertNull(response.age, \"Expected age to be null ($lineNumber), got ${D}{response.age}\")"
            )

        else -> null
    }
}

// ---- Code Generation ----

fun generateTestClass(ir: SpecIR, testCases: List<TestCase>): String {
    val className = ir.sourceFile
        .removeSuffix(".gwt")
        .split("-", "_", ".")
        .joinToString("") { it.replaceFirstChar { c -> c.uppercase() } } + "AcceptanceTest"

    val testMethods = testCases.joinToString("\n\n") { tc ->
        generateTestMethod(tc)
    }

    return """package com.kbedistiller.generated

import com.kbedistiller.FuzzyInferenceService
import com.kbedistiller.models.CatIdentifyResponse
import com.kbedistiller.services.*
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Generated acceptance tests for: ${ir.featureName}
 * Source: specs/${ir.sourceFile}
 *
 * DO NOT EDIT -- this file is regenerated by the acceptance pipeline.
 * To update, modify the spec file and re-run: ./run-acceptance-tests.sh
 */
class $className {

    /**
     * Runs the full cat identification pipeline for a given description,
     * mirroring the logic in CatIdentifyRoutes (without embedding service).
     */
    private fun identify(description: String): CatIdentifyResponse {
        val fuzzyService = FuzzyInferenceService()
        val scores = scoreDescription(description)
        val ruleSet = buildCatRuleSet(scores)
        val outputs = fuzzyService.infer(ruleSet)
        val catLikelihood = outputs["cat_likelihood"] ?: 0.0

        return CatIdentifyResponse(
            cat_likelihood = catLikelihood,
            is_cat = catLikelihood >= 40.0,
            breed = extractBreed(description),
            color = extractColor(description),
            age = extractAge(description),
            scores = scores
        )
    }

$testMethods
}
"""
}

fun generateTestMethod(tc: TestCase): String {
    val sb = StringBuilder()

    if (tc.unmappedDirectives.isNotEmpty() && tc.assertions.isEmpty()) {
        val unmappedComment = tc.unmappedDirectives.joinToString("\n     *   ") { it }
        sb.appendLine("    /**")
        sb.appendLine("     * Scenario: ${tc.scenarioName}")
        sb.appendLine("     * Source: ${tc.sourceFile}:${tc.startLine}")
        sb.appendLine("     *")
        sb.appendLine("     * UNMAPPED DIRECTIVES (test intentionally fails):")
        sb.appendLine("     *   $unmappedComment")
        sb.appendLine("     */")
        sb.appendLine("    @Test")
        sb.appendLine("    fun `${tc.testName}`() {")
        sb.appendLine("        // This test was generated as a failing stub because the following")
        sb.appendLine("        // directives could not be mapped to system code:")
        for (u in tc.unmappedDirectives) {
            sb.appendLine("        //   $u")
        }
        val safeMsg = tc.unmappedDirectives.first().replace("\"", "'")
        sb.appendLine("        throw AssertionError(\"Unmapped spec directives in ${tc.sourceFile}:${tc.startLine} -- implement mapping for: $safeMsg\")")
        sb.appendLine("    }")
        return sb.toString()
    }

    sb.appendLine("    /** Scenario: ${tc.scenarioName} -- ${tc.sourceFile}:${tc.startLine} */")
    sb.appendLine("    @Test")
    sb.appendLine("    fun `${tc.testName}`() {")
    sb.appendLine("        val description = ${tc.descriptionExpr}")
    sb.appendLine("        val response = identify(description)")
    sb.appendLine()

    for (assertion in tc.assertions) {
        sb.appendLine("        $assertion")
    }

    if (tc.unmappedDirectives.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("        // WARNING: The following directives could not be mapped:")
        for (u in tc.unmappedDirectives) {
            sb.appendLine("        //   $u")
        }
    }

    sb.appendLine("    }")
    return sb.toString()
}

// ---- Main ----

val projectRoot = File(System.getProperty("user.dir")).let { cwd ->
    var dir = cwd
    while (!File(dir, "specs").isDirectory && dir.parentFile != null) {
        dir = dir.parentFile
    }
    dir
}

val irDir = File(projectRoot, "acceptance-pipeline/ir")
val outputDir = File(projectRoot, "gateway-service/src/test/kotlin/com/kbedistiller/generated")
outputDir.mkdirs()

val irFiles = if (args.isNotEmpty()) {
    args.map { File(it) }
} else {
    irDir.listFiles { f -> f.name.endsWith(".ir.json") }?.toList() ?: emptyList()
}

if (irFiles.isEmpty()) {
    System.err.println("ERROR: No IR files found in ${irDir.absolutePath}")
    System.err.println("  Run the parser first: kotlin parser.main.kts")
    kotlin.system.exitProcess(1)
}

var totalTests = 0
var totalUnmapped = 0

for (irFile in irFiles) {
    if (!irFile.exists()) {
        System.err.println("ERROR: IR file not found: ${irFile.absolutePath}")
        kotlin.system.exitProcess(1)
    }

    val ir = parseIR(irFile.readText())
    val testCases = ir.scenarios.map { mapScenarioToTestCase(it) }
    val testCode = generateTestClass(ir, testCases)

    val className = ir.sourceFile
        .removeSuffix(".gwt")
        .split("-", "_", ".")
        .joinToString("") { it.replaceFirstChar { c -> c.uppercase() } } + "AcceptanceTest"

    val outFile = File(outputDir, "${className}.kt")
    outFile.writeText(testCode)

    val unmappedCount = testCases.sumOf { it.unmappedDirectives.size }
    totalTests += testCases.size
    totalUnmapped += unmappedCount

    println("Generated ${outFile.name}: ${testCases.size} tests from ${ir.sourceFile}")
    if (unmappedCount > 0) {
        println("  WARNING: $unmappedCount unmapped directives")
        testCases.filter { it.unmappedDirectives.isNotEmpty() }.forEach { tc ->
            tc.unmappedDirectives.forEach { u ->
                println("    - $u")
            }
        }
    }
}

println("Total: $totalTests tests generated ($totalUnmapped unmapped directives)")
