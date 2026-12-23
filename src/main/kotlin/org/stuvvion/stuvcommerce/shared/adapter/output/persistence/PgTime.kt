package org.stuvvion.stuvcommerce.shared.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import org.springframework.r2dbc.core.DatabaseClient

/** Las columnas son `timestamptz`: R2DBC las trabaja como OffsetDateTime. */
fun Instant.utc(): OffsetDateTime = atOffset(ZoneOffset.UTC)

fun Readable.instant(name: String): Instant? = get(name, OffsetDateTime::class.java)?.toInstant()

fun Readable.long(name: String): Long? = get(name, Long::class.javaObjectType)

/** Bind nulo-seguro: R2DBC exige el tipo al enlazar NULL. */
fun <T : Any> DatabaseClient.GenericExecuteSpec.bindOrNull(name: String, value: T?, type: Class<T>): DatabaseClient.GenericExecuteSpec =
    if (value == null) bindNull(name, type) else bind(name, value)
