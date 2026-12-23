package org.stuvvion.stuvcommerce.catalog.application.service

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.application.port.input.CategoryInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.ManageCategories
import org.stuvvion.stuvcommerce.catalog.application.port.output.CatalogDuplicate
import org.stuvvion.stuvcommerce.catalog.application.port.output.CategoryRepository
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService.Companion.imageUrl
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService.Companion.required
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService.Companion.slug
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.catalog.domain.model.CategoryTree
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class CategoryService(private val repo: CategoryRepository) : ManageCategories {

    override suspend fun list(organizationId: UUID): List<Category> = repo.list(organizationId)

    override suspend fun create(organizationId: UUID, input: CategoryInput): Category {
        val all = repo.list(organizationId)
        if (all.size >= MAX) throw ConflictException("at most $MAX categories")
        requireParent(all, input.parentId)
        if (CategoryTree(all).depth(input.parentId) >= CategoryTree.MAX_DEPTH) throw tooDeep()
        return build(organizationId, UUID.randomUUID(), input).also { save { repo.insert(it) } }
    }

    override suspend fun update(organizationId: UUID, id: UUID, input: CategoryInput): Category {
        val all = repo.list(organizationId)
        if (all.none { it.id == id }) throw NotFoundException("category not found")
        requireParent(all, input.parentId)
        val tree = CategoryTree(all)
        if (input.parentId != null && input.parentId in tree.withDescendants(id)) throw InvalidInputException("a category cannot be inside itself")
        if (tree.depth(input.parentId) + tree.height(id) > CategoryTree.MAX_DEPTH) throw tooDeep()
        return build(organizationId, id, input).also { save { repo.update(it) } }
    }

    override suspend fun delete(organizationId: UUID, id: UUID) {
        if (repo.list(organizationId).any { it.parentId == id }) throw ConflictException("the category has subcategories")
        if (!repo.delete(organizationId, id)) throw NotFoundException("category not found")
    }

    private fun requireParent(all: List<Category>, parent: UUID?) { if (parent != null && all.none { it.id == parent }) throw InvalidInputException("unknown parent category") }
    private fun tooDeep() = InvalidInputException("categories have at most ${CategoryTree.MAX_DEPTH} levels")
    private suspend fun save(write: suspend () -> Unit) = try { write() } catch (_: CatalogDuplicate) { throw ConflictException("slug already exists") }

    private fun build(org: UUID, id: UUID, i: CategoryInput) = Category(
        id, org, i.parentId, slug(i.slug?.trim()?.ifEmpty { null } ?: i.name), required("name", i.name, 120),
        i.description.trim().also { if (it.length > 5000) throw InvalidInputException("description is too long") }, i.imageUrl?.trim()?.ifEmpty { null }?.let(::imageUrl), i.position,
    )

    private companion object { const val MAX = 500 }
}
