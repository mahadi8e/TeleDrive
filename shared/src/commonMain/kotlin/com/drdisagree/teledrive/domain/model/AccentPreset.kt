package com.drdisagree.teledrive.domain.model

/** Foreground colors are independent of the display palette and its surfaces. */
enum class AccentPreset {
    MATCH_THEME,
    OCEAN,
    MINT,
    SUNSET,
    LAVENDER,
    ROSEWOOD,
    NEUTRAL,
    AURORA_GRADIENT,
    SUNSET_GRADIENT,
    BERRY_GRADIENT,
    CUSTOM;

    companion object {
        val DEFAULT_CUSTOM_ARGB: Int = 0xFF62B3FF.toInt()
    }
}
