package app.morphe.patches.gymrat

import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patches.shared.Constants.COMPATIBILITY_GYMRAT

private const val BUNDLE_PATH = "assets/index.android.bundle"

// Hermes bytecode v98 functions hasActiveEntitlement (0x8638c4) and
// hasEverEntitled (0x8638eb) from GymRat 1.1.2.1. Each signature is unique in
// the bundle and starts at the function's first instruction.
private val PREMIUM_CHECK_SIGNATURES = listOf(
    hex(
        "890101450101004c7d45020101c8683401003b010100450101026b805d0102" +
            "01330001fe017600"
    ),
    hex(
        "890101450101004c7d4502010175693401003b010100450101026b805d0102" +
            "01330001fe017600"
    )
)

// Hermes bytecode for `function () { return true; }`:
// LoadConstTrue r0; Ret r0
private val RETURN_TRUE = hex("95007600")

@Suppress("unused")
val unlockPremiumPatch = rawResourcePatch(
    name = "Unlock premium",
    description = "Unlocks GymRat Premium features.",
    default = true
) {
    compatibleWith(COMPATIBILITY_GYMRAT)
    execute {
        val bundle = get(BUNDLE_PATH)
        val bytes = bundle.readBytes()

        PREMIUM_CHECK_SIGNATURES.forEach { signature ->
            val offset = bytes.findSignature(signature)
            check(offset >= 0) {
                "GymRat premium entitlement check was not found in $BUNDLE_PATH."
            }
            check(bytes.findSignature(signature, offset + 1) < 0) {
                "GymRat premium entitlement check is not unique in $BUNDLE_PATH."
            }
            RETURN_TRUE.copyInto(bytes, offset)
        }

        bundle.writeBytes(bytes)
    }
}

private fun hex(value: String): ByteArray =
    value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

private fun ByteArray.findSignature(signature: ByteArray, startIndex: Int = 0): Int {
    outer@ for (i in startIndex..(size - signature.size)) {
        for (j in signature.indices) {
            if (this[i + j] != signature[j]) continue@outer
        }
        return i
    }
    return -1
}
