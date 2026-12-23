package org.stuvvion.stuvcommerce.shared.domain

/** Tamaño de cada punto de una serie temporal. Los días son los de Ecuador. */
enum class TimeBucket(val unit: String) {
    HOUR("hour"), DAY("day");

    companion object { const val ZONE = "America/Guayaquil" }
}
