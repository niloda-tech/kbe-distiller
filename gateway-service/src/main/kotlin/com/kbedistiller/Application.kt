package com.kbedistiller

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Paths

// ---------------------------------------------------------------------------
// Shared data models (mirror of shared/fuzzy_rule_set.json)
// ---------------------------------------------------------------------------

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

// ---------------------------------------------------------------------------
// Cat identifier – keyword lists and scoring
// ---------------------------------------------------------------------------

// Weighted token maps: weight reflects how discriminative the token is for cats
private val FELINE_WEIGHTED = mapOf(
    // 5.0 – uniquely cat
    "cat" to 5.0, "cats" to 5.0, "kitten" to 5.0, "kitty" to 5.0, "kitties" to 5.0,
    "feline" to 5.0, "meow" to 5.0, "purr" to 5.0, "litter box" to 5.0,
    "catnip" to 5.0, "scratching post" to 5.0, "cat tree" to 5.0, "cat food" to 5.0,
    "tomcat" to 5.0, "mouser" to 5.0,
    // 5.0 – breed names
    "tabby" to 5.0, "calico" to 5.0, "siamese" to 5.0, "persian" to 5.0,
    "maine coon" to 5.0, "ragdoll" to 5.0, "bengal" to 5.0, "sphynx" to 5.0,
    "birman" to 5.0, "abyssinian" to 5.0, "burmese" to 5.0, "manx" to 5.0,
    "moggy" to 5.0, "tortoiseshell" to 5.0, "tuxedo" to 5.0,
    // 3.0 – strongly cat
    "knead" to 3.0, "headbutt" to 3.0, "slow blink" to 3.0, "whiskers" to 3.0,
    "nine lives" to 3.0, "laser pointer" to 3.0, "toy mouse" to 3.0, "wet food" to 3.0,
    // 2.0 – moderately cat
    "aloof" to 2.0, "groom" to 2.0, "chirp" to 2.0, "chatter" to 2.0, "claw" to 2.0,
    "pounce" to 2.0, "hiss" to 2.0, "stalk" to 2.0, "biscuits" to 2.0,
    "ginger" to 2.0, "independent" to 2.0, "lap" to 2.0, "nap" to 2.0,
    // 1.0 – shared with other animals
    "scratch" to 1.0, "climb" to 1.0, "hunt" to 1.0, "knock" to 1.0,
    "keyboard" to 1.0, "prey" to 1.0, "laser" to 1.0, "box" to 1.0,
    // 0.3-0.5 – near-noise / demoted FP causes
    "mice" to 0.3, "curtain" to 0.3, "fur" to 0.3, "tail" to 0.3, "sink" to 0.5,
    // Bigram/trigram phrases – high weight
    "cardboard box" to 4.0, "red dot" to 4.0, "3am" to 4.0,
    "bathroom sink" to 4.0, "dead bird" to 4.0,
    // Pet-context signals (low weight, need other signals to matter)
    "vet" to 1.0, "brushed" to 1.0, "fur baby" to 2.0, "fur babies" to 2.0,
    // Misspelling-tolerant meow variants
    "me+a*o+w+" to 3.0, "miao" to 3.0
)

private val BEHAVIOR_WEIGHTED = mapOf(
    // 5.0 – uniquely cat behavior
    "purr" to 5.0, "meow" to 5.0, "knead" to 5.0, "slow blink" to 5.0,
    "headbutt" to 5.0,
    // 3.0 – strongly cat behavior
    "hiss" to 3.0, "pounce" to 3.0, "aloof" to 3.0, "chirp" to 3.0,
    "chatter" to 3.0, "stalk" to 3.0, "nine lives" to 3.0,
    "zoom" to 3.0, "zoomie" to 3.0, "swat" to 3.0, "bat" to 3.0,
    // 2.0 – moderately cat behavior
    "groom" to 2.0, "nap" to 2.0, "independent" to 2.0, "curious" to 2.0,
    "lap" to 2.0, "cuddle" to 2.0, "shed" to 2.0, "twitch" to 2.0,
    "rub" to 2.0, "lick" to 2.0, "hide" to 1.0,
    // 1.0 – shared behaviors
    "scratch" to 1.0, "climb" to 1.0, "hunt" to 1.0, "knock" to 1.0,
    // Bigram/trigram phrases – cat-specific behaviors
    "knocks off" to 5.0, "makes biscuits" to 5.0, "sunny spot" to 4.0,
    "owns the place" to 4.0, "curled up" to 2.0,
    // Regex patterns for cat behaviors
    "pushed.*off.*table" to 5.0,
    "lands? on.*feet" to 4.0,
    "belly.*trap|trap.*belly" to 4.0,
    "drinks.*faucet|from the faucet" to 3.0,
    "stares at.*wall|stares at.*nothing|stares.*into.*space" to 3.0,
    "turns.*nose.*up|picky.*eat" to 3.0,
    "just.*servant|we.*servant|his.*staff|her.*staff" to 3.0,
    "pet.*belly|rub.*belly" to 3.0,
    "chases.*tail" to 2.0
)

private val PHYSICAL_WEIGHTED = mapOf(
    // 3.0 – strongly cat-associated physical traits
    "whiskers" to 3.0, "retractable" to 3.0, "slitted eyes" to 3.0,
    "toe beans" to 3.0, "pink nose" to 3.0, "padded feet" to 3.0,
    "pointy ears" to 3.0,
    // 2.0 – moderately cat physical
    "paw" to 2.0, "paws" to 2.0, "claw" to 2.0, "claws" to 2.0,
    "agile" to 2.0, "lightweight" to 2.0, "fangs" to 2.0,
    // 1.0 – shared physical traits
    "fluffy" to 1.0, "furry" to 1.0, "small" to 1.0, "four legs" to 1.0,
    "coat" to 1.0, "shedding" to 1.0,
    // 0.3-0.5 – near-noise
    "fur" to 0.3, "tail" to 0.5
)

// Anti-cat weighted tokens – species names and species-specific behaviors
private val ANTI_CAT_WEIGHTED = mapOf(
    // Dog breeds – 5.0
    "retriever" to 5.0, "shepherd" to 5.0, "labrador" to 5.0, "poodle" to 5.0,
    "bulldog" to 5.0, "beagle" to 5.0, "rottweiler" to 5.0, "dachshund" to 5.0,
    "boxer" to 5.0, "husky" to 5.0, "dalmatian" to 5.0, "collie" to 5.0,
    "chihuahua" to 5.0, "corgi" to 5.0, "pug" to 5.0, "greyhound" to 5.0,
    "puppy" to 5.0, "dog" to 5.0, "canine" to 5.0,
    // Dog behaviors – 3.0
    "bark" to 3.0, "fetch" to 3.0, "wag" to 3.0, "heel" to 3.0, "roll over" to 3.0,
    "leash" to 3.0, "kennel" to 3.0,
    // Bird species – 5.0
    "parrot" to 5.0, "cockatiel" to 5.0, "parakeet" to 5.0, "macaw" to 5.0,
    "canary" to 5.0, "finch" to 5.0, "cockatoo" to 5.0, "budgie" to 5.0,
    "lovebird" to 5.0, "conure" to 5.0, "toucan" to 5.0, "mynah" to 5.0,
    // Bird behaviors – 3.0
    "tweet" to 3.0, "perch" to 3.0, "preen" to 3.0, "molt" to 3.0,
    "cage" to 3.0, "aviary" to 3.0, "birdcage" to 3.0,
    // Fish – 5.0
    "goldfish" to 5.0, "betta" to 5.0, "guppy" to 5.0, "koi" to 5.0,
    "angelfish" to 5.0, "clownfish" to 5.0, "tetra" to 5.0, "cichlid" to 5.0,
    // Fish context – 3.0
    "aquarium" to 3.0, "fish tank" to 3.0, "gill" to 3.0, "fin" to 3.0,
    // Reptile – 5.0
    "gecko" to 5.0, "iguana" to 5.0, "chameleon" to 5.0, "bearded dragon" to 5.0,
    "corn snake" to 5.0, "ball python" to 5.0, "tortoise" to 5.0, "turtle" to 5.0,
    "lizard" to 5.0, "snake" to 5.0, "reptile" to 5.0,
    // Reptile context – 3.0
    "terrarium" to 3.0, "basking" to 3.0, "vivarium" to 3.0, "heat lamp" to 3.0,
    "slither" to 3.0,
    // Rodent / small mammals – 5.0
    "hamster" to 5.0, "gerbil" to 5.0, "guinea pig" to 5.0, "chinchilla" to 5.0,
    "ferret" to 5.0, "rabbit" to 5.0, "bunny" to 5.0, "rat" to 5.0,
    "(?<!toy )\\bmouse\\b" to 3.0,
    // Rodent context – 3.0
    "wheel" to 3.0, "burrow" to 3.0, "hutch" to 3.0,
    // Farm – 5.0
    "horse" to 5.0, "goat" to 5.0, "sheep" to 5.0, "cow" to 5.0, "pig" to 5.0,
    "chicken" to 5.0, "rooster" to 5.0, "donkey" to 5.0, "llama" to 5.0,
    "alpaca" to 5.0,
    // Farm context – 3.0
    "barn" to 1.0, "stable" to 3.0, "coop" to 3.0, "pasture" to 3.0,
    // Exotic – 5.0
    "hedgehog" to 5.0, "sugar glider" to 5.0, "axolotl" to 5.0, "tarantula" to 5.0,
    "scorpion" to 5.0, "hermit crab" to 5.0, "frog" to 5.0, "toad" to 5.0,
    "newt" to 5.0, "salamander" to 5.0
)

private val BREED_KEYWORDS = listOf(
    "siamese", "persian", "maine coon", "ragdoll", "bengal", "sphynx",
    "birman", "abyssinian", "burmese", "manx", "tabby", "calico",
    "russian blue", "scottish fold", "british shorthair", "american shorthair",
    "himalayan", "savannah", "tonkinese", "devon rex", "cornish rex", "moggy"
)

private val COLOR_KEYWORDS = listOf(
    "black", "white", "orange", "ginger", "gray", "grey", "brown", "cream",
    "tan", "golden", "silver", "blue", "red", "tortoiseshell", "tuxedo",
    "spotted", "striped", "bicolor", "tricolor"
)

private val AGE_PATTERN = Regex("""(\d+)\s+(years?|months?)\s+old""", RegexOption.IGNORE_CASE)
private val AGE_KEYWORDS = listOf("kitten", "young", "adult", "senior", "old", "elderly")

private fun sumWeightedHits(text: String, weightedTokens: Map<String, Double>, useStemming: Boolean = true): Double {
    val lower = text.lowercase()
    return weightedTokens.entries.sumOf { (token, weight) ->
        val matched = when {
            // Regex pattern (contains .*, |, lookaround, or quantifiers)
            token.contains(".*") || token.contains("|") || token.contains("(?") || token.contains("+") ->
                Regex(token, RegexOption.IGNORE_CASE).containsMatchIn(lower)
            // Multi-word phrase – substring match
            token.contains(" ") -> lower.contains(token)
            // Single word
            else -> if (useStemming) {
                // Drop trailing "e" for stem so "pounce" matches "pouncing"
                val stem = if (token.endsWith("e") && token.length > 2) token.dropLast(1) else token
                Regex("""\b${Regex.escape(stem)}\w*\b""").containsMatchIn(lower)
            } else {
                // Exact word boundary – no stemming (avoids "tortoise" matching "tortoiseshell")
                Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(lower)
            }
        }
        if (matched) weight else 0.0
    }
}

fun scoreDescription(text: String): Map<String, Double> {
    val felineScore = sumWeightedHits(text, FELINE_WEIGHTED)
    val behaviorScore = sumWeightedHits(text, BEHAVIOR_WEIGHTED)
    val physicalScore = sumWeightedHits(text, PHYSICAL_WEIGHTED)
    val antiCatScore = sumWeightedHits(text, ANTI_CAT_WEIGHTED, useStemming = false)
    // Scale positive dimensions so low-weight shared tokens (1.0) still reach
    // "medium" thresholds when 2+ match — mirrors the old flat-count × multiplier
    return mapOf(
        "feline_keywords" to minOf(10.0, felineScore * 2.0),
        "behavior_score" to minOf(10.0, behaviorScore * 2.0),
        "physical_score" to minOf(10.0, physicalScore * 2.0),
        "anti_cat_score" to minOf(10.0, antiCatScore)
    )
}

fun extractBreed(text: String): String? {
    val lower = text.lowercase()
    return BREED_KEYWORDS.firstOrNull { lower.contains(it) }
}

fun extractColor(text: String): String? {
    val lower = text.lowercase()
    return COLOR_KEYWORDS.firstOrNull { lower.contains(it) }
}

fun extractAge(text: String): String? {
    val match = AGE_PATTERN.find(text)
    if (match != null) return match.value.lowercase()
    val lower = text.lowercase()
    return AGE_KEYWORDS.firstOrNull { lower.contains(it) }
}

fun buildCatRuleSet(scores: Map<String, Double>): FuzzyRuleSet {
    fun triangularTerm(name: String, a: Double, b: Double, c: Double) =
        MembershipFunction(name = name, type = "triangular", params = listOf(a, b, c))

    val baseInputNames = mutableListOf("feline_keywords", "behavior_score", "physical_score")
    if (scores.containsKey("embedding_score")) {
        baseInputNames.add("embedding_score")
    }

    val catInputVars = baseInputNames.map { varName ->
        LinguisticVariable(
            name = varName,
            min_val = 0.0,
            max_val = 10.0,
            terms = listOf(
                triangularTerm("low", 0.0, 0.0, 2.0),
                triangularTerm("medium", 1.0, 4.0, 7.0),
                triangularTerm("high", 5.0, 10.0, 10.0)
            )
        )
    }

    // Anti-cat uses a lower "high" threshold so even one species name activates suppression
    val antiCatVar = LinguisticVariable(
        name = "anti_cat_score",
        min_val = 0.0,
        max_val = 10.0,
        terms = listOf(
            triangularTerm("low", 0.0, 0.0, 2.0),
            triangularTerm("medium", 1.0, 3.0, 5.0),
            triangularTerm("high", 3.0, 10.0, 10.0)
        )
    )

    val outputVar = LinguisticVariable(
        name = "cat_likelihood",
        min_val = 0.0,
        max_val = 100.0,
        terms = listOf(
            triangularTerm("unlikely", 0.0, 0.0, 30.0),
            triangularTerm("possible", 15.0, 50.0, 85.0),
            triangularTerm("likely", 55.0, 100.0, 100.0)
        )
    )

    val rules = mutableListOf(
        // Positive rules with anti-cat guard
        "IF (feline_keywords IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS likely)",
        "IF (feline_keywords IS medium) AND (behavior_score IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS likely)",
        "IF (feline_keywords IS medium) AND (physical_score IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS likely)",
        "IF (behavior_score IS high) AND (physical_score IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS likely)",
        "IF (feline_keywords IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        "IF (behavior_score IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        "IF (physical_score IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        "IF (feline_keywords IS medium) AND (behavior_score IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        "IF (feline_keywords IS medium) AND (physical_score IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        "IF (behavior_score IS medium) AND (physical_score IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        // Single-dimension rules for behavior/physical-only cases (fixes dead zone)
        "IF (behavior_score IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        "IF (physical_score IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)",
        // Anti-cat suppression rules
        "IF (anti_cat_score IS high) THEN (cat_likelihood IS unlikely)",
        "IF (anti_cat_score IS medium) AND (feline_keywords IS low) THEN (cat_likelihood IS unlikely)",
        "IF (anti_cat_score IS medium) AND (feline_keywords IS medium) THEN (cat_likelihood IS unlikely)",
        // Baseline unlikely
        "IF (feline_keywords IS low) AND (behavior_score IS low) AND (physical_score IS low) THEN (cat_likelihood IS unlikely)"
    )

    // Embedding-based rules (only when embedding model is available)
    if (scores.containsKey("embedding_score")) {
        rules.addAll(listOf(
            "IF (embedding_score IS high) AND (anti_cat_score IS low) THEN (cat_likelihood IS likely)",
            "IF (embedding_score IS medium) AND (anti_cat_score IS low) THEN (cat_likelihood IS possible)"
        ))
    }

    return FuzzyRuleSet(
        linguistic_variables = catInputVars + antiCatVar + outputVar,
        rules = rules,
        inputs = scores
    )
}

// ---------------------------------------------------------------------------
// Application entry point
// ---------------------------------------------------------------------------

fun main() {
    embeddedServer(Netty, port = 8080, host = "0.0.0.0", module = Application::module).start(wait = true)
}

fun Application.module() {
    // Initialize embedding service (model loaded once at startup)
    val embeddingModelPath = System.getenv("EMBEDDING_MODEL_PATH")?.let { Paths.get(it) }
        ?: Thread.currentThread().contextClassLoader.getResource("models/all-MiniLM-L6-v2")?.let { Paths.get(it.toURI()) }

    val embeddingService: EmbeddingService? = if (embeddingModelPath != null) {
        try {
            EmbeddingService(embeddingModelPath).also {
                log.info("EmbeddingService loaded from $embeddingModelPath")
            }
        } catch (e: Exception) {
            log.warn("Failed to load EmbeddingService, embedding scoring disabled: ${e.message}")
            null
        }
    } else {
        log.warn("No embedding model found, embedding scoring disabled")
        null
    }

    val fuzzyService = FuzzyInferenceService()

    install(ContentNegotiation) {
        json(Json { prettyPrint = true })
    }

    install(CallLogging)

    install(StatusPages) {
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled exception", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(error = cause.message ?: "Internal server error")
            )
        }
    }

    routing {
        get("/health") {
            call.respond(mapOf("status" to "ok"))
        }

        /**
         * POST /distill
         *
         * Accepts a FuzzyRuleSet JSON body and forwards it to the Python logic-engine
         * at POST /infer, returning the defuzzified InferenceResult.
         */
        post("/distill") {
            val ruleSet = call.receive<FuzzyRuleSet>()
            call.application.log.info("Received /distill request")

            val outputs = fuzzyService.infer(ruleSet)
            call.respond(HttpStatusCode.OK, InferenceResult(outputs = outputs))
        }

        post("/identify-cat") {
            val request = call.receive<CatIdentifyRequest>()
            call.application.log.info("Received /identify-cat request")

            val scores = scoreDescription(request.description).toMutableMap()

            // Add embedding score if the model is available
            if (embeddingService != null) {
                val textEmbedding = embeddingService.embed(request.description)
                val embeddingScore = embeddingService.scoreAgainstReferences(textEmbedding)
                scores["embedding_score"] = embeddingScore
            }

            val ruleSet = buildCatRuleSet(scores)

            val outputs = fuzzyService.infer(ruleSet)
            val catLikelihood = outputs["cat_likelihood"] ?: 0.0

            val response = CatIdentifyResponse(
                cat_likelihood = catLikelihood,
                is_cat = catLikelihood >= 40.0,
                breed = extractBreed(request.description),
                color = extractColor(request.description),
                age = extractAge(request.description),
                scores = scores
            )

            call.respond(HttpStatusCode.OK, response)
        }
    }
}
