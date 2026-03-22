package com.kbedistiller.models

import kotlinx.serialization.Serializable

@Serializable
data class MembershipFunction(
    val name: String,
    val type: String,
    val params: List<Double>
)

@Serializable
data class LinguisticVariable(
    val name: String,
    val min_val: Double,
    val max_val: Double,
    val terms: List<MembershipFunction>
)

@Serializable
data class FuzzyRuleSet(
    val linguistic_variables: List<LinguisticVariable>,
    val rules: List<String>,
    val inputs: Map<String, Double>
)

@Serializable
data class InferenceResult(
    val outputs: Map<String, Double>
)

@Serializable
data class ErrorResponse(val error: String)

@Serializable
data class CatIdentifyRequest(val description: String)

@Serializable
data class CatIdentifyResponse(
    val cat_likelihood: Double,
    val is_cat: Boolean,
    val breed: String? = null,
    val color: String? = null,
    val age: String? = null,
    val scores: Map<String, Double>
)
