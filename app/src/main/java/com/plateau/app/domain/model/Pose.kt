package com.plateau.app.domain.model

enum class Pose(val key: String, val label: String) {
    FRONT("front", "Frontale"), SIDE("side", "Laterale"), BACK("back", "Dorsale");

    companion object {
        fun from(key: String?): Pose? = entries.firstOrNull { it.key == key }
    }
}
