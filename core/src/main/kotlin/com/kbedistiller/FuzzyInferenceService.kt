package com.kbedistiller

import com.kbedistiller.models.FuzzyRuleSet
import com.kbedistiller.models.MembershipFunction
import net.sourceforge.jFuzzyLogic.FIS

/**
 * Converts a FuzzyRuleSet into IEC 61131-7 FCL, runs jFuzzyLogic in-process,
 * and returns the defuzzified outputs.
 */
class FuzzyInferenceService {

    companion object {
        /**
         * jFuzzyLogic's MembershipFunctionTriangular uses strict inequalities
         * (in <= min returns 0, in >= max returns 0), so boundary-touching values
         * get zero membership. We nudge the outer edges by EPS to work around this.
         */
        private const val EPS = 0.001
    }

    fun infer(ruleSet: FuzzyRuleSet): Map<String, Double> {
        val inputNames = ruleSet.inputs.keys
        val allVarNames = ruleSet.linguistic_variables.map { it.name }.toSet()
        val outputNames = allVarNames - inputNames

        val fcl = buildFcl(ruleSet, inputNames, outputNames)

        val fis = FIS.createFromString(fcl, false)
            ?: throw IllegalStateException("jFuzzyLogic failed to load FCL:\n$fcl")

        val rs = fis.getFuzzyRuleSet()

        // Set inputs
        for ((name, value) in ruleSet.inputs) {
            rs.setVariable(name, value)
        }

        rs.evaluate()

        // Read outputs — use latestDefuzzifiedValue (getValue() returns the input field)
        return outputNames.associateWith { name ->
            val v = rs.getVariable(name).latestDefuzzifiedValue
            if (v.isNaN()) 0.0 else v
        }
    }

    private fun buildFcl(
        ruleSet: FuzzyRuleSet,
        inputNames: Set<String>,
        outputNames: Set<String>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("FUNCTION_BLOCK fuzzyBlock")
        sb.appendLine()

        // VAR_INPUT
        sb.appendLine("VAR_INPUT")
        for (lv in ruleSet.linguistic_variables) {
            if (lv.name in inputNames) {
                sb.appendLine("    ${lv.name} : REAL;")
            }
        }
        sb.appendLine("END_VAR")
        sb.appendLine()

        // VAR_OUTPUT
        sb.appendLine("VAR_OUTPUT")
        for (lv in ruleSet.linguistic_variables) {
            if (lv.name in outputNames) {
                sb.appendLine("    ${lv.name} : REAL;")
            }
        }
        sb.appendLine("END_VAR")
        sb.appendLine()

        // FUZZIFY blocks for inputs
        for (lv in ruleSet.linguistic_variables) {
            if (lv.name in inputNames) {
                sb.appendLine("FUZZIFY ${lv.name}")
                for (term in lv.terms) {
                    sb.appendLine("    TERM ${term.name} := ${membershipToFcl(term, lv.min_val, lv.max_val)};")
                }
                sb.appendLine("END_FUZZIFY")
                sb.appendLine()
            }
        }

        // DEFUZZIFY blocks for outputs
        for (lv in ruleSet.linguistic_variables) {
            if (lv.name in outputNames) {
                sb.appendLine("DEFUZZIFY ${lv.name}")
                for (term in lv.terms) {
                    sb.appendLine("    TERM ${term.name} := ${membershipToFcl(term, lv.min_val, lv.max_val)};")
                }
                sb.appendLine("    METHOD : COG;")
                sb.appendLine("    DEFAULT := 0;")
                sb.appendLine("    RANGE := (${lv.min_val} .. ${lv.max_val});")
                sb.appendLine("END_DEFUZZIFY")
                sb.appendLine()
            }
        }

        // RULEBLOCK
        sb.appendLine("RULEBLOCK rules")
        sb.appendLine("    AND : MIN;")
        sb.appendLine("    ACT : MIN;")
        sb.appendLine()
        for ((i, rule) in ruleSet.rules.withIndex()) {
            val fclRule = convertRuleToFcl(rule)
            sb.appendLine("    RULE ${i + 1} : $fclRule;")
        }
        sb.appendLine("END_RULEBLOCK")
        sb.appendLine()

        sb.appendLine("END_FUNCTION_BLOCK")
        return sb.toString()
    }

    /**
     * Convert a MembershipFunction to FCL syntax, using piecewise linear points
     * to avoid jFuzzyLogic's strict-inequality boundary issue with `trian`.
     */
    private fun membershipToFcl(mf: MembershipFunction, minVal: Double, maxVal: Double): String {
        return when (mf.type) {
            "triangular" -> {
                val (a, b, c) = mf.params
                // Use piecewise-linear points to sidestep trian's strict inequality at edges
                triangularToPoints(a, b, c, minVal, maxVal)
            }
            "trapezoidal" -> {
                val (a, b, c, d) = mf.params
                trapezoidalToPoints(a, b, c, d, minVal, maxVal)
            }
            "gaussian" -> {
                val (mean, stdev) = mf.params
                "gauss $mean $stdev"
            }
            "sigmoid" -> {
                val (gain, center) = mf.params
                "sigm $gain $center"
            }
            else -> throw IllegalArgumentException("Unknown membership function type: ${mf.type}")
        }
    }

    /**
     * Generates piecewise-linear FCL points for a triangular MF.
     * For trian(a, b, c): membership is 0 at a, 1 at b, 0 at c.
     * When a == b (left shoulder) or b == c (right shoulder), we add boundary
     * points outside the triangle to ensure full coverage at domain edges.
     */
    private fun triangularToPoints(a: Double, b: Double, c: Double, minVal: Double, maxVal: Double): String {
        val points = mutableListOf<Pair<Double, Double>>()

        // Add zero-point before the triangle if a > minVal
        if (a > minVal) {
            points.add(a - EPS to 0.0)
        } else {
            // a is at domain minimum — extend slightly below to ensure membership at a
            points.add(a - EPS to if (a == b) 1.0 else 0.0)
        }

        if (a == b) {
            // Left shoulder: membership is 1 at a=b
            points.add(a to 1.0)
        } else {
            points.add(a to 0.0)
            points.add(b to 1.0)
        }

        if (b == c) {
            // Right shoulder: membership is 1 at b=c
            points.add(c to 1.0)
        } else {
            points.add(c to 0.0)
        }

        // Add zero-point after the triangle if c < maxVal
        if (c < maxVal) {
            points.add(c + EPS to 0.0)
        } else {
            // c is at domain maximum — extend slightly above
            points.add(c + EPS to if (b == c) 1.0 else 0.0)
        }

        return points.joinToString(" ") { "(${it.first}, ${it.second})" }
    }

    /**
     * Generates piecewise-linear FCL points for a trapezoidal MF.
     */
    private fun trapezoidalToPoints(a: Double, b: Double, c: Double, d: Double, minVal: Double, maxVal: Double): String {
        val points = mutableListOf<Pair<Double, Double>>()

        if (a > minVal) {
            points.add(a - EPS to 0.0)
        } else {
            points.add(a - EPS to if (a == b) 1.0 else 0.0)
        }

        if (a == b) {
            points.add(a to 1.0)
        } else {
            points.add(a to 0.0)
            points.add(b to 1.0)
        }

        if (c != b) {
            points.add(c to 1.0)
        }

        if (c == d) {
            points.add(d to 1.0)
        } else {
            points.add(d to 0.0)
        }

        if (d < maxVal) {
            points.add(d + EPS to 0.0)
        } else {
            points.add(d + EPS to if (c == d) 1.0 else 0.0)
        }

        return points.joinToString(" ") { "(${it.first}, ${it.second})" }
    }

    private fun convertRuleToFcl(rule: String): String {
        // Strip parentheses — jFuzzyLogic FCL doesn't use them
        return rule.replace("(", "").replace(")", "")
    }
}
