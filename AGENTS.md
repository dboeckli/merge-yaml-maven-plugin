# AGENTS.md

## Project
Single-module Maven plugin (`packaging: maven-plugin`, Java 17 release). Goal prefix `merge-yaml`, single goal `mergeYaml` in `MergeYamlMojo`; merge logic lives in package-private `YamlMerger` (`src/main/java/io/github/dboeckli/maven/`). Drop-in replacement for `cd.connect.maven:merge-yaml-plugin`.

## Commands
- Full build: `./mvnw verify` (runs format checks in `validate`, JUnit 6 unit tests, then `maven-invoker-plugin` ITs, plus JaCoCo report to `target/site/jacoco/jacoco.xml`).
- Formatting is enforced in `validate`: `spring-javaformat-maven-plugin` (`validate` goal, Java via `.springjavaformatconfig` with spaces) and `spotless-maven-plugin` (`check` goal: pom sortPom, markdown flexmark excluding `AGENTS.md`/`CLAUDE.md`, JSON prettier, application YAML prettier, shell shfmt 3.15.0). Fix with `./mvnw spring-javaformat:apply spotless:apply`; check only with `./mvnw validate`.
- Single unit test: `./mvnw test -Dtest=YamlMergerTest#mergesMapsRecursivelyAndOverridesScalars`.
- Single IT: `./mvnw verify -Dinvoker.test=<it-dir-name>` (e.g. `two-files-flow`). ITs install the plugin into `target/local-repo` and run projects under `src/it/` using `src/it/settings.xml`.
- Release to Maven Central: `./mvnw -B -Pcentral release:prepare release:perform` (CI via `release.yml`; profile `central` adds GPG signing, sources/Javadoc JARs and the Central publishing plugin).
- Plugin docs: `./mvnw site` (generates `target/site/plugin-info.html` via `maven-plugin-report-plugin`). `pages.yml` builds the site from the release tag, stores versioned docs (`<version>/`, `latest/`, `versions.json`, landing page + root redirect) in the `gh-pages` branch via `.github/workflows/scripts/update_pages_site.py`, and deploys that tree.
- Local builds don't need `.github/workflows/maven-settings.xml`; CI passes it via `MAVEN_ARGS` and builds with Java 25. The wrapper and release workflow stay on Maven 3.10.3; Renovate proposes stable Maven 3.10.x and Maven 4 release-candidate wrapper updates as separate PRs (`allowedVersions`, `ignoreUnstable`, `separateMajorMinor`), and the Maven 4 PR is tested by the normal `./mvnw verify` build until Maven 4 is final. Renovate manages POM dependencies and the wrapper.

## Testing
- Unit tests live in `src/test/java/io/github/dboeckli/maven/`: `YamlMergerTest` calls `YamlMerger.merge` directly; `MergeYamlMojoTest` executes the Mojo against temp files.
- ITs are directories under `src/it/` with `pom.xml`, `invoker.properties`, inputs under `src/main/yaml/`, and `verify.groovy`. Success ITs compare generated YAML to `expected.yaml` after normalizing CRLF/LF; failure ITs set `invoker.buildResult=failure` and assert the error in `build.log`.
- Invoker reports land in `target/invoker-reports/`; CI converts them to JUnit XML via `.github/workflows/scripts/invoker_to_junit.py` and uploads native reports/build logs as the `maven-invoker-reports` artifact.
- IT plugin coordinates are templated (`@project.groupId@`, etc.); existing ITs bind `generate-resources` despite the Mojo's default phase `INITIALIZE`.

## Implementation notes
- `varSubstitution` (`MUSTACHE` default, `NONE`) is a `String` parsed via `VarSubstitution.valueOf(...)`; MUSTACHE substitutes variables into each file **before** YAML parsing via JMUSTACHE (`defaultValue("")`, missing variables become empty).
- `varSubstitutionScope` (`ENV` default, `ALL`) controls the substitution scope: `ENV` uses `System.getenv()`; `ALL` adds JVM system properties and Maven project properties (`project.*` and POM `<properties>`) with precedence project > system > environment. `escapeHtml` (default `true`) selects the JMUSTACHE escaper.
- `skip` exits before file IO; `indentSize`/`lineLength` are applied to `DumperOptions` when > 0 (0 keeps SnakeYAML defaults; negative values fail).
- `flowStyle` is `DumperOptions.FlowStyle` (`AUTO`/`BLOCK`/`FLOW`), applied to both `Yaml` load and dump options.
- Merge semantics: recursive map merge, list append, later scalar overrides earlier; list/non-list or map/scalar conflicts throw `IllegalArgumentException`. `null` values are kept.
- YAML inputs are loaded with SnakeYAML `SafeConstructor` and safe `LoaderOptions` defaults; custom/global tags are rejected.
- Merge result uses `LinkedHashMap` and is written UTF-8 via `FileUtils.write`; expected YAML output depends on key insertion order.
- No `docs/agents/*` or other repo instruction config exists; don't invent one.
