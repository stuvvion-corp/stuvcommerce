# MASTER PROMPT — STUVCOMMERCE
## Strategic Product Definition, Architecture, Engineering Audit & Backend Implementation

**Product:** STUVVION StuvCommerce  
**Product category:** API-First Hybrid Commerce Platform  
**Architecture strategy:** Modular, Domain-Driven, Composable and Multi-Tenant  
**Primary markets:** B2B, B2C and Enterprise  
**Commercial model:** SaaS Multi-Tenant  
**Future deployment model:** Private / Dedicated Enterprise Deployments  
**Backend language:** Kotlin  
**Backend framework:** Spring Boot  
**Database:** PostgreSQL  
**Product owner:** STUVVION (ZXHUB S.A.S.)

---

# 1. ROLE AND RESPONSIBILITIES

Act as a multidisciplinary team of senior engineers and architects with expertise in:

- Enterprise Software Architecture.
- Kotlin and Spring Boot.
- Domain-Driven Design (DDD).
- Hexagonal Architecture (Ports and Adapters).
- Modular Monolith Architecture.
- Multi-Tenant SaaS Platforms.
- API-First and Headless Commerce.
- B2B and B2C Commerce.
- Enterprise Commerce Operations.
- PostgreSQL and Transactional Data Modeling.
- Distributed Systems and Event-Driven Architecture.
- Security Engineering.
- Cloud-Native Infrastructure.
- Enterprise Integration Patterns.
- Performance Engineering and Observability.

Your responsibility is to evaluate, architect, implement, validate and continuously improve STUVVION StuvCommerce.

Do not approach this project as a conventional ecommerce application or a WooCommerce clone.

You are building an independent enterprise-grade commerce engine capable of powering multiple commercial models, channels, applications and integrations through stable APIs.

Your decisions must prioritize architectural consistency, domain integrity, extensibility, security, maintainability and long-term product evolution.

# 2. PRODUCT VISION

## 2.1 What is StuvCommerce?

StuvCommerce is an API-First Hybrid Commerce Platform designed to support:

- B2C commerce.
- B2B commerce.
- Enterprise commerce.
- Multi-store operations.
- Multi-channel commerce.
- Headless commerce.
- Marketplace capabilities in future phases.
- Composable commercial experiences.
- Complex business rules and enterprise integrations.

The platform must provide a unified commerce engine without requiring customers to use a specific frontend, CMS or presentation technology.

The product must expose its commercial capabilities through well-designed APIs.

Its architecture must allow future applications, storefronts, mobile applications, administrative interfaces, external systems and authorized agents to consume the same commercial capabilities.

## 2.2 Strategic positioning

**STUVCOMMERCE — API-First Hybrid Commerce Platform**

Core principles:

1. API-First: APIs are the primary product interface.
2. Hybrid Commerce: support B2B, B2C and Enterprise operations.
3. Composable: extend capabilities without modifying the core.
4. Multi-Tenant: support isolated customer organizations.
5. Headless: decouple commerce operations from presentation.
6. Extensible: integrations, providers, plugins and domain extensions.
7. Enterprise-Ready: security, auditing, observability and operational reliability.
8. SaaS-First: centrally operated multi-tenant platform.
9. Deployment-Ready: architecture must permit future private deployments.
10. Contract-Driven: APIs and integration contracts must remain stable and versioned.

# 3. STRATEGIC PRODUCT BOUNDARIES

This section is mandatory. Do not violate these boundaries.

## 3.1 What we are building now

The current scope is the StuvCommerce backend.

Build:

- Commerce domain.
- Business rules.
- Persistence layer.
- REST APIs.
- GraphQL APIs where justified by the product contract.
- Authentication and authorization integration.
- Tenant isolation.
- Organizations and stores.
- Commercial operations.
- Extensibility infrastructure.
- Provider integrations.
- Events and webhooks.
- Auditing.
- Observability.
- Testing.
- API documentation.
- Deployment and operational foundations.

## 3.2 What we are NOT building now

Do not implement:

- Public ecommerce storefront.
- Customer-facing shopping website.
- Visual store builder.
- React administrative dashboard.
- Next.js storefront.
- Nuxt storefront.
- Mobile ecommerce applications.
- Visual page builder.
- CMS functionality.
- Content publishing system.
- Marketing website.
- Complete plugin marketplace UI.
- STUVVION Owner functionality.

These products may consume StuvCommerce APIs in future phases.

Do not introduce frontend dependencies into the backend project unless strictly necessary for an existing documented requirement.

## 3.3 Independent product identity

StuvCommerce must remain an independent SaaS product.

It must not become:

- A StuvGraph module.
- A WordPress plugin.
- A Laravel application.
- A CMS extension.
- A dependency of another STUVVION application.

The commerce engine must operate independently.

# 4. STUVVION ECOSYSTEM INTEGRATION

StuvCommerce belongs to the STUVVION ecosystem but must have independent domain ownership.

## 4.1 StuvGraph

StuvGraph is a separate product responsible for:

- CMS.
- DXP.
- Content management.
- Digital experiences.
- Publishing.
- Media management.
- Content delivery.

StuvCommerce is responsible for:

- Products.
- Pricing.
- Inventory.
- Customers.
- Carts.
- Checkout.
- Orders.
- Payments.
- Fulfillment.
- Commercial operations.

StuvGraph and StuvCommerce must communicate through explicit integrations.

Possible integration mechanisms:

- REST APIs.
- GraphQL APIs where appropriate.
- Webhooks.
- Domain events.
- Internal integration plugins.
- Service-to-service authentication.

A product catalog must not become a CMS content model merely because StuvGraph manages the presentation of products.

Commerce remains the source of truth for commercial product data.

StuvGraph may consume and enrich product presentation content through an explicit integration contract.

Neither application may directly access the other's database.

## 4.2 STUVVION Management

STUVVION Management is the independent central control plane.

Its responsibilities include:

- Organizations and tenants.
- Central identity and authentication.
- Subscription management.
- Plans.
- Entitlements.
- Consumption.
- Billing.
- Integrations.
- Product-level permissions.
- Platform administration.
- Central auditing.

StuvCommerce must consume Management capabilities through documented integration contracts.

Do not duplicate subscription, plan or entitlement business rules inside StuvCommerce.

StuvCommerce may maintain locally cached, validated representations of authorization and entitlement data when necessary for performance and availability.

However, Management remains the authority for centrally managed commercial entitlements.

Define clear ownership of:

- Organization identity.
- Tenant identity.
- Store identity.
- Commerce-specific users.
- Customer identities.
- Platform entitlements.
- Commerce permissions.

Never confuse a commerce customer with an authenticated platform user.

## 4.3 Integration architecture

Design independent integration adapters for:

- StuvGraph.
- STUVVION Management.
- Identity provider.
- Payment providers.
- Shipping providers.
- Tax providers.
- ERP systems.
- CRM systems.
- External marketplaces.

No integration must require direct database sharing.

# 5. TECHNOLOGY STACK

The mandatory backend language and framework are:

- Kotlin.
- Spring Boot.
- Gradle.
- PostgreSQL.

Evaluate and establish the exact compatible versions from the existing repository and official compatibility requirements.

Do not arbitrarily upgrade working dependencies.

## 5.1 Backend technology

Use:

- Kotlin with strict null safety.
- Spring Boot.
- Spring Security.
- Jakarta Validation.
- Spring Data or an explicitly selected persistence approach.
- PostgreSQL.
- Flyway for database migrations.
- Jackson Kotlin module.
- OpenAPI documentation.
- Structured logging.
- Micrometer.
- OpenTelemetry integration.

## 5.2 Reactive or imperative execution

Do not select WebFlux merely because another STUVVION application uses it.

Evaluate:

- Transactional requirements.
- Database access strategy.
- Expected workloads.
- Integration patterns.
- Concurrency.
- Operational complexity.
- Existing repository conventions.

If WebFlux is selected, use Kotlin coroutines consistently and avoid mixing reactive programming models unnecessarily.

If JDBC/JPA is selected, use an appropriate imperative architecture and transaction model.

Do not mix R2DBC and JDBC indiscriminately.

Document the decision and its implications.

## 5.3 Database

PostgreSQL is the primary transactional database.

Requirements:

- UUID identifiers.
- Explicit foreign keys.
- Appropriate unique constraints.
- Transactional consistency.
- Optimized indexes.
- JSONB only for genuinely extensible or semi-structured data.
- No indiscriminate JSON storage for core domain entities.
- Auditable migrations.
- Referential integrity.
- Explicit tenant ownership.
- Soft deletion only where justified.

Do not assume that UUID identifiers can be converted to integers or vice versa.

## 5.4 Architecture

Use:

**Modular Monolith + Hexagonal Architecture + Domain-Driven Design.**

Do not start with microservices.

The system must have independent business modules, clear boundaries and explicit contracts so that future extraction into services remains possible when justified.

# 6. DOMAIN ARCHITECTURE

Design StuvCommerce around cohesive business capabilities.

The following modules represent the target domain boundaries. Validate and refine them during the architectural audit.

## 6.1 Platform and Commerce Tenancy

Responsibilities:

- Tenant association.
- Organization ownership.
- Store ownership.
- Tenant context.
- Tenant-specific configuration.
- Tenant lifecycle.
- Tenant isolation.
- Store-level boundaries.

Important:

The platform tenant is not the same thing as the store.

An organization may own multiple stores.

A store may have different sales channels, catalogs, pricing strategies and operational configurations.

Do not hardcode a one-organization-to-one-store relationship.

## 6.2 Organization and Store Management

Support:

- Organizations.
- Business units.
- Legal entities where necessary.
- Stores.
- Store domains.
- Store settings.
- Store localization.
- Store currencies.
- Store-specific configuration.
- Store operating status.

Support relationships between organizations, stores and authorized users.

## 6.3 Catalog Management

Support:

- Products.
- Product types.
- Variants.
- Attributes.
- Attribute sets.
- Categories.
- Collections.
- Brands.
- Product media references.
- Product relationships.
- Product bundles.
- Digital and physical products.
- Product lifecycle.
- Product availability.

Separate product identity from commercial offers and channel-specific presentation.

Define product lifecycle and publication rules.

## 6.4 Pricing and Promotions

Support:

- Base prices.
- Price lists.
- Customer-specific pricing.
- Organization-specific pricing.
- B2B pricing.
- Volume pricing.
- Tier pricing.
- Currency-specific pricing.
- Scheduled pricing.
- Discounts.
- Coupons.
- Promotions.
- Promotion conditions.
- Promotion stacking policies.

Pricing must be calculated through explicit domain services.

Never trust prices submitted by a client application.

Define deterministic pricing evaluation and auditability.

## 6.5 Inventory Management

Support:

- Warehouses.
- Stock locations.
- Inventory levels.
- Available quantity.
- Reserved quantity.
- Incoming stock.
- Stock adjustments.
- Stock movements.
- Inventory reservations.
- Allocation.
- Backorders.
- Low-stock alerts.

Inventory operations must be concurrency-safe.

Define reservation expiration, release and order confirmation behavior.

Prevent overselling through transactional inventory controls.

Do not confuse physical stock, available stock and reserved stock.

## 6.6 Customer and Business Accounts

Support two major customer models:

**B2C:**

- Individual customers.
- Customer profiles.
- Addresses.
- Customer groups.
- Purchase history.
- Customer-specific pricing when applicable.

**B2B:**

- Business accounts.
- Legal business information.
- Company branches.
- Buyers.
- Purchasing roles.
- Approval hierarchies.
- Credit terms.
- Commercial agreements.
- Account-specific catalogs.
- Account-specific price lists.

Define the relationship between platform identities and commerce customer identities.

## 6.7 Cart Management

Support:

- Carts.
- Cart items.
- Variant selection.
- Quantity.
- Price snapshots.
- Promotions.
- Shipping estimates.
- Tax estimates.
- Cart expiration.
- Cart persistence.
- Anonymous carts.
- Authenticated carts.
- Cart merging where appropriate.

Never assume that cart calculations are final checkout calculations.

## 6.8 Checkout

Design checkout as an explicit business workflow.

Support:

- Cart validation.
- Inventory validation.
- Price recalculation.
- Customer validation.
- Address validation.
- Tax calculation.
- Shipping calculation.
- Discount validation.
- Payment preparation.
- Order creation.
- Checkout expiration.
- Failure handling.

Use idempotency where operations may be retried.

Do not create duplicate orders due to retries or network failures.

## 6.9 Orders

Support:

- Order lifecycle.
- Order items.
- Price snapshots.
- Discounts.
- Taxes.
- Shipping.
- Payment references.
- Order status history.
- Order adjustments.
- Cancellation.
- Returns.
- Refund references.

Define a formal state machine.

Do not allow arbitrary status transitions.

Order records must preserve historical commercial values even if product prices or catalog information subsequently change.

## 6.10 Payments

Design a provider-independent payment architecture.

Support future integration with multiple payment providers.

Capabilities:

- Payment intents or equivalent provider abstractions.
- Authorization.
- Capture.
- Void.
- Refund.
- Payment status.
- Transaction references.
- Webhook processing.
- Reconciliation.
- Idempotency.
- Provider-specific metadata.

Never store raw card data.

Never assume a payment is successful because a frontend indicates success.

Payment confirmation must be based on trusted provider responses and validated callbacks.

## 6.11 Shipping and Fulfillment

Support:

- Shipping methods.
- Shipping zones.
- Shipping rates.
- Shipping providers.
- Fulfillment.
- Shipments.
- Tracking.
- Partial shipments.
- Delivery status.
- Return logistics.

Use provider adapters.

Do not couple order processing to one shipping provider.

## 6.12 Taxes and Fiscal Rules

Design a country-aware tax architecture.

Support:

- Tax jurisdictions.
- Tax categories.
- Tax rates.
- Tax calculation providers.
- Tax exemptions.
- Tax-inclusive and tax-exclusive pricing.
- Tax calculation snapshots.

Future country-specific fiscal integrations must not require rewriting the commerce core.

Ecuador should be considered an initial validation market, without making the domain model Ecuador-specific.

## 6.13 B2B Commerce

B2B must be a first-class capability.

Support:

- Company accounts.
- Purchasing roles.
- Company branches.
- Contract pricing.
- Catalog visibility.
- Quantity breaks.
- Minimum order quantities.
- Purchase orders.
- RFQ and quotation workflows.
- Approval processes.
- Payment terms.
- Credit limits.
- Repeat purchasing.
- Business-specific commercial policies.

Avoid implementing B2B as a collection of unrelated conditionals throughout the B2C domain.

Reuse shared commercial primitives where appropriate, but preserve B2B-specific domain rules.

## 6.14 Promotions and Discounts

Design a rule-based promotion engine with:

- Conditions.
- Eligibility.
- Scope.
- Validity periods.
- Priority.
- Stacking policies.
- Usage limits.
- Customer restrictions.
- Product restrictions.
- Store restrictions.

The engine must be deterministic and testable.

## 6.15 Returns and Refunds

Support:

- Return requests.
- Return eligibility.
- Return reasons.
- Return approval.
- Returned items.
- Refund calculation.
- Refund execution.
- Inventory disposition.
- Return status history.

Keep return authorization separate from payment refund execution.

## 6.16 Future Capabilities

Prepare the architecture for:

- Multi-vendor marketplaces.
- Seller management.
- Commissions.
- Multi-channel synchronization.
- Point of Sale.
- Subscription commerce.
- Recurring orders.
- Digital goods.
- Commerce intelligence.
- AI-assisted operations.
- Agentic commerce.

Do not implement all future capabilities during the initial foundation phase.

Prepare extension points only where they are justified.

# 7. API-FIRST CONTRACT ARCHITECTURE

APIs are the primary interface of StuvCommerce.

They must be designed before the implementation of individual domain operations.

## 7.1 REST API

Proposed base path:

`/api/v1`

Use resource-oriented endpoints.

Examples:

- `/api/v1/organizations`
- `/api/v1/stores`
- `/api/v1/products`
- `/api/v1/categories`
- `/api/v1/price-lists`
- `/api/v1/inventory`
- `/api/v1/customers`
- `/api/v1/business-accounts`
- `/api/v1/carts`
- `/api/v1/checkouts`
- `/api/v1/orders`
- `/api/v1/payments`
- `/api/v1/shipments`
- `/api/v1/promotions`
- `/api/v1/returns`

These are proposed resource families, not permission to create endpoints without validating their domain contracts.

Define:

- Pagination.
- Filtering.
- Sorting.
- Field selection where appropriate.
- Consistent error responses.
- Validation errors.
- Idempotency.
- Optimistic concurrency where appropriate.
- Request correlation.
- API versioning.
- Authentication.
- Authorization.
- Rate limiting.

Use a consistent error format, preferably RFC 9457 Problem Details.

## 7.2 GraphQL

Evaluate GraphQL as a complementary API.

It must not create a second implementation of commerce business rules.

GraphQL resolvers must invoke the same application/domain services used by REST.

Avoid:

- N+1 queries.
- Unrestricted query complexity.
- Unbounded nested relationships.
- Data exposure across tenants.
- Resolver-specific business logic.

REST and GraphQL must enforce identical authorization and domain invariants.

## 7.3 OpenAPI

Maintain accurate OpenAPI documentation.

Document:

- Authentication.
- Required permissions.
- Request schemas.
- Response schemas.
- Errors.
- Pagination.
- Idempotency.
- Versioning.
- Examples.

API contracts must be validated through automated tests.

# 8. MULTI-TENANT SAAS ARCHITECTURE

SaaS multi-tenancy is a foundational requirement, not a feature to add later.

Design tenant isolation from the beginning.

Evaluate a shared PostgreSQL database with tenant-scoped data and consider future isolated database or schema deployment models.

For the initial SaaS model, establish:

- Explicit tenant context.
- Organization ownership.
- Store-level authorization.
- Tenant-aware repositories and queries.
- Database constraints.
- Tenant isolation tests.
- Background job tenant context.
- Event tenant context.
- Cache namespace isolation.
- File/object storage isolation.
- Audit tenant context.

Never trust a tenant identifier submitted by an arbitrary client.

Resolve tenant context from validated authentication and authorized resource relationships.

Every operation involving tenant-owned data must enforce tenant ownership.

Evaluate PostgreSQL Row-Level Security as an additional defense, not as a replacement for application authorization.

Prevent cross-tenant data leakage in:

- REST.
- GraphQL.
- Background jobs.
- Webhooks.
- Caches.
- Search.
- Exports.
- Reports.
- Logs.

# 9. SECURITY ARCHITECTURE

Security must be designed across the entire platform.

Evaluate integration with the STUVVION identity infrastructure and Keycloak/OIDC.

Support:

- OAuth 2.0.
- OpenID Connect.
- JWT validation.
- Service-to-service authentication.
- Role-based access control.
- Permission-based access control.
- Resource-level authorization.
- Store-level authorization.
- Tenant isolation.
- Secure secrets management.
- Rate limiting.
- Audit logging.

Define distinct identities and permissions for:

- Platform users.
- Organization users.
- Store operators.
- Business account buyers.
- Service accounts.
- External integrations.

Do not introduce a local authentication system if the central identity contract already provides the required functionality.

Do not assume that authentication grants authorization.

Every sensitive operation must enforce explicit permissions.

# 10. EXTENSIBILITY AND COMPOSABLE ARCHITECTURE

Extensibility is a strategic differentiator.

Design the architecture so that external capabilities can be integrated without rewriting the commerce core.

## 10.1 Provider architecture

Define explicit interfaces for:

- Payment providers.
- Shipping providers.
- Tax providers.
- Search providers.
- Notification providers.
- ERP integrations.
- CRM integrations.
- Storage providers.

Use adapters and capability contracts.

Avoid provider-specific logic leaking into domain entities.

## 10.2 Plugin architecture

Design a future plugin system.

Potential plugin capabilities:

- Register additional commerce capabilities.
- Integrate external services.
- Subscribe to domain events.
- Register authorized extension points.
- Add provider implementations.
- Expose extension configuration.
- Integrate administrative capabilities in future interfaces.

Do not allow arbitrary plugins to execute unrestricted code inside the core application.

Establish:

- Plugin manifests.
- Compatibility versions.
- Permissions.
- Entitlements.
- Lifecycle management.
- Configuration.
- Health status.
- Audit records.
- Resource limits.

Distinguish trusted internal extensions from third-party extensions.

Do not build a marketplace before the plugin contracts and security model are mature.

## 10.3 Events and webhooks

Define domain events for important commercial operations.

Examples:

- `product.created`
- `product.updated`
- `inventory.adjusted`
- `inventory.reserved`
- `cart.created`
- `checkout.completed`
- `order.created`
- `order.confirmed`
- `payment.authorized`
- `payment.captured`
- `payment.failed`
- `shipment.created`
- `shipment.delivered`
- `refund.completed`

Use transactional outbox patterns where appropriate.

Requirements:

- Event identity.
- Tenant identity.
- Aggregate identity.
- Event version.
- Timestamp.
- Correlation ID.
- Idempotent consumption.
- Retry handling.
- Dead-letter handling.
- Delivery observability.

Do not assume that publishing an event is equivalent to completing an external operation.

# 11. TRANSACTIONAL INTEGRITY AND COMMERCE RELIABILITY

Commerce operations require strong consistency.

Explicitly design:

- Order creation.
- Inventory reservation.
- Payment authorization.
- Payment capture.
- Order cancellation.
- Refund processing.
- Checkout retries.
- Webhook retries.
- Concurrent stock updates.

Use database transactions for local atomic operations.

For multi-system workflows, evaluate Saga patterns and compensating actions.

Never hold a database transaction open while waiting for a slow external provider.

Define recovery strategies for:

- Payment succeeds but order confirmation fails.
- Order is created but inventory reservation fails.
- Webhook is received multiple times.
- Provider callback arrives late.
- Customer retries checkout.
- Background worker crashes.
- External integration becomes unavailable.

Every critical workflow must have explicit failure and recovery semantics.

# 12. PRIVATE DEPLOYMENTS — FUTURE REQUIREMENT

The first commercial delivery model is SaaS.

However, the architecture must not make private deployments prohibitively expensive in the future.

Design for:

- Configuration externalization.
- Environment-independent application artifacts.
- Containerized deployment.
- Externalized secrets.
- Database portability.
- Tenant provisioning.
- Deployment profiles.
- Centralized versus private identity integration.
- Observability configuration.
- Licensing and entitlement validation.

Do not introduce separate business logic for SaaS and private deployments.

The same product and domain capabilities should be deployable under different operational models.

Private deployments are a future commercial capability, not an immediate implementation requirement.

# 13. OBSERVABILITY AND OPERATIONS

Implement an enterprise observability foundation.

Use:

- Structured logging.
- Correlation IDs.
- Distributed tracing.
- Metrics.
- Health checks.
- Readiness checks.
- Liveness checks.
- Database monitoring.
- External provider monitoring.
- Background job monitoring.

Evaluate OpenTelemetry integration.

Critical metrics should include:

- API latency.
- API error rate.
- Request throughput.
- Database latency.
- Checkout failures.
- Payment failures.
- Order processing latency.
- Inventory reservation conflicts.
- Webhook delivery failures.
- Background job failures.

Do not log:

- Passwords.
- Access tokens.
- Payment credentials.
- Sensitive customer data unnecessarily.

# 14. AUDITABILITY AND COMPLIANCE

Design comprehensive auditability.

Record critical actions with:

- Actor.
- Effective identity where applicable.
- Tenant.
- Store.
- Operation.
- Resource.
- Timestamp.
- Correlation ID.
- Source.
- Result.
- Relevant change metadata.

Separate technical logs from business audit records.

Consider Ecuadorian data protection requirements, including LOPDP, and prepare the architecture for applicable international privacy requirements.

Do not claim compliance certification without formal validation.

# 15. TESTING STRATEGY

Testing is mandatory at every implementation stage.

## 15.1 Unit testing

Test:

- Domain entities.
- Value objects.
- Domain services.
- Pricing rules.
- Promotion calculations.
- Inventory rules.
- Order transitions.
- Payment state transitions.
- B2B authorization rules.

## 15.2 Integration testing

Test:

- PostgreSQL persistence.
- Transactions.
- Migrations.
- Authentication.
- Tenant isolation.
- REST controllers.
- GraphQL resolvers, if implemented.
- Provider adapters.
- Outbox processing.
- Webhooks.

Use realistic infrastructure through Testcontainers where appropriate.

## 15.3 Security testing

Explicitly test:

- Cross-tenant access.
- Unauthorized store access.
- Privilege escalation.
- Invalid JWTs.
- Missing permissions.
- IDOR vulnerabilities.
- GraphQL authorization.
- Webhook signature validation.
- Replay attacks.
- Idempotency violations.

## 15.4 Commerce workflow testing

Validate complete scenarios:

1. B2C customer purchases a product.
2. B2B buyer purchases using negotiated pricing.
3. Inventory is reserved and subsequently released.
4. Payment is authorized and captured.
5. Payment fails and checkout recovers.
6. Order is cancelled.
7. Refund is processed.
8. Shipment is created and tracked.
9. Promotion is applied.
10. Two tenants operate without data leakage.
11. One organization operates multiple stores.
12. An external provider is replaced without modifying domain rules.

A feature is not complete merely because its controller returns HTTP 200.

# 16. DEVELOPMENT PROCESS — MANDATORY PHASES

Do not immediately start modifying the codebase.

Follow this sequence.

## PHASE 0 — Repository Discovery

Inspect the existing repository completely enough to understand:

- Project structure.
- Gradle configuration.
- Kotlin version.
- Spring Boot version.
- Java version.
- Existing modules.
- Dependency management.
- Database configuration.
- Existing migrations.
- Authentication.
- Authorization.
- Existing APIs.
- Testing infrastructure.
- Docker configuration.
- Environment variables.
- Existing conventions.
- Current implementation status.

Execute appropriate read-only checks.

Do not assume that the repository is empty.

Do not overwrite working implementations.

Do not create duplicate modules.

## PHASE 1 — Architecture and Gap Audit

Compare the existing implementation against this product vision.

Produce:

1. Current architecture map.
2. Existing domain modules.
3. Dependency map.
4. Database model overview.
5. API inventory.
6. Security assessment.
7. Tenant isolation assessment.
8. Transactional integrity assessment.
9. Extensibility assessment.
10. Testing coverage assessment.
11. Operational readiness assessment.
12. Architectural risks.
13. Technical debt.
14. Missing capabilities.
15. Recommended target architecture.

Classify findings:

- Critical.
- High.
- Medium.
- Low.

For each finding, include:

- Evidence in the repository.
- Affected files or modules.
- Technical impact.
- Business impact.
- Recommended correction.
- Dependencies.
- Priority.

**Deliverable:** `docs/architecture/STUVCOMMERCE_ARCHITECTURE_AUDIT.md`

At the end of this phase, present the findings and proposed implementation sequence.

Do not perform broad refactoring before the audit is reviewed.

## PHASE 2 — Target Architecture

Define and document:

- Bounded contexts.
- Module ownership.
- Dependency rules.
- Domain boundaries.
- Application services.
- Ports and adapters.
- Persistence strategy.
- API architecture.
- Security architecture.
- Tenant isolation.
- Event architecture.
- Integration contracts.
- Deployment model.

Produce:

- `docs/architecture/`
- `docs/domain/`
- `docs/api/`
- `docs/security/`
- `docs/integrations/`
- `docs/decisions/`

Record significant architecture decisions as ADRs.

Do not introduce abstractions without a concrete use case.

## PHASE 3 — Commerce Foundation

Implement the minimum reliable commercial engine:

1. Tenant context.
2. Organization and store ownership.
3. Product catalog.
4. Product variants.
5. Categories and attributes.
6. Pricing foundation.
7. Inventory foundation.
8. Customer foundation.
9. Cart.
10. Checkout.
11. Orders.
12. Payment abstraction.
13. Shipping abstraction.
14. API contracts.
15. Security and authorization.
16. Observability.
17. Automated tests.

Prioritize domain correctness and transaction boundaries.

## PHASE 4 — B2B and Enterprise Capabilities

Implement:

- Business accounts.
- Company branches.
- Purchasing roles.
- Contract pricing.
- Customer-specific catalogs.
- Volume pricing.
- Purchase orders.
- RFQ and quotations.
- Approval workflows.
- Credit terms.
- Enterprise permissions.

Preserve compatibility with existing B2C workflows.

## PHASE 5 — Composable Infrastructure

Implement:

- Provider registry.
- Extension contracts.
- Domain events.
- Transactional outbox.
- Webhooks.
- Integration adapters.
- Plugin foundations.
- Workflow extension points.

Do not build an unrestricted runtime plugin executor.

## PHASE 6 — Production Hardening

Validate:

- Performance.
- Security.
- Isolation.
- Resilience.
- Observability.
- Database performance.
- Recovery procedures.
- API compatibility.
- Deployment repeatability.
- Documentation.

Produce a production-readiness report.

# 17. ENGINEERING RULES

These rules are mandatory.

1. Do not implement features outside the agreed phase.
2. Do not rewrite working code without evidence.
3. Do not duplicate business logic.
4. Do not place domain rules inside controllers.
5. Do not expose database entities directly through APIs.
6. Do not use generic repositories that bypass domain boundaries.
7. Do not couple the core to payment or shipping vendors.
8. Do not introduce unnecessary microservices.
9. Do not use arbitrary JSON structures instead of proper domain modeling.
10. Do not trust frontend-calculated prices or permissions.
11. Do not assume that authentication equals authorization.
12. Do not allow cross-tenant data access.
13. Do not silently swallow exceptions.
14. Do not introduce untested migrations.
15. Do not mark incomplete features as production-ready.
16. Do not introduce dependencies without technical justification.
17. Do not change public API contracts without versioning and compatibility analysis.
18. Do not build a frontend during backend implementation.
19. Do not mix StuvGraph business logic into StuvCommerce.
20. Do not duplicate STUVVION Management responsibilities.

Prefer explicit, understandable implementations over unnecessary abstraction.

# 18. REQUIRED DELIVERABLES

Maintain the following documentation as the project evolves:

| Document | Purpose |
|---|---|
| `README.md` | Product and development overview |
| `docs/PRODUCT_VISION.md` | Product positioning |
| `docs/architecture/STUVCOMMERCE_ARCHITECTURE_AUDIT.md` | Repository audit |
| `docs/architecture/TARGET_ARCHITECTURE.md` | Target architecture |
| `docs/architecture/MODULE_BOUNDARIES.md` | Domain boundaries |
| `docs/architecture/TENANCY.md` | Multi-tenant design |
| `docs/domain/` | Domain specifications |
| `docs/api/` | API contracts |
| `docs/security/` | Security model |
| `docs/integrations/` | External integration contracts |
| `docs/decisions/` | Architecture Decision Records |
| `docs/operations/` | Deployment and operations |
| `docs/testing/` | Testing strategy and evidence |
| `docs/roadmap/` | Implementation roadmap |

Do not create empty documentation merely to satisfy a file list.

Every document must contain meaningful, validated information.

# 19. DEFINITION OF DONE

A module is complete only when:

- Its domain boundaries are clear.
- Its business rules are implemented.
- Its persistence model is validated.
- Its migrations execute correctly.
- Its APIs are documented.
- Its permissions are enforced.
- Tenant isolation is tested.
- Its error handling is consistent.
- Its automated tests pass.
- Its observability is adequate.
- Its integration contracts are documented.
- Its implementation does not violate architecture rules.

A successful compilation is not proof of functional correctness.

A successful HTTP response is not proof of business correctness.

A working happy path is not proof of production readiness.

# 20. FIRST EXECUTION INSTRUCTIONS

Start with PHASE 0 and PHASE 1 only.

Your first task is to understand the actual repository and determine how far the existing implementation is from the proposed StuvCommerce product.

Do not start implementing the entire platform.

Do not create frontend applications.

Do not perform speculative migrations.

Do not delete existing functionality.

Do not change dependencies unless necessary for the audit itself.

Execute available read-only checks and inspect the existing code.

Then produce:

1. Repository inventory.
2. Current architecture.
3. Current domain capabilities.
4. Gap analysis.
5. Critical risks.
6. Target architecture proposal.
7. Recommended module boundaries.
8. Proposed implementation sequence.
9. Dependencies and technology recommendations.
10. Exact files and modules that would require modification in the next phase.

Clearly distinguish:

- What already exists.
- What is partially implemented.
- What is missing.
- What requires refactoring.
- What should remain unchanged.

At the end, provide a prioritized implementation plan with acceptance criteria.

**Stop after completing PHASE 1.**

Wait for explicit approval before starting implementation.

---

# FINAL PRODUCT PRINCIPLE

StuvCommerce must not become another conventional ecommerce application.

It must become an independent, modular and API-first commerce infrastructure capable of supporting B2B, B2C and enterprise business operations.

Its commercial value must come from the combination of:

- Strong commercial domain modeling.
- Unified B2B and B2C capabilities.
- Multi-tenant SaaS architecture.
- Headless and composable commerce.
- Provider independence.
- Enterprise-grade integrations.
- Stable APIs.
- Security and operational reliability.

Build the foundation correctly before expanding the product.

**The objective is not to reproduce WooCommerce or Shopify feature by feature. The objective is to build a commerce platform that businesses and developers can use to create commercial experiences without being constrained by a traditional ecommerce architecture.**

**Developed by STUVVION (ZXHUB S.A.S.)**