package org.stuvvion.stuvcommerce.catalog.domain.model

import java.util.UUID

data class Category(
    val id: UUID, val organizationId: UUID, val parentId: UUID?, val slug: String, val name: String,
    val description: String, val imageUrl: String?, val position: Int,
)

/** Árbol de categorías de una organización. */
class CategoryTree(categories: List<Category>) {
    private val byId = categories.associateBy { it.id }
    private val children = categories.groupBy { it.parentId }

    /** La categoría y todo lo que cuelga de ella. */
    fun withDescendants(id: UUID): Set<UUID> = buildSet { collect(id, this) }

    /** Niveles desde la raíz hasta [id], incluida. */
    fun depth(id: UUID?): Int = generateSequence(id?.let(byId::get)) { c -> c.parentId?.let(byId::get) }.take(LIMIT).count()

    /** Niveles que ocupa [id] con todo lo que cuelga de ella. */
    fun height(id: UUID): Int = 1 + (children[id]?.maxOf { height(it.id) } ?: 0)

    private fun collect(id: UUID, into: MutableSet<UUID>) { if (into.add(id)) children[id]?.forEach { collect(it.id, into) } }

    companion object { const val MAX_DEPTH = 5; private const val LIMIT = 100 }
}
