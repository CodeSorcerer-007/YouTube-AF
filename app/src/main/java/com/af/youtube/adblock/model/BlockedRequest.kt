package com.af.youtube.adblock.model

data class BlockedRequest(
    val id: Long = System.nanoTime(),
    val url: String,
    val domain: String,
    val resourceType: ResourceType,
    val matchedRule: String,
    val category: BlockCategory,
    val hitCount: Int = 1,
    val timestamp: Long = System.currentTimeMillis()
)

enum class BlockCategory {
    ADVERTISEMENT,
    TRACKER_TELEMETRY,
    MALICIOUS_SCRIPT,
    COSMETIC_ELEMENT
}

data class EvaluationResult(
    val isBlocked: Boolean,
    val matchedRule: AdBlockRule.NetworkRule? = null,
    val category: BlockCategory = BlockCategory.ADVERTISEMENT,
    val reason: String? = null
) {
    companion object {
        val ALLOWED = EvaluationResult(isBlocked = false)
        fun blocked(rule: AdBlockRule.NetworkRule, category: BlockCategory, reason: String) =
            EvaluationResult(isBlocked = true, matchedRule = rule, category = category, reason = reason)
    }
}
