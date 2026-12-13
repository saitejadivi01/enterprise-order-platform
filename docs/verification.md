# Verification status

Checks executed during artifact creation:

- Parsed the Maven POM as XML and all YAML files with a YAML parser.
- Checked both demo scripts with `bash -n`.
- Compiled the dependency-free Java domain types using JDK 21 and ran an exhaustive nine-pair state transition check (passed).

Not executed in the creation environment: Maven dependency resolution, full application compilation, JUnit/Mockito tests, PostgreSQL integration tests, Docker build, live API smoke test, JWT provider integration, CI and performance benchmarks. Maven and Docker were unavailable and Maven Central DNS resolution failed. The included workflow and tests are intended to validate the full build on a GitHub runner; a green run has not yet been established. The local integration test database must be disposable because tests truncate application tables.
