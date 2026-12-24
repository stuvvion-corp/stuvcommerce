package org.stuvvion.stuvcommerce.stores.application.service

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.DateTimeException
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.outbox.api.EventTypes
import org.stuvvion.stuvcommerce.outbox.api.OutboxApi
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.Currency
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.stores.api.StoreDirectory
import org.stuvvion.stuvcommerce.stores.api.StoreRef
import org.stuvvion.stuvcommerce.stores.application.port.input.ManageStores
import org.stuvvion.stuvcommerce.stores.application.port.input.NewStore
import org.stuvvion.stuvcommerce.stores.application.port.input.StoreChanges
import org.stuvvion.stuvcommerce.stores.application.port.output.StoreRepository
import org.stuvvion.stuvcommerce.stores.domain.model.Store
import org.stuvvion.stuvcommerce.stores.domain.model.StoreStatus

/**
 * Alta y configuración de tiendas. Reglas:
 * - el número de tiendas lo limita la suscripción (`ecommerce.stores.max`), nunca el frontend;
 * - el código es único por organización e inmutable (servirá de subdominio y de referencia estable en integraciones);
 * - cada cambio emite un evento en la misma transacción (outbox).
 */
class StoreService(
    private val repo: StoreRepository,
    private val entitlements: EntitlementsGate,
    private val outbox: OutboxApi,
    private val tx: TransactionRunner,
    private val clock: Clock,
) : ManageStores, StoreDirectory {

    override suspend fun create(organizationId: UUID, input: NewStore): Store {
        val e = entitlements.forOrganization(organizationId)
        if (!e.active) throw EntitlementException("subscription is not active")
        val now = now()
        val store = Store(
            id = UUID.randomUUID(), organizationId = organizationId, code = code(input.code), name = name(input.name), status = StoreStatus.ACTIVE,
            defaultCurrency = currency(input.defaultCurrency), defaultLocale = locale(input.defaultLocale), timezone = zone(input.timezone),
            createdAt = now, updatedAt = now,
        )
        return tx.inTransaction {
            // El conteo y la inserción van en la misma transacción; una carrera entre dos altas simultáneas puede exceder el límite en 1 como máximo,
            // lo que se acepta frente a bloquear la organización entera (se documenta en el registro de riesgos).
            e.storeLimit?.let { max -> if (repo.count(organizationId) >= max) throw EntitlementException("store limit reached ($max)") }
            if (!repo.insert(store)) throw ConflictException("store code already exists")
            outbox.append(organizationId, store.id, EventTypes.STORE_CREATED, event(store))
            store
        }
    }

    override suspend fun update(organizationId: UUID, id: UUID, changes: StoreChanges): Store = tx.inTransaction {
        val cur = get(organizationId, id)
        val next = cur.copy(
            name = changes.name?.let(::name) ?: cur.name,
            defaultCurrency = changes.defaultCurrency?.let(::currency) ?: cur.defaultCurrency,
            defaultLocale = changes.defaultLocale?.let(::locale) ?: cur.defaultLocale,
            timezone = changes.timezone?.let(::zone) ?: cur.timezone,
            status = changes.active?.let { if (it) StoreStatus.ACTIVE else StoreStatus.INACTIVE } ?: cur.status,
        )
        // Las tasas son respecto a la moneda de la tienda: al cambiarla dejan de valer.
            .let { n -> n.copy(displayRates = changes.displayRates?.let { rates(it, n.defaultCurrency) } ?: if (n.defaultCurrency != cur.defaultCurrency) emptyMap() else cur.displayRates) }
        if (next == cur) return@inTransaction cur
        val saved = next.copy(updatedAt = now())
        repo.update(saved)
        outbox.append(organizationId, saved.id, EventTypes.STORE_UPDATED, event(saved))
        saved
    }

    override suspend fun get(organizationId: UUID, id: UUID): Store = repo.find(organizationId, id) ?: throw NotFoundException("store not found")

    override suspend fun list(organizationId: UUID): List<Store> = repo.list(organizationId)

    override suspend fun find(organizationId: UUID, storeId: UUID): StoreRef? = repo.find(organizationId, storeId)?.toRef()
    override suspend fun primary(organizationId: UUID): StoreRef? = repo.list(organizationId).firstOrNull { it.active }?.toRef()
    private fun Store.toRef() = StoreRef(id, code, name, active, defaultCurrency.code, defaultLocale, timezone, displayRates)

    /** PostgreSQL guarda microsegundos: se trunca aquí para que lo devuelto sea exactamente lo persistido. */
    private fun now() = clock.instant().truncatedTo(ChronoUnit.MICROS)
    private fun code(v: String) = v.trim().lowercase().also { if (!CODE.matches(it)) throw InvalidInputException("code must be 2-40 characters: a-z, 0-9 and '-'") }
    private fun name(v: String) = v.trim().also { if (it.isEmpty() || it.length > 120) throw InvalidInputException("name must be 1-120 characters") }
    private fun currency(v: String) = try { Currency(v.trim().uppercase()) } catch (e: IllegalArgumentException) { throw InvalidInputException(e.message ?: "invalid currency") }
    private fun rates(input: Map<String, BigDecimal>, base: Currency): Map<String, BigDecimal> {
        if (input.size > 10) throw InvalidInputException("at most 10 display currencies")
        return input.entries.associate { (code, rate) ->
            val c = currency(code)
            if (c == base) throw InvalidInputException("${c.code} is already the store currency")
            if (rate <= BigDecimal.ZERO || rate > MAX_RATE) throw InvalidInputException("invalid rate for ${c.code}")
            c.code to rate.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().also { if (it.signum() == 0) throw InvalidInputException("invalid rate for ${c.code}") }
        }.toSortedMap()
    }
    private fun locale(v: String) = v.trim().also { if (!LOCALE.matches(it)) throw InvalidInputException("locale must look like 'es' or 'es-EC'") }
    private fun zone(v: String) = v.trim().also {
        try { ZoneId.of(it) } catch (e: DateTimeException) { throw InvalidInputException("unknown timezone") }
    }

    /** Sin datos personales: solo identificadores y configuración. */
    private fun event(s: Store) =
        """{"storeId":"${s.id}","code":"${s.code}","status":"${s.status}","currency":"${s.defaultCurrency.code}","locale":"${s.defaultLocale}"}"""

    private companion object {
        val MAX_RATE = BigDecimal(1_000_000)
        val CODE = Regex("^[a-z0-9][a-z0-9-]{1,39}$")
        val LOCALE = Regex("^[a-z]{2,3}(-[A-Z]{2})?$")
    }
}
