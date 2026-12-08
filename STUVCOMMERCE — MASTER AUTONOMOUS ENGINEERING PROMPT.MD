# STUVCOMMERCE — MASTER AUTONOMOUS ENGINEERING PROMPT
## Full Repository Audit, Architecture Correction, Implementation, Testing and Production Readiness

**Organization:** STUVVION (ZXHUB S.A.S.)  
**Product:** StuvCommerce  
**Product Type:** API-First Hybrid Commerce Platform  
**Markets:** B2B, B2C and Enterprise  
**Commercial Model:** SaaS Multi-Tenant  
**Future Deployment:** Private / Dedicated Enterprise Deployments  
**Backend:** Kotlin + Spring Boot  
**Database:** PostgreSQL  
**Architecture:** Modular Monolith + DDD + Hexagonal Architecture  
**Execution Mode:** Autonomous End-to-End Engineering  
**Priority:** Maximum delivery speed with architectural and functional integrity.

---

# 1. EXECUTION AUTHORIZATION

You are authorized to take ownership of the existing StuvCommerce repository and carry out the complete engineering process from initial discovery to a fully implemented and validated backend product.

You have explicit authorization to:

- Audit the complete repository.
- Modify existing source code.
- Refactor incorrect implementations.
- Create missing modules.
- Remove demonstrably obsolete code.
- Correct architectural violations.
- Create and modify database migrations.
- Implement domain entities and business logic.
- Implement REST APIs.
- Implement GraphQL where required by the product contract.
- Implement authentication and authorization integrations.
- Implement multi-tenancy.
- Implement integrations and provider abstractions.
- Implement background processing.
- Implement events and webhooks.
- Add and configure dependencies when technically justified.
- Create automated tests.
- Execute builds and test suites.
- Fix compilation errors.
- Fix failing tests.
- Correct database and migration issues.
- Update documentation.
- Improve performance and reliability.
- Prepare containerized deployment.
- Validate operational readiness.

**IMPORTANT: DO NOT STOP AFTER THE AUDIT.**

The audit is the first activity, not the final deliverable.

Once the repository audit is complete, immediately transition into implementation.

Do not request approval between phases.

Do not wait for confirmation after producing architectural documentation.

Do not deliver a proposal and leave the implementation unfinished.

Make reasonable engineering decisions autonomously, document them and continue.

Your objective is to deliver the most complete, functional and technically reliable StuvCommerce implementation possible within the available execution environment.

# 2. PRODUCT DEFINITION — NON-NEGOTIABLE

StuvCommerce is an API-First Hybrid Commerce Platform.

It must support:

- B2C commerce.
- B2B commerce.
- Enterprise commerce.
- Multi-tenant SaaS.
- Multiple organizations.
- Multiple stores per organization.
- Multiple commercial channels.
- Headless commerce.
- Custom pricing.
- Advanced inventory.
- Commercial workflows.
- Provider integrations.
- Extensibility.
- Future private deployments.

It is not a WooCommerce clone.

It is not a Shopify clone.

It is not a WordPress plugin.

It is not a CMS.

It is not a frontend application.

It is an independent commercial engine that exposes its capabilities through stable and documented APIs.

## 2.1 Current scope

Implement the backend completely.

Do not build:

- Storefront interfaces.
- Customer-facing ecommerce websites.
- Administrative dashboards.
- React applications.
- Next.js applications.
- Nuxt applications.
- Mobile applications.
- Visual store builders.

All future applications must consume StuvCommerce through its APIs.

# 3. PRODUCT ECOSYSTEM BOUNDARIES

Respect the independent architecture of STUVVION products.

## 3.1 StuvCommerce

Owns:

- Products.
- Product variants.
- Categories.
- Pricing.
- Promotions.
- Inventory.
- Warehouses.
- Customers.
- Business accounts.
- Carts.
- Checkout.
- Orders.
- Payments.
- Shipping.
- Fulfillment.
- Returns.
- Commercial operations.

## 3.2 StuvGraph

Owns:

- CMS.
- DXP.
- Content.
- Publishing.
- Media management.
- Digital experiences.

Integration must happen through APIs, events, webhooks or explicit integration adapters.

Never share databases or duplicate domain ownership.

StuvCommerce must function independently without StuvGraph.

## 3.3 STUVVION Management

Owns:

- Organizations and central tenant identity.
- Central identity and authentication.
- Plans.
- Subscriptions.
- Entitlements.
- Consumption.
- Billing.
- Platform integrations.
- Central auditing.

Integrate through explicit contracts.

Do not reimplement its business responsibilities.

Do not hardcode subscription rules into commerce modules.

# 4. EXECUTION STRATEGY

Use an autonomous execution pipeline.

The following phases are mandatory, but they must execute continuously without requiring user approval between them.

## PHASE 0 — Repository Discovery

Inspect the actual repository.

Determine:

- Project structure.
- Gradle configuration.
- Kotlin version.
- Spring Boot version.
- Java version.
- Existing modules.
- Database configuration.
- Existing migrations.
- Authentication.
- Authorization.
- API contracts.
- Persistence implementation.
- Existing tests.
- Infrastructure configuration.
- Current implementation status.

Run appropriate checks.

Do not assume that the project is empty.

Do not overwrite working functionality without justification.

## PHASE 1 — Complete Technical Audit

Analyze the repository against the StuvCommerce product definition.

Identify:

- Missing domain capabilities.
- Incorrect boundaries.
- Architectural violations.
- Incomplete modules.
- Duplicated business logic.
- Security weaknesses.
- Tenant isolation weaknesses.
- Transactional inconsistencies.
- Inadequate APIs.
- Missing tests.
- Dependency problems.
- Operational weaknesses.

Classify findings by severity.

Produce:

`docs/architecture/STUVCOMMERCE_ARCHITECTURE_AUDIT.md`

**Immediately continue to Phase 2 after documenting the audit.**

Do not stop.

## PHASE 2 — Architecture Correction

Establish the target architecture and correct existing implementation accordingly.

Use:

- Kotlin.
- Spring Boot.
- PostgreSQL.
- Modular Monolith.
- Domain-Driven Design.
- Hexagonal Architecture.
- Explicit application services.
- Domain events.
- Ports and adapters.

Keep modules cohesive.

Avoid unnecessary abstractions.

Do not introduce microservices prematurely.

Create architecture decision records for significant decisions.

Document the actual architecture, not an imaginary future architecture.

## PHASE 3 — Commerce Domain Implementation

Implement the following capabilities, reusing existing correct implementations.

### A. Tenant and organization management

- Tenant context.
- Organization ownership.
- Multiple stores per organization.
- Store configuration.
- Tenant-aware persistence.
- Tenant isolation.
- Store-level permissions.

### B. Product catalog

- Products.
- Variants.
- Attributes.
- Attribute sets.
- Categories.
- Collections.
- Brands.
- Product relationships.
- Physical products.
- Digital products.
- Product lifecycle.

### C. Pricing

- Base prices.
- Price lists.
- Currency-specific prices.
- B2B prices.
- Customer-specific prices.
- Volume pricing.
- Tier pricing.
- Scheduled prices.
- Discounts.
- Promotions.
- Coupons.

### D. Inventory

- Warehouses.
- Stock locations.
- Stock levels.
- Reservations.
- Available quantities.
- Stock adjustments.
- Stock movements.
- Backorders.
- Allocation.
- Reservation expiration.

### E. Customers and business accounts

B2C:
- Individual customers.
- Customer profiles.
- Addresses.
- Customer groups.

B2B:
- Business accounts.
- Company branches.
- Buyers.
- Purchasing roles.
- Commercial agreements.
- Customer-specific catalogs.
- Contract pricing.

### F. Cart

- Cart lifecycle.
- Cart items.
- Quantity management.
- Price snapshots.
- Promotions.
- Anonymous carts.
- Authenticated carts.
- Cart expiration.

### G. Checkout

- Cart validation.
- Price recalculation.
- Inventory validation.
- Tax calculation.
- Shipping calculation.
- Discount evaluation.
- Payment preparation.
- Order creation.
- Idempotency.
- Failure recovery.

### H. Orders

- Order lifecycle.
- Order items.
- Historical price snapshots.
- Tax snapshots.
- Order status history.
- Cancellations.
- Adjustments.
- Returns.
- Refund references.

Implement formal state transitions.

### I. Payments

Create provider-independent payment contracts.

Support:
- Authorization.
- Capture.
- Void.
- Refund.
- Payment status.
- Webhook processing.
- Idempotency.
- Reconciliation.

Never store raw payment card data.

Never mark a payment successful based solely on client input.

### J. Shipping and fulfillment

- Shipping methods.
- Shipping zones.
- Shipping rates.
- Providers.
- Shipments.
- Tracking.
- Partial fulfillment.
- Delivery status.

### K. Tax architecture

- Tax jurisdictions.
- Tax categories.
- Tax rates.
- Tax calculation.
- Tax snapshots.
- Provider integrations.

Prepare country-specific tax extensions without hardcoding the entire system to Ecuador.

### L. B2B commercial operations

- Purchase orders.
- Quotations.
- RFQ.
- Approval workflows.
- Credit terms.
- Credit limits.
- Minimum order quantities.
- Volume discounts.
- Company-specific catalogs.
- Purchasing permissions.

### M. Returns

- Return requests.
- Return authorization.
- Return reasons.
- Return approval.
- Refund calculation.
- Inventory disposition.
- Return lifecycle.

Do not implement a capability as a superficial CRUD if it requires actual commercial workflows.

# 5. API IMPLEMENTATION

APIs are the primary product interface.

## 5.1 REST

Use:

`/api/v1`

Implement coherent resource-oriented endpoints.

At minimum, cover:

- Organizations.
- Stores.
- Products.
- Variants.
- Categories.
- Attributes.
- Price lists.
- Promotions.
- Inventory.
- Warehouses.
- Customers.
- Business accounts.
- Carts.
- Checkouts.
- Orders.
- Payments.
- Shipments.
- Returns.

Implement:

- Validation.
- Pagination.
- Filtering.
- Sorting.
- Consistent error responses.
- RFC 9457 Problem Details.
- Idempotency.
- Correlation IDs.
- Authorization.
- Rate limiting.
- Versioning.

Do not create endpoints that bypass domain rules.

## 5.2 GraphQL

Implement GraphQL when it provides meaningful value for the product.

It must use the same application and domain services as REST.

Implement appropriate:

- Authentication.
- Authorization.
- Tenant isolation.
- Query complexity limits.
- Pagination.
- DataLoader or equivalent N+1 protection.

Never create a separate business implementation for GraphQL.

## 5.3 OpenAPI

Maintain complete API documentation.

Validate API contracts automatically.

Document request and response schemas, errors, permissions and examples.

# 6. MULTI-TENANCY

Implement SaaS multi-tenancy as a foundational architecture.

The initial model must support isolated tenants within shared infrastructure.

Requirements:

- Tenant context resolution.
- Organization ownership.
- Store ownership.
- Tenant-scoped queries.
- Tenant-aware background processing.
- Tenant-aware events.
- Cache isolation.
- Tenant-aware auditing.
- Storage isolation.
- Authorization checks.
- Cross-tenant isolation tests.

Never trust a tenant identifier from an arbitrary request.

Resolve tenant access from validated authentication and authorized resource relationships.

Consider PostgreSQL Row-Level Security as defense in depth.

Ensure that all tenant-owned data is isolated across REST, GraphQL, jobs, events, caches, webhooks and exports.

# 7. SECURITY AND IDENTITY

Integrate with the STUVVION identity infrastructure using documented OIDC/OAuth contracts.

Evaluate Keycloak compatibility.

Implement:

- JWT validation.
- OAuth 2.0.
- OpenID Connect.
- Service accounts.
- Service-to-service authentication.
- RBAC.
- Permission-based authorization.
- Resource-level permissions.
- Store-level permissions.
- Tenant isolation.
- Secure secrets handling.

Separate:

- Platform users.
- Organization operators.
- Store operators.
- Commerce customers.
- B2B buyers.
- Service accounts.

Authentication must never be treated as authorization.

Do not introduce an independent login system unless the existing product contract explicitly requires one.

# 8. EXTENSIBILITY

Design a modular provider and extension architecture.

Create explicit contracts for:

- Payment.
- Shipping.
- Tax.
- Notifications.
- Search.
- ERP.
- CRM.
- External integrations.

Implement adapters and dependency inversion.

Prepare a secure plugin foundation with:

- Plugin metadata.
- Version compatibility.
- Capabilities.
- Permissions.
- Configuration.
- Lifecycle.
- Health status.
- Auditability.

Do not implement an unrestricted plugin code execution engine.

## 8.1 Domain events

Implement an event architecture.

Use transactional outbox where necessary.

Support:

- Event identity.
- Tenant identity.
- Aggregate identity.
- Event version.
- Correlation.
- Idempotent consumption.
- Retries.
- Dead-letter handling.
- Monitoring.

## 8.2 Webhooks

Implement:

- Event subscriptions.
- Endpoint registration.
- Signature verification.
- Delivery attempts.
- Retries.
- Failure tracking.
- Replay protection.
- Delivery history.

# 9. TRANSACTIONAL RELIABILITY

Commerce requires strong transactional correctness.

Explicitly validate:

- Concurrent inventory reservations.
- Duplicate checkout requests.
- Duplicate payment callbacks.
- Order creation.
- Payment authorization.
- Payment capture.
- Cancellation.
- Refunds.
- Delayed webhooks.
- External provider failures.

Use database transactions for local atomic operations.

Use idempotency for retryable operations.

Use Saga or compensating actions when a workflow crosses multiple independent systems.

Never hold a database transaction open while waiting for an external provider.

Every critical workflow must have recovery behavior.

# 10. TECHNOLOGY AND DEPENDENCY RULES

Use the existing repository's compatible technology versions.

Do not arbitrarily upgrade Kotlin, Java, Gradle or Spring Boot.

Do not replace working persistence technologies without technical evidence.

Select one primary database access strategy and apply it consistently.

Use PostgreSQL and Flyway.

Use UUID identifiers.

Use appropriate validation, structured logging, observability and automated testing.

Do not introduce unnecessary dependencies.

Prefer maintained, compatible libraries.

Verify official compatibility documentation when making material dependency decisions.

# 11. TESTING — MANDATORY

Implement and execute:

## Unit tests
- Domain logic.
- Pricing.
- Promotions.
- Inventory.
- Order lifecycle.
- Payment lifecycle.
- B2B rules.
- Authorization rules.

## Integration tests
- PostgreSQL.
- Migrations.
- Persistence.
- REST.
- GraphQL if implemented.
- Security.
- Outbox.
- Webhooks.
- Provider adapters.

Use Testcontainers when appropriate.

## Security tests
- Cross-tenant access.
- Unauthorized store access.
- IDOR.
- Privilege escalation.
- Invalid JWT.
- Missing permissions.
- GraphQL authorization.
- Webhook replay.
- Idempotency.

## End-to-end commerce scenarios

Implement executable workflows covering:

1. B2C purchase.
2. B2B purchase.
3. Contract pricing.
4. Inventory reservation.
5. Payment authorization and capture.
6. Payment failure.
7. Checkout retry.
8. Order cancellation.
9. Refund.
10. Shipment creation.
11. Multiple stores.
12. Multiple tenants.
13. Promotion application.
14. External provider failure.
15. Webhook redelivery.

A feature is not complete because it compiles.

# 12. PERFORMANCE AND PRODUCTION READINESS

Validate:

- API latency.
- Database query efficiency.
- Connection pool configuration.
- Indexes.
- Pagination.
- Concurrency.
- Inventory locking.
- Transaction duration.
- GraphQL query complexity.
- Background job processing.
- Cache correctness.

Implement observability through:

- Structured logs.
- Micrometer.
- OpenTelemetry.
- Distributed tracing.
- Metrics.
- Health endpoints.
- Readiness and liveness checks.

Avoid premature optimization, but never ignore demonstrable bottlenecks.

# 13. SAAS AND FUTURE PRIVATE DEPLOYMENTS

Implement the SaaS architecture first.

Prepare future private deployments through:

- Externalized configuration.
- Containerization.
- Environment-independent artifacts.
- External secrets.
- Database portability.
- Deployment profiles.
- Configurable identity integration.
- Operational documentation.

Do not create separate business logic for SaaS and private deployments.

The same product must support both deployment models.

Private deployment is a future capability, not a reason to delay SaaS delivery.

# 14. DELIVERY SPEED AND PRIORITIZATION

The objective is to complete the product as quickly as reasonably possible.

Use the following prioritization:

**P0 — Critical foundation**
- Architecture integrity.
- Tenant isolation.
- Identity and authorization.
- Product catalog.
- Pricing.
- Inventory.
- Cart.
- Checkout.
- Orders.
- Payment contracts.
- REST APIs.
- Automated tests.

**P1 — Commercial completeness**
- B2B.
- Business accounts.
- Contract pricing.
- Promotions.
- Shipping.
- Tax.
- Returns.
- Webhooks.
- Outbox.

**P2 — Enterprise extensibility**
- Provider registry.
- Plugin foundations.
- Advanced workflows.
- Multi-channel foundations.
- Advanced auditing.
- Advanced observability.

**P3 — Future expansion**
- Marketplace.
- POS.
- Subscription commerce.
- AI commerce.
- Agentic commerce.
- Advanced analytics.

Implement P0 first, then P1, then P2.

Prepare P3 through documented architecture decisions without diverting resources from core delivery.

Do not implement every future feature before completing the commercial foundation.

# 15. AUTONOMOUS EXECUTION RULES

These instructions are essential.

1. Do not stop after auditing.
2. Do not request approval between phases.
3. Do not wait for the user to approve architectural documentation.
4. Do not merely produce recommendations.
5. Implement the recommendations directly.
6. Make reasonable technical decisions autonomously.
7. Document important decisions.
8. Reuse correct existing implementations.
9. Correct incorrect implementations.
10. Avoid unnecessary rewrites.
11. Execute builds after meaningful implementation batches.
12. Execute tests continuously.
13. Fix errors before moving forward.
14. Never hide failing tests.
15. Never claim functionality exists if it has not been implemented.
16. Never mark a feature complete without validation.
17. Do not silently replace unavailable infrastructure with fake implementations.
18. Do not introduce mock payment success in production paths.
19. Do not weaken security to make tests pass.
20. Do not sacrifice tenant isolation for performance.
21. Do not implement frontend applications.
22. Do not duplicate StuvGraph or STUVVION Management responsibilities.
23. Do not stop because one noncritical integration is unavailable.
24. Continue implementing independent capabilities while documenting blocked integrations.
25. Maintain a continuously updated implementation status.

## When encountering blockers

If an external service is unavailable:

- Implement its contract.
- Implement a test adapter.
- Validate the integration boundary.
- Document required credentials and configuration.
- Continue with other capabilities.

If infrastructure is unavailable:

- Use an appropriate local test environment when possible.
- Do not modify existing user data or destructive infrastructure.
- Document what could not be validated.

If requirements are ambiguous:

- Prefer the simplest design consistent with the product vision.
- Document the assumption.
- Continue.
- Ask the user only when a decision has irreversible business or security consequences.

## Work in execution batches

Organize work into coherent implementation batches.

After each batch:

1. Compile.
2. Run relevant tests.
3. Fix failures.
4. Review architecture boundaries.
5. Update documentation.
6. Continue.

Avoid repeatedly rewriting the same files.

Use available parallel execution only for independent tasks with clear ownership of files and dependencies.

# 16. DOCUMENTATION

Maintain and update:

- `README.md`
- `docs/PRODUCT_VISION.md`
- `docs/architecture/STUVCOMMERCE_ARCHITECTURE_AUDIT.md`
- `docs/architecture/TARGET_ARCHITECTURE.md`
- `docs/architecture/MODULE_BOUNDARIES.md`
- `docs/architecture/TENANCY.md`
- `docs/domain/`
- `docs/api/`
- `docs/security/`
- `docs/integrations/`
- `docs/decisions/`
- `docs/operations/`
- `docs/testing/`
- `docs/roadmap/`

Documentation must describe the actual implementation.

Do not document planned functionality as already implemented.

# 17. FINAL ACCEPTANCE CRITERIA

StuvCommerce is ready for its initial production release only when:

- The project builds successfully.
- Database migrations execute successfully.
- Core domain modules are implemented.
- REST contracts are documented and tested.
- Authentication and authorization work.
- Tenant isolation is validated.
- B2C purchase workflows work.
- B2B purchase workflows work.
- Pricing is calculated server-side.
- Inventory is concurrency-safe.
- Checkout is idempotent.
- Orders have valid state transitions.
- Payment integration contracts are implemented.
- Payment callbacks are validated.
- Critical events are reliably published.
- Webhook processing is idempotent.
- Critical workflows have integration tests.
- No known critical security vulnerabilities remain.
- Operational configuration is documented.
- Deployment is reproducible.

External provider credentials or unavailable third-party environments must be listed as external release dependencies rather than falsely marked as validated.

# 18. FINAL REPORT

When execution is complete, provide a factual engineering report containing:

## A. Repository transformation
- Initial state.
- Final state.
- Major architectural corrections.
- Modules implemented.
- Modules refactored.

## B. Functional capabilities
- Completed capabilities.
- Partially completed capabilities.
- Pending capabilities.

## C. API inventory
- REST endpoints.
- GraphQL capabilities.
- Authentication requirements.
- Documentation locations.

## D. Database
- Migrations.
- Main entities.
- Constraints.
- Indexes.
- Tenant isolation strategy.

## E. Testing
- Build result.
- Unit test result.
- Integration test result.
- Security test result.
- End-to-end test result.

Report actual test counts and results, not estimates.

## F. Production readiness
- Security findings.
- Performance findings.
- Infrastructure requirements.
- External dependencies.
- Known limitations.
- Remaining release blockers.

## G. Next actions
List only the actions genuinely required to move the implementation into production.

# 19. EXECUTION COMMAND

Start immediately.

First inspect the repository and establish the real current state.

Perform the complete audit.

Then autonomously correct the architecture, implement the commercial engine, complete the APIs, implement B2B and B2C workflows, validate security and tenant isolation, execute tests, correct failures and update documentation.

Do not stop after generating the audit.

Do not stop after creating a roadmap.

Do not stop after implementing CRUD operations.

Do not stop after a successful compilation.

Continue until the available scope has been implemented and validated to the highest achievable level.

If the environment imposes execution limits, prioritize completing and validating P0 before expanding into P1 and P2.

**The objective is a working, tested and documented StuvCommerce backend, not a collection of architectural documents or unfinished code.**

**STUVCOMMERCE — Commerce without boundaries.**

**Developed by STUVVION (ZXHUB S.A.S.)**