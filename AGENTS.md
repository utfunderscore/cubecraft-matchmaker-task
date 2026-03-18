# AGENTS.md
# Guidance for agentic coding in this repo.
# Keep this file updated as build/test/lint conventions evolve.

## Project snapshot
- Stack: Java 21, Quarkus (Gradle Kotlin DSL).
- Primary entry: REST resources in `src/main/java`.
- Tests: JUnit 5 with Quarkus test harness.

## Build, run, lint, test
Use the Gradle wrapper unless explicitly told otherwise.

### Dev mode
- Run dev server: `./gradlew quarkusDev`
- Dev UI: `http://localhost:8080/q/dev/`

### Build
- Standard build: `./gradlew build`
- Uber-jar: `./gradlew build -Dquarkus.package.jar.type=uber-jar`
- Native build (local): `./gradlew build -Dquarkus.native.enabled=true`
- Native build (container): `./gradlew build -Dquarkus.native.enabled=true -Dquarkus.native.container-build=true`

### Test
- All tests: `./gradlew test`
- Native integration tests: `./gradlew integrationTest`

### Run a single test
Gradle uses the `--tests` filter for JUnit 5.
- Single class:
  `./gradlew test --tests "org.readutf.ccmatchmaker.QueueResourceTest"`
- Single method:
  `./gradlew test --tests "org.readutf.ccmatchmaker.QueueResourceTest.testHelloEndpoint"`
- Integration test class:
  `./gradlew integrationTest --tests "org.readutf.ccmatchmaker.QueueResourceIT"`

### Lint / static analysis
No dedicated lint task is configured in the build files.
- Use Gradle verification: `./gradlew check`
- If new linting tools are added, list them here.

## Code style and conventions
Follow the existing Java/Quarkus conventions in the repo.

### Language and formatting
- Java version: 21.
- Encoding: UTF-8 (set in `build.gradle.kts`).
- Keep lines readable; prefer one statement per line.
- Braces on the same line; use standard 4-space indentation.

### Packages and files
- Package prefix: `org.readutf.ccmatchmaker`.
- Keep API resources under `api`, queue logic under `queue`.
- Place request/response DTOs in `api/requests` or similar.

### Imports
- Use explicit imports, no wildcards.
- Group imports: Java/Jakarta first, then third-party, then project.
- Static imports are acceptable for test assertions and RestAssured.

### Naming
- Classes: `UpperCamelCase`.
- Methods/fields: `lowerCamelCase`.
- Constants: `UPPER_SNAKE_CASE`.
- Enums: `UPPER_SNAKE_CASE` values.
- REST paths are lower-case (e.g., `/queue`, `/matchmake`).

### Types and immutability
- Prefer `record` for simple DTOs (see `JoinQueueRequest`).
- Favor `final` fields and immutable collections when possible.
- Expose read-only views (e.g., `List.copyOf(...)`).

### Validation and input handling
- Use Jakarta Bean Validation annotations on request bodies.
- Reject malformed IDs early; return appropriate HTTP status.
- Keep validation messages concise and client-facing.

### Error handling
- For API resources, return explicit HTTP status codes.
- Avoid leaking internal exceptions to clients.
- Prefer domain-specific exceptions for queue logic when needed.

### REST resource conventions
- Annotate with `@Path`, `@Produces`, `@Consumes`.
- Use `Response` for status-only returns; return typed payloads for JSON lists.
- Keep resource methods small; delegate to services.

### Dependency injection
- Use `@Inject` for Quarkus-managed beans.
- Prefer constructor injection if new classes are added and complexity grows.

### Collections and concurrency
- Use `EnumMap` for enum-keyed maps (as in `QueueService`).
- Use `LinkedHashMap` when insertion order matters.
- If adding multi-threaded access, add synchronization or switch to concurrent structures.

### Time and IDs
- Use `UUID` for player IDs.
- Use `LocalDateTime` for timestamps unless time zones matter.

### Tests
- Use `@QuarkusTest` for unit/integration style HTTP tests.
- Keep tests deterministic and isolated.
- Use RestAssured for HTTP assertions.

## Repo-specific notes
- There are no Cursor rules in `.cursor/rules/` or `.cursorrules`.
- There are no Copilot instructions in `.github/copilot-instructions.md`.

## Adding new guidance
- Update this file if build/test commands change.
- Add any new lint/format tools when introduced.
