package org.stuvvion.stuvcommerce.catalog.adapter.output.persistence

import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.dao.DuplicateKeyException
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.catalog.application.port.output.CatalogDuplicate
import org.stuvvion.stuvcommerce.catalog.application.port.output.CategoryRepository
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull

class R2dbcCategoryRepository(private val db: DatabaseClient) : CategoryRepository {

    override suspend fun list(organizationId: UUID): List<Category> =
        db.sql("SELECT * FROM catalog_category WHERE org_id = :org ORDER BY position, name, id").bind("org", organizationId).map { r, _ ->
            Category(
                r.get("id", UUID::class.java)!!, r.get("org_id", UUID::class.java)!!, r.get("parent_id", UUID::class.java), r.get("slug", String::class.java)!!, r.get("name", String::class.java)!!,
                r.get("description", String::class.java)!!, r.get("image_url", String::class.java), r.get("position", Int::class.javaObjectType)!!,
            )
        }.flow().toList()

    override suspend fun insert(c: Category) =
        write(c, "INSERT INTO catalog_category (id, org_id, parent_id, slug, name, description, image_url, position) VALUES (:id,:org,:parent,:slug,:name,:desc,:img,:pos)")

    override suspend fun update(c: Category) =
        write(c, "UPDATE catalog_category SET parent_id = :parent, slug = :slug, name = :name, description = :desc, image_url = :img, position = :pos WHERE org_id = :org AND id = :id")

    override suspend fun delete(organizationId: UUID, id: UUID): Boolean =
        db.sql("DELETE FROM catalog_category WHERE org_id = :org AND id = :id").bind("org", organizationId).bind("id", id).fetch().awaitRowsUpdated() == 1L

    private suspend fun write(c: Category, sql: String) {
        try {
            db.sql(sql).bind("id", c.id).bind("org", c.organizationId).bindOrNull("parent", c.parentId, UUID::class.java).bind("slug", c.slug).bind("name", c.name)
                .bind("desc", c.description).bindOrNull("img", c.imageUrl, String::class.java).bind("pos", c.position).fetch().awaitRowsUpdated()
        } catch (_: DuplicateKeyException) { throw CatalogDuplicate("slug") }
    }
}
