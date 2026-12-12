# Documentation

Technical documentation is maintained with the application source. The root [README](../README.md) provides the feature overview, technology badges and quick start.

## Application

- [Application architecture](architecture/application-overview.md) — runtime components, module boundaries, API and persistence.
- [Reservation-to-invoice workflow](usage/reservation-to-invoice.md) — staff workflow supported by the Angular interface.
- [Reservation authorization](reservation-authorization.md) — access rules for reservation operations.
- [Floor-plan authorization](floorplan-authorization.md) — table and layout permissions.
- [Billing and announcement authorization](billing-announcement-authorization.md) — role permissions for invoices and announcements.
- [Checkout retry integrity](checkout-idempotency.md) — idempotency contract, concurrency and data integrity.
- [Create-operation integrity](create-operation-integrity.md) — request identifiers and creation semantics.

## Development

- [Local setup](development/local-setup.md) — Docker Compose, configuration and application profiles.
- [Frontend development](development/frontend.md) — Angular development and build commands.
- [Backend development](development/backend.md) — Spring Boot configuration and execution.
- [Database migrations](../backend/src/main/resources/db/migrations/README.md) — migration ownership and schema history.

## Testing

- [External test framework developer guide](architecture/external-test-framework-developer-guide.md) — API and browser test organization.
- [Developer verification](architecture/test-framework-developer-verification.md) — repeatable local and CI test commands.
- [Test framework specification](architecture/test-framework-architecture-specification.md) — architecture and module contracts.
- [Architecture decisions](architecture/test-framework-adrs.md) — accepted ADRs.
- [Test parity matrix](architecture/test-framework-parity-matrix.md) — original assertion inventory.
- [Cutover ledger](architecture/test-framework-cutover-ledger.md) — migration coverage and acceptance evidence.
- [Disposable test infrastructure](../infra/testing/README.md) — environment ownership and safeguards.
- [Recovery tests](../infra/testing/recovery/README.md) — persistence and restore checks.
- [GitHub Actions](https://github.com/amer-alkojjeh/restaurant-service-system/actions) — workflow execution history and logs.

## Deployment and release

- [Staging acceptance](staging-acceptance.md) — independent environment acceptance and evidence.
- [Production release checklist](production-release.md) — deployment conditions and data protection.

The checked-in Azure deployment workflows are manual. A passing build is not proof of an operational Azure deployment.

## Records

- [Testing architecture handoff](handoffs/2026-12-08-testing-architecture-handoff.md) — historical handoff.
- [Superseded Java testing migration proposal](tasks/replace-python-with-java-testing.md) — historical proposal; the accepted testing framework retains Python for external API and browser tests.

Open tasks and defects are tracked in [GitHub Issues](https://github.com/amer-alkojjeh/restaurant-service-system/issues), not in this index.
