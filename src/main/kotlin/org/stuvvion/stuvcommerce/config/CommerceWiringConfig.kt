package org.stuvvion.stuvcommerce.config

import org.stuvvion.stuvcommerce.customers.adapter.output.persistence.R2dbcTradeRepository
import org.stuvvion.stuvcommerce.customers.application.service.TradeService
import org.stuvvion.stuvcommerce.catalog.adapter.output.s3.S3PhotoStorage
import org.stuvvion.stuvcommerce.catalog.application.service.PhotoService
import java.time.Clock
import java.time.Duration
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.client.reactive.ReactorClientHttpConnector
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.transaction.reactive.TransactionalOperator
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcCategoryRepository
import org.stuvvion.stuvcommerce.catalog.application.service.CategoryService
import org.stuvvion.stuvcommerce.orders.application.service.FulfillmentService
import org.stuvvion.stuvcommerce.giftcards.application.service.GiftCardService
import org.stuvvion.stuvcommerce.giftcards.adapter.output.persistence.R2dbcGiftCardRepository
import org.stuvvion.stuvcommerce.promotions.adapter.output.persistence.R2dbcDiscountRepository
import org.stuvvion.stuvcommerce.promotions.application.service.DiscountService
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutPricer
import org.stuvvion.stuvcommerce.shipping.adapter.output.persistence.R2dbcShippingRateRepository
import org.stuvvion.stuvcommerce.carts.adapter.output.persistence.R2dbcCartRepository
import org.stuvvion.stuvcommerce.carts.application.service.CartService
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcProductRepository
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService
import org.stuvvion.stuvcommerce.carts.adapter.input.scheduler.CartReminderScheduler
import org.stuvvion.stuvcommerce.customers.adapter.output.persistence.R2dbcCustomerRepository
import org.stuvvion.stuvcommerce.customers.adapter.output.security.BcryptPasswordHasher
import org.stuvvion.stuvcommerce.customers.application.service.CustomerService
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ManagementEntitlementSource
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ManagementUsageReporter
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ServiceTokenProvider
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.UsageReporter
import org.stuvvion.stuvcommerce.entitlements.application.service.CachedEntitlementsGate
import org.stuvvion.stuvcommerce.inventory.adapter.output.persistence.R2dbcStockRepository
import org.stuvvion.stuvcommerce.inventory.application.service.InventoryService
import org.stuvvion.stuvcommerce.invoicing.adapter.input.scheduler.InvoiceScheduler
import org.stuvvion.stuvcommerce.invoicing.adapter.output.einvoicing.EinvoicingHttpIssuer
import org.stuvvion.stuvcommerce.invoicing.adapter.output.einvoicing.ManagementOrganizationTokens
import org.stuvvion.stuvcommerce.invoicing.adapter.output.persistence.R2dbcInvoicingRepository
import org.stuvvion.stuvcommerce.invoicing.application.port.output.DisabledInvoiceIssuer
import org.stuvvion.stuvcommerce.invoicing.application.service.InvoicingService
import tools.jackson.databind.ObjectMapper
import org.stuvvion.stuvcommerce.notifications.adapter.input.scheduler.MailScheduler
import org.stuvvion.stuvcommerce.notifications.adapter.output.mail.ResendMailSender
import org.stuvvion.stuvcommerce.notifications.adapter.output.persistence.R2dbcMailRepository
import org.stuvvion.stuvcommerce.notifications.application.service.NotificationService
import org.stuvvion.stuvcommerce.observability.adapter.input.scheduler.RequestLogScheduler
import org.stuvvion.stuvcommerce.observability.adapter.input.web.filter.RequestLogFilter
import org.stuvvion.stuvcommerce.observability.adapter.output.persistence.R2dbcRequestLogRepository
import org.stuvvion.stuvcommerce.observability.application.service.ObservabilityService
import org.stuvvion.stuvcommerce.observability.application.service.RequestLogBuffer
import org.stuvvion.stuvcommerce.orders.adapter.output.persistence.R2dbcOrderRepository
import org.stuvvion.stuvcommerce.orders.application.service.OrderService
import org.stuvvion.stuvcommerce.outbox.adapter.input.scheduler.OutboxRelayScheduler
import org.stuvvion.stuvcommerce.outbox.adapter.output.persistence.R2dbcOutboxRepository
import org.stuvvion.stuvcommerce.outbox.adapter.output.publisher.ManagementUsageEventPublisher
import org.stuvvion.stuvcommerce.outbox.application.service.OutboxService
import org.stuvvion.stuvcommerce.payments.adapter.output.gateway.ManagementConnectorCatalog
import org.stuvvion.stuvcommerce.payments.adapter.output.gateway.SandboxPaymentGateway
import org.stuvvion.stuvcommerce.payments.adapter.output.gateway.StuvpaymentsGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.IntegrationDirectory
import org.stuvvion.stuvcommerce.payments.application.service.IntegrationService
import org.stuvvion.stuvcommerce.payments.adapter.output.nuvei.NuveiPaymentGateway
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcNuveiAccountRepository
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcPaymentHealth
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcPaymentRepository
import org.stuvvion.stuvcommerce.payments.adapter.output.security.AesGcmSecretCipher
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerifier
import org.stuvvion.stuvcommerce.payments.application.service.NuveiAccountService
import org.stuvvion.stuvcommerce.payments.application.service.PaymentResolutionService
import org.stuvvion.stuvcommerce.payments.application.service.PaymentService
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment
import org.stuvvion.stuvcommerce.saga.adapter.input.scheduler.SagaRecoveryScheduler
import org.stuvvion.stuvcommerce.saga.adapter.output.persistence.R2dbcCheckoutHealth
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
import org.stuvvion.stuvcommerce.stores.adapter.output.persistence.R2dbcStoreRepository
import org.stuvvion.stuvcommerce.stores.application.service.StoreService
import reactor.netty.http.client.HttpClient

/** Único lugar donde se ensamblan puertos y adaptadores (los contextos no se descubren por escaneo: sus dependencias son explícitas). */
@Configuration
@EnableScheduling
class CommerceWiringConfig {

    @Bean fun clock(): Clock = Clock.systemUTC()
    @Bean fun transactionRunner(op: TransactionalOperator): TransactionRunner = R2dbcTransactionRunner(op)

    // ---- Management (entitlements + uso) ----
    @Bean fun managementWebClient(builder: WebClient.Builder, @Value("\${stuvcommerce.management.base-url}") baseUrl: String): WebClient =
        builder.baseUrl(baseUrl.trimEnd('/')).build()

    @Bean fun serviceTokenProvider(
        builder: WebClient.Builder, clock: Clock,
        @Value("\${stuvcommerce.management.token-url}") tokenUrl: String,
        @Value("\${stuvcommerce.management.client-id}") clientId: String,
        @Value("\${stuvcommerce.management.client-secret}") clientSecret: String,
    ) = ServiceTokenProvider(builder.build(), tokenUrl, clientId, clientSecret, clock)

    @Bean fun entitlementsGate(
        web: WebClient, tokens: ServiceTokenProvider, clock: Clock,
        @Value("\${stuvcommerce.management.app-key:stuvcommerce}") appKey: String,
        @Value("\${stuvcommerce.management.entitlements-ttl:PT2M}") ttl: Duration,
        @Value("\${stuvcommerce.management.entitlements-stale-grace:PT15M}") grace: Duration,
    ): EntitlementsGate = CachedEntitlementsGate(ManagementEntitlementSource(web, tokens, appKey), clock, ttl, grace)

    @Bean fun usageReporter(web: WebClient, tokens: ServiceTokenProvider, clock: Clock, @Value("\${stuvcommerce.management.app-key:stuvcommerce}") appKey: String): UsageReporter =
        ManagementUsageReporter(web, tokens, appKey, clock)

    // ---- Contextos ----
    @Bean fun catalogService(db: DatabaseClient, inventory: InventoryService, gate: EntitlementsGate, tx: TransactionRunner, clock: Clock) =
        CatalogService(R2dbcProductRepository(db), R2dbcCategoryRepository(db), inventory, gate, tx, clock)
    @Bean fun categoryService(db: DatabaseClient) = CategoryService(R2dbcCategoryRepository(db))
    @Bean fun inventoryService(db: DatabaseClient, tx: TransactionRunner, clock: Clock) = InventoryService(R2dbcStockRepository(db), tx, clock)
    @Bean fun orderService(db: DatabaseClient, notifications: NotificationService, invoicing: InvoicingService, tx: TransactionRunner, clock: Clock) = OrderService(R2dbcOrderRepository(db), notifications, invoicing, tx, clock)
    @Bean fun shippingService(db: DatabaseClient, clock: Clock) = ShippingService(R2dbcShipmentRepository(db), R2dbcShippingRateRepository(db), clock)
    @Bean fun discountService(db: DatabaseClient, tx: TransactionRunner, clock: Clock) = DiscountService(R2dbcDiscountRepository(db), tx, clock)
    @Bean fun giftCardService(db: DatabaseClient, tx: TransactionRunner, clock: Clock) = GiftCardService(R2dbcGiftCardRepository(db), tx, clock)
    @Bean fun fulfillmentService(db: DatabaseClient, shipping: ShippingService, payments: PaymentService, inventory: InventoryService, notifications: NotificationService, invoicing: InvoicingService, tx: TransactionRunner, clock: Clock, giftCards: GiftCardService, trade: TradeService) =
        FulfillmentService(R2dbcOrderRepository(db), shipping, payments, inventory, notifications, invoicing, tx, clock, giftCards, trade)
    @Bean fun storeService(db: DatabaseClient, gate: EntitlementsGate, outbox: OutboxService, tx: TransactionRunner, clock: Clock) =
        StoreService(R2dbcStoreRepository(db), gate, outbox, tx, clock)
    @Bean fun storeKeyService(db: DatabaseClient, stores: StoreService, clock: Clock) = StoreKeyService(R2dbcStoreKeyRepository(db), stores, clock)

    @Bean fun customerService(db: DatabaseClient, tx: TransactionRunner, clock: Clock, notifications: NotificationService) =
        CustomerService(R2dbcCustomerRepository(db), BcryptPasswordHasher(), tx, clock, notifications)
    @Bean fun tradeService(db: DatabaseClient, tx: TransactionRunner, clock: Clock) = TradeService(R2dbcTradeRepository(db), R2dbcCustomerRepository(db), tx, clock)
    @Bean fun cartService(db: DatabaseClient, catalog: CatalogService, inventory: InventoryService, customers: CustomerService, stores: StoreService, tx: TransactionRunner, clock: Clock, notifications: NotificationService) =
        CartService(R2dbcCartRepository(db), catalog, inventory, customers, stores, tx, clock, notifications)
    @Bean fun cartReminderScheduler(carts: CartService) = CartReminderScheduler(carts)

    // ---- Pagos: `sandbox` no cobra; `nuvei` cobra con la cuenta de cada comercio y exige la clave que cifra sus credenciales ----
    @Bean fun paymentsBackend(
        db: DatabaseClient, builder: WebClient.Builder, clock: Clock,
        @Value("\${stuvcommerce.payments.gateway:sandbox}") kind: String,
        @Value("\${stuvcommerce.payments.credentials-key:}") credentialsKey: String,
        @Value("\${stuvcommerce.payments.nuvei.test-url}") testUrl: String,
        @Value("\${stuvcommerce.payments.nuvei.live-url}") liveUrl: String,
        @Value("\${stuvcommerce.payments.stuvpayments-url:}") stuvpaymentsUrl: String,
        tokens: ServiceTokenProvider,
    ): PaymentsBackend {
        val accounts = R2dbcNuveiAccountRepository(db)
        return when (kind) {
            "sandbox" -> SandboxPaymentGateway().let { PaymentsBackend(it, it, NuveiAccountService(accounts, null, clock)) }
            "nuvei" -> {
                val cipher = AesGcmSecretCipher(credentialsKey)
                val gateway = NuveiPaymentGateway(paymentWebClient(builder), accounts, cipher, mapOf(NuveiEnvironment.TEST to testUrl, NuveiEnvironment.LIVE to liveUrl), clock)
                PaymentsBackend(gateway, gateway, NuveiAccountService(accounts, cipher, clock))
            }
            "stuvpayments" -> {
                require(stuvpaymentsUrl.startsWith("http")) { "stuvcommerce.payments.stuvpayments-url is required" }
                val gateway = StuvpaymentsGateway(paymentWebClient(builder), stuvpaymentsUrl, tokens::token)
                PaymentsBackend(gateway, gateway, NuveiAccountService(accounts, null, clock, gateway::ready), gateway)
            }
            else -> throw IllegalArgumentException("unknown payment gateway (stuvcommerce.payments.gateway=$kind): use sandbox, nuvei or stuvpayments")
        }
    }

    /** Reactor Netty reenvía por su cuenta una petición si la conexión se corta: con un cobro eso podría duplicarlo. */
    private fun paymentWebClient(builder: WebClient.Builder): WebClient =
        builder.clone().clientConnector(ReactorClientHttpConnector(HttpClient.create().disableRetry(true))).build()

    class PaymentsBackend(val gateway: PaymentGateway, val webhooks: WebhookVerifier, val accounts: NuveiAccountService, val integrations: IntegrationDirectory? = null)

    @Bean fun integrationService(backend: PaymentsBackend, web: WebClient, tokens: ServiceTokenProvider) =
        IntegrationService(backend.integrations, ManagementConnectorCatalog(web, tokens::token))
    @Bean fun nuveiAccountService(backend: PaymentsBackend): NuveiAccountService = backend.accounts
    @Bean fun paymentService(backend: PaymentsBackend, db: DatabaseClient, clock: Clock) = PaymentService(backend.gateway, R2dbcPaymentRepository(db), clock)
    @Bean fun paymentResolutionService(backend: PaymentsBackend, payments: PaymentService, checkout: CheckoutService, db: DatabaseClient, clock: Clock) =
        PaymentResolutionService(payments, R2dbcPaymentRepository(db), backend.gateway, backend.webhooks, checkout, clock)

    // ---- Correos de los pedidos: sin clave de Resend o sin remitente no se envía ni se guarda nada ----
    @Bean fun notificationService(
        db: DatabaseClient, builder: WebClient.Builder, stores: StoreService, clock: Clock,
        @Value("\${stuvcommerce.mail.api-url}") apiUrl: String, @Value("\${stuvcommerce.mail.resend-api-key:}") apiKey: String, @Value("\${stuvcommerce.mail.from:}") from: String,
    ) = NotificationService(R2dbcMailRepository(db), ResendMailSender(builder.clone().baseUrl(apiUrl).build(), apiKey, from), stores, clock)
    @Bean fun mailScheduler(notifications: NotificationService, @Value("\${stuvcommerce.mail.batch-size:10}") batch: Int) = MailScheduler(notifications, batch)

    // ---- Factura electrónica: sin URL o sin la cuenta de servicio propia, apagada ----
    @Bean fun invoicingService(
        db: DatabaseClient, builder: WebClient.Builder, json: ObjectMapper, clock: Clock,
        @Value("\${stuvcommerce.invoicing.url:}") url: String,
        @Value("\${stuvcommerce.invoicing.client-id:}") clientId: String, @Value("\${stuvcommerce.invoicing.client-secret:}") clientSecret: String,
        @Value("\${stuvcommerce.management.base-url}") managementUrl: String, @Value("\${stuvcommerce.management.token-url}") tokenUrl: String,
    ): InvoicingService {
        val issuer = if (url.isBlank() || clientId.isBlank() || clientSecret.isBlank()) DisabledInvoiceIssuer else {
            val serviceToken = ServiceTokenProvider(builder.clone().build(), tokenUrl, clientId, clientSecret, clock)
            val tokens = ManagementOrganizationTokens(builder.clone().baseUrl(managementUrl).build()) { serviceToken.token(it) }
            val web = builder.clone().baseUrl(url.trimEnd('/')).codecs { it.defaultCodecs().maxInMemorySize(1024 * 1024) }.build()
            EinvoicingHttpIssuer(web, tokens, json)
        }
        return InvoicingService(R2dbcInvoicingRepository(db, json), issuer, clock)
    }
    @Bean fun invoiceScheduler(invoicing: InvoicingService, @Value("\${stuvcommerce.invoicing.batch-size:10}") batch: Int) = InvoiceScheduler(invoicing, batch)

    // ---- Outbox ----
    @Bean fun outboxService(db: DatabaseClient, usage: UsageReporter, tx: TransactionRunner, clock: Clock) =
        OutboxService(R2dbcOutboxRepository(db), ManagementUsageEventPublisher(usage), tx, clock)
    @Bean fun outboxRelayScheduler(outbox: OutboxService, @Value("\${stuvcommerce.outbox.batch-size:20}") batch: Int) = OutboxRelayScheduler(outbox, batch)

    // ---- Saga ----
    @Bean fun sagaOrchestrator(
        db: DatabaseClient, inventory: InventoryService, orders: OrderService, payments: PaymentService, shipping: ShippingService,
        carts: CartService, customers: CustomerService, promotions: DiscountService, giftCards: GiftCardService, trade: TradeService,
        outbox: OutboxService, tx: TransactionRunner, clock: Clock,
        @Value("\${stuvcommerce.saga.max-attempts:8}") maxAttempts: Int,
        @Value("\${stuvcommerce.saga.backoff-base:PT2S}") base: Duration,
        @Value("\${stuvcommerce.saga.backoff-cap:PT5M}") cap: Duration,
        @Value("\${stuvcommerce.saga.lease:PT60S}") lease: Duration,
    ) = SagaOrchestrator(
        R2dbcSagaRepository(db),
        listOf(ReserveStockHandler(inventory, carts, promotions, giftCards, trade), CreateOrderHandler(orders), ChargePaymentHandler(orders, payments), CreateShipmentHandler(orders, shipping), FinalizeHandler(inventory, orders, carts, customers)),
        outbox, tx, clock, RetryPolicy(maxAttempts, base, cap), lease,
    )

    @Bean fun checkoutService(
        db: DatabaseClient, orchestrator: SagaOrchestrator, gate: EntitlementsGate, orders: OrderService, payments: PaymentService,
        carts: CartService, customers: CustomerService, catalog: CatalogService, shipping: ShippingService, promotions: DiscountService, invoicing: InvoicingService, tx: TransactionRunner, clock: Clock, giftCards: GiftCardService, trade: TradeService,
    ) = CheckoutService(R2dbcSagaRepository(db), orchestrator, gate, orders, payments, carts, customers, catalog, promotions, CheckoutPricer(shipping, promotions, giftCards), invoicing, tx, clock, giftCards, trade)

    @Bean fun sagaRecoveryScheduler(checkout: CheckoutService, @Value("\${stuvcommerce.saga.recovery-batch:20}") batch: Int) = SagaRecoveryScheduler(checkout, batch)

    // ---- Fotos ----
    @Bean fun photoStorage(@Value("\${stuvcommerce.media.bucket:}") bucket: String, @Value("\${stuvcommerce.media.region:us-east-1}") region: String) =
        S3PhotoStorage(bucket, region)
    @Bean fun photoService(storage: S3PhotoStorage, gate: EntitlementsGate, @Value("\${stuvcommerce.media.public-url:}") publicUrl: String) =
        PhotoService(storage, gate, publicUrl)

    // ---- Observabilidad ----
    @Bean fun paymentHealth(db: DatabaseClient) = R2dbcPaymentHealth(db)
    @Bean fun requestLogBuffer(db: DatabaseClient) = RequestLogBuffer(R2dbcRequestLogRepository(db))
    @Bean fun requestLogFilter(buffer: RequestLogBuffer, clock: Clock) = RequestLogFilter(buffer, clock)
    @Bean fun requestLogScheduler(buffer: RequestLogBuffer, clock: Clock, @Value("\${stuvcommerce.observability.retention:P60D}") retention: Duration) =
        RequestLogScheduler(buffer, retention, clock)
    @Bean fun observabilityService(db: DatabaseClient, health: R2dbcPaymentHealth, payments: PaymentService, clock: Clock) =
        ObservabilityService(R2dbcRequestLogRepository(db), R2dbcCheckoutHealth(db), health, payments, clock)
}
