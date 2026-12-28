package app.morphe.patches.gymrat

import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patches.shared.Constants.COMPATIBILITY_GYMRAT
import java.security.MessageDigest

private const val BUNDLE_PATH = "assets/index.android.bundle"
private const val HERMES_SHA1_SIZE = 20

// Hermes bytecode v98 functions hasActiveEntitlement (0x8638c4) and
// hasEverEntitled (0x8638eb) from GymRat 1.1.6. Each signature is unique in
// the bundle and starts at the function's first instruction.
private val PREMIUM_CHECK_SIGNATURES = listOf(
    hex(
        "8901014501010052da45020101fea03401003b0101004501010203a45d0102" +
            "01330001fe017600"
    ),
    hex(
        "8901014501010052da4502010115913401003b0101004501010203a45d0102" +
            "01330001fe017600"
    )
)

// Hermes bytecode for `function () { return true; }`:
// LoadConstTrue r0; Ret r0. Both entitlement functions are 39 bytes long, so
// pad the unreachable tail with Unreachable opcodes.
private val RETURN_TRUE = hex("95007600" + "00".repeat(35))

// UserProvider initializes isPro, hasEverSubscribed, isSubscriptionHistoryKnown
// and isAdmin with useState(false). The shared LoadConstFalse r3 is patched to
// LoadConstTrue so premium access works even before RevenueCat sync completes.
private val INITIAL_PREMIUM_STATE_SIGNATURE =
    hex("44050802f696036e09050103100a09aa")
private val INITIAL_PREMIUM_STATE_PATCH =
    hex("44050802f695036e09050103100a09aa")

// Initial dumbbell context: {enabled: false, pairIds: null, mode: 'per_dumbbell',
// revision: 0}. The first serialized literal run is FalseTag (length 1); change
// it to TrueTag so enabled defaults to true, including after reset.
private val INITIAL_DUMBBELL_STATE_SIGNATURE =
    hex("210141d33a01007100000000")
private val INITIAL_DUMBBELL_STATE_PATCH =
    hex("110141d33a01007100000000")

// setDumbbellContext begins by reading `a0.enabled ?? current.enabled`. Replace
// that lookup with LoadConstTrue r6; LoadConstNull r1; Jmp 0x1c (padding stays
// unreachable), so enabled is always stored as true while pairIds/mode updates
// keep working.
private val SET_DUMBBELL_CONTEXT_SIGNATURE =
    hex("34020089030145060300df9d9401d10e06013b04020c45060400df9d")
private val SET_DUMBBELL_CONTEXT_PATCH =
    hex("34020089030195069401ae12" + "9401".repeat(8))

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
            replaceUnique(
                bytes = bytes,
                signature = signature,
                replacement = RETURN_TRUE,
                description = "GymRat premium entitlement check"
            )
        }

        replaceUnique(
            bytes = bytes,
            signature = INITIAL_PREMIUM_STATE_SIGNATURE,
            replacement = INITIAL_PREMIUM_STATE_PATCH,
            description = "GymRat initial premium state"
        )

        replaceUnique(
            bytes = bytes,
            signature = INITIAL_DUMBBELL_STATE_SIGNATURE,
            replacement = INITIAL_DUMBBELL_STATE_PATCH,
            description = "GymRat initial dumbbell state"
        )

        replaceUnique(
            bytes = bytes,
            signature = SET_DUMBBELL_CONTEXT_SIGNATURE,
            replacement = SET_DUMBBELL_CONTEXT_PATCH,
            description = "GymRat dumbbell context setter"
        )

        updateHermesSha1(bytes)
        bundle.writeBytes(bytes)
    }
}

private fun replaceUnique(
    bytes: ByteArray,
    signature: ByteArray,
    replacement: ByteArray,
    description: String
) {
    require(replacement.size <= signature.size) {
        "$description replacement is larger than its signature."
    }

    val offset = bytes.findSignature(signature)
    check(offset >= 0) {
        "$description was not found in $BUNDLE_PATH."
    }
    check(bytes.findSignature(signature, offset + 1) < 0) {
        "$description is not unique in $BUNDLE_PATH."
    }

    replacement.copyInto(bytes, offset)
}

private fun updateHermesSha1(bytes: ByteArray) {
    check(bytes.size > HERMES_SHA1_SIZE) { "$BUNDLE_PATH is too small to be a Hermes bundle." }

    val sha1 = MessageDigest.getInstance("SHA-1")
    sha1.update(bytes, 0, bytes.size - HERMES_SHA1_SIZE)
    sha1.digest().copyInto(bytes, bytes.size - HERMES_SHA1_SIZE)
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
