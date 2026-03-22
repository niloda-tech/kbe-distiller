package com.kbedistiller

import com.kbedistiller.models.FuzzyRuleSet
import com.kbedistiller.models.LinguisticVariable
import com.kbedistiller.models.MembershipFunction
import com.kbedistiller.services.buildCatRuleSet
import kotlin.test.Test
import kotlin.test.assertTrue

class FuzzyInferenceServiceTest {

    private val service = FuzzyInferenceService()

    @Test
    fun `hello-fuzzy temperature to fan speed`() {
        val ruleSet = FuzzyRuleSet(
            linguistic_variables = listOf(
                LinguisticVariable(
                    name = "temperature",
                    min_val = 0.0,
                    max_val = 100.0,
                    terms = listOf(
                        MembershipFunction("cold", "triangular", listOf(0.0, 0.0, 40.0)),
                        MembershipFunction("warm", "triangular", listOf(20.0, 50.0, 80.0)),
                        MembershipFunction("hot", "triangular", listOf(60.0, 100.0, 100.0))
                    )
                ),
                LinguisticVariable(
                    name = "fan_speed",
                    min_val = 0.0,
                    max_val = 100.0,
                    terms = listOf(
                        MembershipFunction("low", "triangular", listOf(0.0, 0.0, 40.0)),
                        MembershipFunction("medium", "triangular", listOf(20.0, 50.0, 80.0)),
                        MembershipFunction("high", "triangular", listOf(60.0, 100.0, 100.0))
                    )
                )
            ),
            rules = listOf(
                "IF temperature IS cold THEN fan_speed IS low",
                "IF temperature IS warm THEN fan_speed IS medium",
                "IF temperature IS hot THEN fan_speed IS high"
            ),
            inputs = mapOf("temperature" to 70.0)
        )

        val outputs = service.infer(ruleSet)
        val fanSpeed = outputs["fan_speed"]!!

        println("temperature=70 -> fan_speed=$fanSpeed")
        assertTrue(fanSpeed > 50.0, "Fan speed should be above 50 for temp=70, got $fanSpeed")
        assertTrue(fanSpeed < 90.0, "Fan speed should be below 90 for temp=70, got $fanSpeed")
    }

    @Test
    fun `cat identification with strong cat signals`() {
        val scores = mapOf(
            "feline_keywords" to 10.0,
            "behavior_score" to 6.0,
            "physical_score" to 4.0,
            "anti_cat_score" to 0.0
        )
        val ruleSet = buildCatRuleSet(scores)
        val outputs = service.infer(ruleSet)
        val catLikelihood = outputs["cat_likelihood"]!!

        println("Strong cat signals -> cat_likelihood=$catLikelihood")
        assertTrue(catLikelihood > 50.0, "Strong cat signals should yield likelihood > 50, got $catLikelihood")
    }

    @Test
    fun `cat identification with no cat signals`() {
        val scores = mapOf(
            "feline_keywords" to 0.0,
            "behavior_score" to 0.0,
            "physical_score" to 0.0,
            "anti_cat_score" to 0.0
        )
        val ruleSet = buildCatRuleSet(scores)
        val outputs = service.infer(ruleSet)
        val catLikelihood = outputs["cat_likelihood"]!!

        println("No cat signals -> cat_likelihood=$catLikelihood")
        assertTrue(catLikelihood < 30.0, "No cat signals should yield likelihood < 30, got $catLikelihood")
    }

    @Test
    fun `anti-cat signals suppress likelihood`() {
        val scores = mapOf(
            "feline_keywords" to 5.0,
            "behavior_score" to 5.0,
            "physical_score" to 5.0,
            "anti_cat_score" to 10.0
        )
        val ruleSet = buildCatRuleSet(scores)
        val outputs = service.infer(ruleSet)
        val catLikelihood = outputs["cat_likelihood"]!!

        println("Anti-cat signals -> cat_likelihood=$catLikelihood")
        assertTrue(catLikelihood < 50.0, "Anti-cat signals should suppress likelihood below 50, got $catLikelihood")
    }

    @Test
    fun `output values are within defined range`() {
        val scores = mapOf(
            "feline_keywords" to 5.0,
            "behavior_score" to 5.0,
            "physical_score" to 5.0,
            "anti_cat_score" to 0.0
        )
        val ruleSet = buildCatRuleSet(scores)
        val outputs = service.infer(ruleSet)
        val catLikelihood = outputs["cat_likelihood"]!!

        assertTrue(catLikelihood >= 0.0, "cat_likelihood should be >= 0, got $catLikelihood")
        assertTrue(catLikelihood <= 100.0, "cat_likelihood should be <= 100, got $catLikelihood")
    }
}
