package com.wabi.breakthrough

import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Spike call screening. Runs before the phone rings, so it can apply the
 * decision for THIS call:
 * - RING    -> allow the call normally.
 * - SILENCE -> disallow it (no ring), do not reject outright (caller can
 *              reach voicemail), keep the call log and missed-call notice.
 *
 * The pure rule lives in BreakthroughDecider; this class only reads state,
 * records the call, logs the evidence, and responds.
 */
class BreakthroughCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val store = BreakthroughStore(this)
        val rawNumber = callDetails.handle?.schemeSpecificPart?.toString().orEmpty()
        val now = System.currentTimeMillis()

        val decision = BreakthroughDecider.decide(
            rawNumber = rawNumber,
            isVip = store.isVip(rawNumber),
            lastCallAtMillis = store.lastCallAt(rawNumber),
            nowMillis = now,
            focusOn = store.focusOn
        )

        // Record AFTER deciding, so a second call can see the first call.
        store.recordCall(rawNumber, now)
        store.appendLog(
            BreakthroughLogEntry(
                timeMillis = now,
                numberDisplay = rawNumber.ifBlank { "Withheld" },
                source = "call screening",
                actionLabel = decision.action.name,
                reason = "${decision.reasonCode} - ${decision.explanation}"
            )
        )

        val silence = decision.action == BreakthroughAction.SILENCE
        val response = CallResponse.Builder()
            .setDisallowCall(silence)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)
    }
}
