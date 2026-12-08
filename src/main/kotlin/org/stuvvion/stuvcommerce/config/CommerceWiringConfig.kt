package org.stuvvion.stuvcommerce.config

import java.time.Clock
import java.time.Duration
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcProductRepository
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ManagementEntitlementSource
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ManagementUsageReporter
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ServiceTokenProvider
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.UsageReporter
import org.stuvvion.stuvcommerce.entitlements.application.service.CachedEntitlementsGate
import org.stuvvion.stuvcommerce.inventory.adapter.output.persistence.R2dbcStockRepository
import org.stuvvion.stuvcommerce.inventory.application.service.InventoryService
import org.stuvvion.stuvcommerce.orders.adapter.output.persistence.R2dbcOrderRepository
import org.stuvvion.stuvcommerce.orders.application.service.OrderService
import org.stuvvion.stuvcommerce.outbox.adapter.input.scheduler.OutboxRelayScheduler
import org.stuvvion.stuvcommerce.outbox.adapter.output.persistence.R2dbcOutboxRepository
import org.stuvvion.stuvcommerce.outbox.adapter.output.publisher.ManagementUsageEventPublisher
import org.stuvvion.stuvcommerce.outbox.application.service.OutboxService
import org.stuvvion.stuvcommerce.payments.adapter.output.gateway.SandboxPaymentGateway
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcPaymentRepository
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.service.PaymentService
import org.stuvvion.stuvcommerce.saga.adapter.input.scheduler.SagaRecoveryScheduler
import org.stuvvion.stuvcommerce.saga.adapter.output.persistence.R2dbcSagaRepository
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutService
import org.stuvvion.stuvcommerce.saga.application.service.SagaOrchestrator
import org.stuvvion.stuvcommerce.saga.application.service.handler.ChargePaymentHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.CreateOrderHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.CreateShipmentHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.FinalizeHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.ReserveStockHandler
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.R2dbcTransactionRunner
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shipping.adapter.output.persistence.R2dbcShipmentRepository
import org.stuvvion.stuvcommerce.shipping.application.service.ShippingService
import org.stuvvion.stuvcommerce.storefront.adapter.output.persistence.R2dbcStoreKeyRepository
import org.stuvvion.stuvcommerce.storefront.application.service.StoreKeyService

/** Único lugar donde se ensamblan puertos y adaptadores (los contextos no se descubren por escaneo: sus dependencias son explícitas). */
@Configuration
@EnableScheduling
class CommerceWiringConfig {

    @Bean fun clock(): Clock = Clock.systemUTC()
    @Bean fun transactionRunner(op: TransactionalOperator): TransactionRunner = R2dbcTransactionRunner(op)

    // ---- Management (entitlements + uso) ----
    @Bean fun managementWebClient(builder: WebClient.Builder, @Value("\${commerce.management.base-url}") baseUrl: String): WebClient =
        builder.baseUrl(baseUrl.trimEnd('/')).build()

    @Bean fun serviceTokenProvider(
        builder: WebClient.Builder, clock: Clock,
        @Value("\${commerce.management.token-url}") tokenUrl: String,
        @Value("\${commerce.management.client-id}") clientId: String,
        @Value("\${commerce.management.client-secret}") clientSecret: String,
    ) = ServiceTokenProvider(builder.build(), tokenUrl, clientId, clientSecret, clock)

    @Bean fun entitlementsGate(
        web: WebClient, tokens: ServiceTokenProvider, clock: Clock,
        @Value("\${commerce.management.app-key:stuvcommerce}") appKey: String,
        @Value("\${commerce.management.entitlements-ttl:PT2M}") ttl: Duration,
        @Value("\${commerce.management.entitlements-stale-grace:PT15M}") grace: Duration,
    ): EntitlementsGate = CachedEntitlementsGate(ManagementEntitlementSource(web, tokens, appKey), clock, ttl, grace)

    @Bean fun usageReporter(web: WebClient, tokens: ServiceTokenProvider, clock: Clock, @Value("\${commerce.management.app-key:stuvcommerce}") appKey: String): UsageReporter =
        ManagementUsageReporter(web, tokens, appKey, clock)

    // ---- Contextos ----
    @Bean fun catalogService(db: DatabaseClient, gate: EntitlementsGate, clock: Clock) = CatalogService(R2dbcProductRepository(db), gate, clock)
    @Bean fun inventoryService(db: DatabaseClient, tx: TransactionRunner, clock: Clock) = InventoryService(R2dbcStockRepository(db), tx, clock)
    @Bean fun orderService(db: DatabaseClient, tx: TransactionRunner, clock: Clock) = OrderService(R2dbcOrderRepository(db), tx, clock)
    @Bean fun shippingService(db: DatabaseClient, clock: Clock) = ShippingService(R2dbcShipmentRepository(db), clock)
    @Bean fun storeKeyService(db: DatabaseClient, clock: Clock) = StoreKeyService(R2dbcStoreKeyRepository(db), clock)

    @Bean fun paymentGateway(@Value("\${commerce.payments.gateway:sandbox}") kind: String): PaymentGateway {
        require(kind == "sandbox") { "no real payment gateway adapter is installed (commerce.payments.gateway=$kind); implement PaymentGateway" }
        return SandboxPaymentGateway()
    }
    @Bean fun paymentService(gateway: PaymentGateway, db: DatabaseClient, clock: Clock) = PaymentService(gateway, R2dbcPaymentRepository(db), clock)

    // ---- Outbox ----
    @Bean fun outboxService(db: DatabaseClient, usage: UsageReporter, tx: TransactionRunner, clock: Clock) =
        OutboxService(R2dbcOutboxRepository(db), ManagementUsageEventPublisher(usage), tx, clock)
    @Bean fun outboxRelayScheduler(outbox: OutboxService, @Value("\${commerce.outbox.batch-size:20}") batch: Int) = OutboxRelayScheduler(outbox, batch)

    // ---- Saga ----
    @Bean fun sagaOrchestrator(
        db: DatabaseClient, catalog: CatalogService, inventory: InventoryService, orders: OrderService, payments: PaymentService, shipping: ShippingService,
        outbox: OutboxService, tx: TransactionRunner, clock: Clock,
        @Value("\${commerce.saga.max-attempts:8}") maxAttempts: Int,
        @Value("\${commerce.saga.backoff-base:PT2S}") base: Duration,
        @Value("\${commerce.saga.backoff-cap:PT5M}") cap: Duration,
        @Value("\${commerce.saga.lease:PT60S}") lease: Duration,
    ) = SagaOrchestrator(
        R2dbcSagaRepository(db),
        listOf(ReserveStockHandler(inventory), CreateOrderHandler(catalog, orders), ChargePaymentHandler(orders, payments), CreateShipmentHandler(orders, shipping), FinalizeHandler(inventory, orders)),
        outbox, tx, clock, RetryPolicy(maxAttempts, base, cap), lease,
    )

    @Bean fun checkoutService(db: DatabaseClient, orchestrator: SagaOrchestrator, gate: EntitlementsGate, orders: OrderService, clock: Clock) =
        CheckoutService(R2dbcSagaRepository(db), orchestrator, gate, orders, clock)

    @Bean fun sagaRecoveryScheduler(checkout: CheckoutService, @Value("\${commerce.saga.recovery-batch:20}") batch: Int) = SagaRecoveryScheduler(checkout, batch)
}
