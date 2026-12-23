package org.stuvvion.stuvcommerce.shipping.adapter.output.persistence

import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shipping.application.port.output.ShippingRateRepository
import org.stuvvion.stuvcommerce.shipping.domain.model.ShippingRate

class R2dbcShippingRateRepository(private val db: DatabaseClient) : ShippingRateRepository {

    @Suppress("UNCHECKED_CAST")
    override suspend fun list(org: UUID): List<ShippingRate> =
        db.sql("SELECT * FROM shipping_rate WHERE org_id = :org ORDER BY position, price_cents, id").bind("org", org).map { r, _ ->
            fun strings(n: String) = (r.get(n, Array<String>::class.java) as Array<String>).toList()
            fun int(n: String) = r.get(n, Int::class.javaObjectType)
            ShippingRate(
                r.get("id", UUID::class.java)!!, org, r.get("name", String::class.java)!!, r.get("currency", String::class.java)!!.trim(), r.long("price_cents")!!, r.long("free_from_cents"),
                strings("countries"), strings("cities"), int("min_days"), int("max_days"), r.get("active", Boolean::class.javaObjectType)!!, int("position")!!, r.instant("created_at")!!,
            )
        }.flow().toList()

    override suspend fun insert(r: ShippingRate) = write(
        r, "INSERT INTO shipping_rate (id, org_id, name, currency, price_cents, free_from_cents, countries, cities, min_days, max_days, active, position, created_at) " +
            "VALUES (:id,:org,:n,:cur,:p,:free,:countries,:cities,:min,:max,:act,:pos,:at)",
    ) { it.bind("at", r.createdAt.utc()) }

    override suspend fun update(r: ShippingRate) = write(
        r, "UPDATE shipping_rate SET name = :n, currency = :cur, price_cents = :p, free_from_cents = :free, countries = :countries, cities = :cities, min_days = :min, max_days = :max, " +
            "active = :act, position = :pos WHERE org_id = :org AND id = :id",
    ) { it }

    private suspend fun write(r: ShippingRate, sql: String, more: (DatabaseClient.GenericExecuteSpec) -> DatabaseClient.GenericExecuteSpec) {
        db.sql(sql).bind("id", r.id).bind("org", r.organizationId).bind("n", r.name).bind("cur", r.currency).bind("p", r.priceCents).bindOrNull("free", r.freeFromCents, Long::class.javaObjectType)
            .bind("countries", r.countries.toTypedArray()).bind("cities", r.cities.toTypedArray()).bindOrNull("min", r.minDays, Int::class.javaObjectType).bindOrNull("max", r.maxDays, Int::class.javaObjectType)
            .bind("act", r.active).bind("pos", r.position).let(more).fetch().awaitRowsUpdated()
    }
}
