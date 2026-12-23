package org.stuvvion.stuvcommerce.shared.domain

import java.text.Normalizer

private val MARKS = Regex("\\p{M}+")
private val NOT_SLUG = Regex("[^a-z0-9]+")

/** Sin tildes ni mayúsculas ni espacios repetidos, para comparar y buscar: "  Guayaquíl " → "guayaquil". */
fun String.folded(): String = Normalizer.normalize(this, Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim().replace(Regex("\\s+"), " ")

/** "Café Molido 500 g" → "cafe-molido-500-g". Vacío si no queda ninguna letra ni número. */
fun String.slugified(): String = folded().replace(NOT_SLUG, "-").trim('-').take(120).trimEnd('-')
