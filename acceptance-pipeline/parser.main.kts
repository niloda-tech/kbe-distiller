#!/usr/bin/env kotlin

/**
 * GWT Spec Parser
 *
 * Reads .gwt spec files from specs/ and produces a JSON IR in acceptance-pipeline/ir/.
 *
 * Usage: kotlin parser.main.kts specFile1 specFile2 ...
 *   If no files are given, all *.gwt files under specs/ are parsed.
 *
 * Output: acceptance-pipeline/ir/<specName>.ir.json
 */

import java.io.File

// ---- IR data model (serialized to JSON manually to avoid script dependencies) ----

data class Directive(
    val type: String,          // "GIVEN", "WHEN", "THEN", "AND"
    val rawText: String,       // original text after the keyword
    val lineNumber: Int        // 1-based line in the source file
)

data class Scenario(
    val name: String,
    val sourceFile: String,
    val startLine: Int,
    val directives: List<Directive>
)

data class SpecIR(
    val featureName: String,
    val sourceFile: String,
    val scenarios: List<Scenario>
)

// ---- Parsing ----

fun parseGwtFile(file: File): SpecIR {
    val lines = file.readLines()
    var featureName = ""
    val scenarios = mutableListOf<Scenario>()
    var currentScenarioName: String? = null
    var currentScenarioStartLine = 0
    var currentDirectives = mutableListOf<Directive>()

    for ((index, rawLine) in lines.withIndex()) {
        val lineNum = index + 1
        val line = rawLine.trim()

        // Skip blank lines and comments
        if (line.isEmpty() || line.startsWith("#")) continue

        when {
            line.startsWith("Feature:") -> {
                featureName = line.removePrefix("Feature:").trim()
            }
            line.startsWith("Scenario:") -> {
                // Flush previous scenario
                if (currentScenarioName != null && currentDirectives.isNotEmpty()) {
                    scenarios.add(Scenario(currentScenarioName!!, file.name, currentScenarioStartLine, currentDirectives.toList()))
                }
                currentScenarioName = line.removePrefix("Scenario:").trim()
                currentScenarioStartLine = lineNum
                currentDirectives = mutableListOf()
            }
            line.startsWith("As a ") || line.startsWith("I want ") || line.startsWith("So that ") -> {
                // Feature narrative lines -- skip
            }
            else -> {
                val directive = parseDirectiveLine(line, lineNum)
                if (directive != null) {
                    currentDirectives.add(directive)
                }
            }
        }
    }

    // Flush last scenario
    if (currentScenarioName != null && currentDirectives.isNotEmpty()) {
        scenarios.add(Scenario(currentScenarioName!!, file.name, currentScenarioStartLine, currentDirectives.toList()))
    }

    return SpecIR(featureName, file.name, scenarios)
}

fun parseDirectiveLine(line: String, lineNum: Int): Directive? {
    val keywords = listOf("GIVEN", "WHEN", "THEN", "AND")
    for (kw in keywords) {
        if (line.startsWith("$kw ", ignoreCase = false)) {
            return Directive(kw, line.removePrefix("$kw ").trim(), lineNum)
        }
    }
    return null
}

// ---- JSON serialization (manual, no dependencies) ----

fun escapeJson(s: String): String = s
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\n", "\\n")
    .replace("\r", "\\r")
    .replace("\t", "\\t")

fun directiveToJson(d: Directive): String =
    """    {
      "type": "${escapeJson(d.type)}",
      "rawText": "${escapeJson(d.rawText)}",
      "lineNumber": ${d.lineNumber}
    }"""

fun scenarioToJson(s: Scenario): String {
    val directives = s.directives.joinToString(",\n") { directiveToJson(it) }
    return """  {
    "name": "${escapeJson(s.name)}",
    "sourceFile": "${escapeJson(s.sourceFile)}",
    "startLine": ${s.startLine},
    "directives": [
$directives
    ]
  }"""
}

fun specIRToJson(ir: SpecIR): String {
    val scenarios = ir.scenarios.joinToString(",\n") { scenarioToJson(it) }
    return """{
  "featureName": "${escapeJson(ir.featureName)}",
  "sourceFile": "${escapeJson(ir.sourceFile)}",
  "scenarios": [
$scenarios
  ]
}"""
}

// ---- Main ----

val projectRoot = File(System.getProperty("user.dir")).let { cwd ->
    // Walk up until we find specs/
    var dir = cwd
    while (!File(dir, "specs").isDirectory && dir.parentFile != null) {
        dir = dir.parentFile
    }
    dir
}

val specsDir = File(projectRoot, "specs")
val irDir = File(projectRoot, "acceptance-pipeline/ir")
irDir.mkdirs()

val specFiles = if (args.isNotEmpty()) {
    args.map { File(it) }
} else {
    specsDir.listFiles { f -> f.extension == "gwt" }?.toList() ?: emptyList()
}

if (specFiles.isEmpty()) {
    System.err.println("ERROR: No .gwt spec files found in ${specsDir.absolutePath}")
    kotlin.system.exitProcess(1)
}

var totalScenarios = 0
for (specFile in specFiles) {
    if (!specFile.exists()) {
        System.err.println("ERROR: File not found: ${specFile.absolutePath}")
        kotlin.system.exitProcess(1)
    }

    val ir = parseGwtFile(specFile)
    val outFile = File(irDir, "${specFile.nameWithoutExtension}.ir.json")
    outFile.writeText(specIRToJson(ir))

    totalScenarios += ir.scenarios.size
    println("Parsed ${specFile.name}: ${ir.scenarios.size} scenarios -> ${outFile.name}")
}

println("Total: $totalScenarios scenarios parsed")
