package org.stuvvion.stuvcommerce.payments.adapter.output.persistence

import java.math.BigDecimal
import java.util.UUID
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.stuvvion.stuvcommerce.payments.application.port.output.NuveiAccountRepository
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcNuveiAccountRepository(private val db: DatabaseClient) : NuveiAccountRepository {

    override suspend fun find(org: UUID): NuveiAccount? =
        db.sql("SELECT * FROM payments_nuvei_account WHERE org_id = :org").bind("org", org).map { r, _ ->
            NuveiAccount(
                r.get("org_id", UUID::class.java)!!, NuveiEnvironment.valueOf(r.get("environment", String::class.java)!!), r.get("app_code", String::class.java)!!,
                r.get("app_key_cipher", String::class.java)!!, r.get("client_app_code", String::class.java)!!, r.get("client_app_key", String::class.java)!!,
                r.get("vat_percent", BigDecimal::class.java)!!, r.get("enabled", Boolean::class.javaObjectType)!!, r.instant("updated_at")!!,
            )
        }.awaitOneOrNull()

    override suspend fun save(account: NuveiAccount) {
        db.sql(
            "INSERT INTO payments_nuvei_account (org_id, environment, app_code, app_key_cipher, client_app_code, client_app_key, vat_percent, enabled, updated_at) " +
                "VALUES (:org,:env,:ac,:ak,:cc,:ck,:vat,:en,:at) ON CONFLICT (org_id) DO UPDATE SET environment = excluded.environment, app_code = excluded.app_code, " +
                "app_key_cipher = excluded.app_key_cipher, client_app_code = excluded.client_app_code, client_app_key = excluded.client_app_key, " +
                "vat_percent = excluded.vat_percent, enabled = excluded.enabled, updated_at = excluded.updated_at",
        ).bind("org", account.organizationId).bind("env", account.environment.name).bind("ac", account.appCode).bind("ak", account.appKeyCipher)
            .bind("cc", account.clientAppCode).bind("ck", account.clientAppKey).bind("vat", account.vatPercent).bind("en", account.enabled).bind("at", account.updatedAt.utc())
            .fetch().awaitRowsUpdated()
    }
}
