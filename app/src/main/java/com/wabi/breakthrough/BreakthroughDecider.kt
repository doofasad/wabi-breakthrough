package com.wabi.breakthrough

/** What the screening service should do with a call while focus mode is considered. */
enum class BreakthroughAction { RING, SILENCE }

data class BreakthroughDecision(
    val action: BreakthroughAction,
    val reasonCode: String,
    val explanation: String
)

/**
 * Pure decision logic for the spike. Kept free of Android APIs so it can be
 * unit tested on the JVM: rules decide, Android adapters apply.
 */
object BreakthroughDecider {
    const val REPEAT_WINDOW_MS: Long = 3 * 60 * 1000L

    /**
     * Canonical form for matching: digits only, last 10 digits when longer.
     * This makes +91 98765..., 098765... and 98765... compare equal for
     * typical Indian numbers while staying simple and predictable.
     */
    fun canonical(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    fun decide(
        rawNumber: String,
        isVip: Boolean,
        lastCallAtMillis: Long,
        nowMillis: Long,
        focusOn: Boolean,
        repeatWindowMs: Long = REPEAT_WINDOW_MS
    ): BreakthroughDecision {
        if (!focusOn) {
            return BreakthroughDecision(
                BreakthroughAction.RING, "focus_off", "Focus is off, so calls ring normally."
            )
        }
        val number = canonical(rawNumber)
        if (number.isEmpty()) {
            return BreakthroughDecision(
                BreakthroughAction.SILENCE, "withheld", "Withheld number while focus is on."
            )
        }
        if (isVip) {
            return BreakthroughDecision(
                BreakthroughAction.RING, "vip", "VIP caller rings through."
            )
        }
        val sinceLast = nowMillis - lastCallAtMillis
        if (lastCallAtMillis > 0L && sinceLast in 0..repeatWindowMs) {
            return BreakthroughDecision(
                BreakthroughAction.RING, "repeat", "Second call within 3 minutes rings through."
            )
        }
        return BreakthroughDecision(
            BreakthroughAction.SILENCE, "unknown", "Not a VIP and no recent repeat call."
        )
    }
}
