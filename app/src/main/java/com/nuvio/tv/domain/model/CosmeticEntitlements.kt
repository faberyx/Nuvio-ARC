package com.nuvio.tv.domain.model

enum class CosmeticEntitlement {
    GOLD_THEME,
    JADE_THEME,
    ROSE_GOLD_THEME,
    ARCTIC_BLUE_THEME,
    GRAPHITE_THEME,
    PROFILE_BACKGROUNDS,
    PROFILE_AVATARS
}

data class CosmeticEntitlements(
    val unlocked: Set<CosmeticEntitlement> = emptySet()
) {
    // Fork modification: the Gold theme (and its launcher icons) are always
    // unlocked here, regardless of supporter/member tier.
    private val forkUnlocked = setOf(CosmeticEntitlement.GOLD_THEME)

    fun includes(entitlement: CosmeticEntitlement): Boolean =
        entitlement in forkUnlocked || entitlement in unlocked

    companion object {
        val None = CosmeticEntitlements()
        val SupporterPreview = CosmeticEntitlements(CosmeticEntitlement.entries.toSet())
    }
}
