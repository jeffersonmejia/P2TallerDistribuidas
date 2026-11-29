# Agent Instructions — Restaurant DBMS

## Purpose and communication

- Implement and maintain this academic restaurant-order application and its demonstrations of SOLID, Proxy, Observer, Adapter, Circuit Breaker, ACID transactions, concurrency, PostgreSQL persistence, and error handling.
- The user is responsible for the academic report. Work on application code and code-adjacent files only; do not draft the report, analysis answers, evidence matrix, screenshots, or submission narrative. Share factual implementation and verification results in the conversation for the user to use in their report.
- Communicate with the user in Spanish. Write source code, identifiers, comments, README content, technical documentation, and commit messages in English. User-facing application text and API error messages remain in Spanish.
- Do not claim a feature or scenario works unless it has been implemented and verified. Do not fabricate test results, logs, database state, screenshots, deployments, or authorization.

## Project scope and invariants

- Backend: Java 25, Spring Boot, Spring Data JPA/Hibernate, PostgreSQL, and Flyway. Frontend: React, Vite, Material Design 3, and CSS Modules. The payment simulator is local and uses no real payment provider.
- Preserve the existing technology stack, application behavior, architecture, and user changes. Docker Compose runs PostgreSQL only; backend, frontend, and simulator run locally with reproducible instructions.
- Organize code by feature (`orders`, `payments`, `customers`, `catalog`, `audit`, `demonstrations`); use `domain/`, `application/`, `infrastructure/`, and `presentation/` within a feature as needed. Follow hexagonal boundaries.
- `DEMO_OPERATOR` is a fixed academic audit actor, not an authenticated identity. Implement only the authentication, authorization, and rate-limiting controls explicitly required by the active lab requirements; do not present the audit actor as a credential or add JWT or unrelated identity infrastructure.
- Preserve the order flow: pending → edit → payment → completed; cancellation is logical and available only before payment. A confirmed payment requires a pending order with at least one item and a backend-recalculated `BigDecimal` total.
- Prevent duplicate payments with a transaction lock on the order and a persistent unique constraint. Keep database transactions closed during long external HTTP calls; revalidate under lock before persisting. Simulated authorization does not move real money and must be idempotent by operation key.
- Inject rollback failures after order/detail/payment writes and `flush`, before commit. Publish completed-order events only after commit. Keep audit records of attempts and rejections separate from evidence of transaction atomicity.
- External payment failures leave the order pending with no confirmed payment. Demonstrate real Circuit Breaker transitions (CLOSED → OPEN → HALF_OPEN → CLOSED, and back to OPEN after a failed probe); do not fake breaker state.

## Architecture and implementation rules

- `domain/` contains domain models, invariants, pure logic, and contracts without Spring, JPA, or HTTP imports. `application/` contains use cases, orchestration, ports, transaction boundaries, and application events. `infrastructure/` contains persistence mappings, adapters, clients, resilience, and technical configuration. `presentation/` contains REST controllers, request/response DTOs, input validation, and HTTP error mapping.
- Do not share JPA entities or access another feature's repositories directly. Integrate features through public application interfaces. Keep `shared/` for genuinely cross-cutting concerns only.
- Use constructor injection, small purpose-specific ports, and no circular dependencies. Add layers or interfaces only when they provide a verifiable benefit.
- Keep responsibilities separate. Payment adapters translate the internal contract to the simulator's HTTP contract; the Proxy performs its explicit audit/idempotency role; Observer has at least two independent subscribers and does not publish completion for rolled-back operations.
- Preserve original SQL scripts in `database/original/` with attribution and source URL; never edit them. Verify quoted identifiers, columns, defaults, keys, constraints, and seed data before mapping them.
- Use one reproducible database bootstrap path: Flyway baseline migrations for original schema and seed scripts, followed by versioned migrations. Never bootstrap the destructive example-query script. Set `spring.jpa.hibernate.ddl-auto=validate`; do not use Hibernate to create or alter schema.
- Prefer explicit JPA mappings and small justified migrations over rewriting original tables. Keep demo data repeatable and constraint-safe. PostgreSQL backups use custom format (`pg_dump -F c`) and must be restorable to a clean database. Never package real secrets.

## Laboratory requirements

- Treat the active lab `requirements.md` as authoritative for its required HTTP error scenarios, PostgreSQL/transaction scenarios, and acceptance criteria. Implement real controls and genuine upstream failure paths; do not hardcode status responses to mimic them.
- Add the requested Google Sheets integration through editable Google Apps Script source. Sheets is a complementary store and must not replace PostgreSQL or weaken its transaction guarantees. Keep credentials outside version control, document reproducible setup in code-adjacent project documentation, classify integration failures safely, and never claim deployment, authorization, or successful exchange without direct verification.
- Use `pnpm` for frontend and payment-simulator package management and scripts. Migrate related workflows, scripts, CI, and code-adjacent instructions; generate the appropriate lockfiles and remove superseded npm lockfiles once migration is verified.

## Skills

- Inspect installed global skills and use only those relevant to the actual change. Read each selected skill's `SKILL.md` and any required references before applying it; repository code, manifests, and these instructions remain authoritative.
- For Spring Boot and Java changes, use `java-springboot`; add `java-hibernate-jpa` for persistence mappings/queries, `spring-security` only if an authentication/authorization task is in scope, `spring-boot-testing` for Spring tests, and `java-development` for framework-neutral Java concerns.
- For HTTP/API design use `domain-web`; use `openapi-spec-generation` only when the API contract/spec changes. For Compose changes use `docker-compose-patterns`; for workflow changes use `github-actions-templates`; for technical Markdown/README edits use `professional-documentation`.
- Do not load unrelated skills or install skills unless the user asks.

## Quality, security, and interface

- Inspect applicable `AGENTS.md`, `requirements.md`, `README.md`, component instructions, Git status, architecture, and relevant tests before editing. Read `context.md` if it exists. Use `rg`/`rg --files` for code search and inspect the diff after edits.
- Preserve unrelated work. Never overwrite or discard user changes. Coordinate shared API/DTO, build manifest, Flyway, or cross-feature changes with the project owner before modifying them.
- Use centralized `@RestControllerAdvice` error handling. Return clear Spanish messages and a correlation ID where supported; never expose stack traces, SQL, internal codes, credentials, or paths to clients. Log useful technical context without sensitive data.
- Keep secrets out of source control. `.env.example` may contain placeholders; `.env` and real credentials must not be committed. Ignore build output, dependencies, logs, and temporary files.
- Keep failure-injection controls available only in the local `demo` profile and visibly identify them as laboratory tools. The normal profile must not expose those controls.
- Compose should use least privilege, resource limits, a dedicated minimal-access network, and loopback-only published ports when local apps need access. Keep secrets out of YAML.
- Maintain keyboard access, visible focus, labels, accessible states, and adequate contrast. Avoid broad inline styles, feature-specific global CSS, redundant page titles, and generic filler headings. Use a consistent React-compatible icon set.

## Git and collaboration

- Inspect the current branch and working tree before any Git operation. Preserve the user's branch, local changes, and untracked files.
- Do not commit, merge, rebase, reset, delete branches, or delete worktrees. A push is allowed only when active user requirements explicitly require publishing a named archival branch; never force-push or overwrite an existing remote branch. The user performs implementation commits and merges. Suggest a focused Conventional Commit message in the final update when useful.
- Do not rename, move, or broadly refactor shared directories without explicit task need. Report conflicts and propose a focused patch instead of overwriting another contributor's work.

## Completion and verification

- Run relevant builds, lint, and existing tests for the changed components when implementation is ready; report exact commands and outcomes, including checks not run. Do not add or run tests unless the user or applicable requirements request testing.
- Verify database behavior using PostgreSQL when the task requires persistence claims. Do not describe a planned or mocked result as an observed result.
- Keep README and code-adjacent setup instructions accurate: startup, environment variables, restoration, rollback, concurrency, and Circuit Breaker scenarios as applicable. Do not create the academic PDF report or its evidence package.
- Treat phase documents and acceptance requirements as gates when the task uses the staged workflow; do not mark a phase complete before its required checks pass.
