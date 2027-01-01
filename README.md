# merge-yaml-maven-plugin

[![Maven Build](https://github.com/dboeckli/merge-yaml-maven-plugin/actions/workflows/maven-build.yml/badge.svg?branch=main)](https://github.com/dboeckli/merge-yaml-maven-plugin/actions/workflows/maven-build.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.dboeckli/merge-yaml-maven-plugin)](https://central.sonatype.com/artifact/io.github.dboeckli/merge-yaml-maven-plugin)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=dboeckli_merge-yaml-maven-plugin&metric=alert_status)](https://sonarcloud.io/project/overview?id=dboeckli_merge-yaml-maven-plugin)

**Docs:** <https://dboeckli.github.io/merge-yaml-maven-plugin/> · **Plugin Docs:** <https://dboeckli.github.io/merge-yaml-maven-plugin/latest/plugin-info.html> · **Renovate:** <https://github.com/dboeckli/merge-yaml-maven-plugin/issues/4>

Maintained, standalone replacement for the unmaintained Maven plugin
`cd.connect.maven:merge-yaml-plugin` (`1.4`). Merges multiple YAML files into a
single output file, with modernized dependencies and Maven 4 compatibility.

## Origin

This project is a fork of the original plugin and is licensed under
Apache-2.0:

- **Original project:** [`cd.connect.maven:merge-yaml-plugin`](https://github.com/featurehub-io/java-cloud-utils/tree/master/maven-plugins/merge-yaml-plugin)
  — <https://github.com/featurehub-io/java-cloud-utils/tree/master/maven-plugins/merge-yaml-plugin>
  (Connect / Richard Vowles; `1.5-SNAPSHOT` was never released, last Maven Central
  release was `1.4` from 2022-02-18).
- **Upstream of the merge logic:** [`cobbzilla/merge-yml`](https://github.com/cobbzilla/merge-yml)
  (Jonathan Cobb, Apache-2.0).
- **Motivation / consumer migration:** [dboeckli/opencode-sandbox-kit#328](https://github.com/dboeckli/opencode-sandbox-kit/issues/328).

See [`NOTICE`](NOTICE) for attribution details.

## Coordinates

```xml
<plugin>
  <groupId>io.github.dboeckli</groupId>
  <artifactId>merge-yaml-maven-plugin</artifactId>
  <version>1.0.0</version>
</plugin>
```

- Goal prefix: `merge-yaml`
- Goal: `mergeYaml`
- Packaging: `maven-plugin`
- Requires: JDK 17+ (CI builds with JDK 25), Maven 3.10+ or Maven 4

Releases are published to Maven Central:
[`io.github.dboeckli:merge-yaml-maven-plugin`](https://central.sonatype.com/artifact/io.github.dboeckli/merge-yaml-maven-plugin/1.0.0)
· [POM](https://repo1.maven.org/maven2/io/github/dboeckli/merge-yaml-maven-plugin/1.0.0/merge-yaml-maven-plugin-1.0.0.pom)
· [JAR](https://repo1.maven.org/maven2/io/github/dboeckli/merge-yaml-maven-plugin/1.0.0/merge-yaml-maven-plugin-1.0.0.jar)
· [maven-metadata.xml](https://repo1.maven.org/maven2/io/github/dboeckli/merge-yaml-maven-plugin/maven-metadata.xml).
Snapshots are published to GitHub Packages:
`https://maven.pkg.github.com/dboeckli/merge-yaml-maven-plugin`.

## Usage

```xml
<plugin>
  <groupId>io.github.dboeckli</groupId>
  <artifactId>merge-yaml-maven-plugin</artifactId>
  <version>1.0.0</version>
  <executions>
    <execution>
      <id>merge-values-yaml-files</id>
      <phase>process-resources</phase>
      <goals>
        <goal>mergeYaml</goal>
      </goals>
      <configuration>
        <files>
          <file>${project.build.directory}/helm-charts/values.yaml</file>
          <file>${project.build.directory}/helm-charts/dependencies-values.yaml</file>
        </files>
        <finalYaml>${project.build.directory}/helm-charts/values.yaml</finalYaml>
        <flowStyle>BLOCK</flowStyle>
        <varSubstitution>MUSTACHE</varSubstitution>
      </configuration>
    </execution>
  </executions>
</plugin>
```

The configuration is drop-in compatible with `cd.connect.maven:merge-yaml-plugin`.

### Parameters

|       Parameter        |       Default        |                                                                                      Description                                                                                      |
|------------------------|----------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Parameter              | Default              | Description                                                                                                                                                                           |
| ---                    | ---                  | ---                                                                                                                                                                                   |
| `files`                | required             | YAML files, globs or directories to merge, in declaration order (see [File resolution](#file-resolution))                                                                             |
| `baseDir`              | `${project.basedir}` | Base directory used to resolve relative `files` entries and `finalYaml`; absolute paths are unchanged                                                                                 |
| `check`                | `false`              | Check mode: compute the result and fail if `finalYaml` is missing or differs, without writing it                                                                                      |
| `logFiles`             | `false`              | Logs the resolved input files in merge order at `INFO` level                                                                                                                          |
| `finalYaml`            | required             | Output file (relative paths resolved against `baseDir`)                                                                                                                               |
| `ignoreMissingFiles`   | `false`              | Skips missing literal files, empty globs and empty directories with a `WARN`; fails if no files remain                                                                                |
| `listMergeStrategy`    | `APPEND`             | List merge behavior: `APPEND`, `REPLACE`, `PREPEND` or `UNIQUE`                                                                                                                       |
| `nullHandling`         | `KEEP`               | Null handling for mapping values: `KEEP`, `SKIP` or `REMOVE`                                                                                                                          |
| `keyIgnorePrefix`      | empty (disabled)     | Case-sensitive key prefix whose matching keys are ignored at all map levels before merging                                                                                            |
| `preserveComments`     | `false`              | Opt-in comment-preserving merge via SnakeYAML Engine node trees (YAML 1.2 Core schema; layout may differ)                                                                             |
| `flowStyle`            | `AUTO`               | SnakeYAML flow style: `AUTO`, `BLOCK` or `FLOW`                                                                                                                                       |
| `varSubstitution`      | `MUSTACHE`           | `MUSTACHE` substitutes variables into each file before parsing; `NONE` disables substitution                                                                                          |
| `varSubstitutionScope` | `ENV`                | `ENV` uses environment variables; `ALL` also exposes JVM system properties and Maven project properties (`project.*`, POM `<properties>`); precedence: project > system > environment |
| `escapeHtml`           | `true`               | For `MUSTACHE`: `false` disables HTML escaping of `{{VAR}}` values                                                                                                                    |
| `skip`                 | `false`              | Skips the merge execution completely (useful via `-Dmerge-yaml.skip=true`)                                                                                                            |
| `indentSize`           | `0`                  | Indentation applied to `DumperOptions` when > 0; `0` keeps SnakeYAML default                                                                                                          |
| `lineLength`           | `0`                  | Line width applied to `DumperOptions` when > 0; `0` keeps SnakeYAML default                                                                                                           |

### File resolution

- `files` entries are processed in declaration order. Each entry is either a
  literal file, a glob, or an existing directory:
  - Literal files are used as-is (missing files fail the build as before).
  - Globs use `java.nio.file` glob syntax (`*`, `?`, `[...]`, `{...}`, `**`)
    and are matched relative to `baseDir` (absolute patterns stay absolute).
  - Directories are expanded **recursively** to all `*.yaml` and `*.yml` files.
- Each glob or directory expands to files sorted by their `/`-normalized path
  relative to `baseDir` (case-sensitive lexicographic order).
- Resolved files are deduplicated: a file matched by multiple entries is merged
  once, at its first occurrence.
- A glob that matches nothing, or a directory containing no YAML files, fails
  the build with a clear message.
- With `ignoreMissingFiles=true`, missing literal files, empty globs and empty
  directories are skipped with a `WARN` instead; the build still fails if no
  input files remain after skipping.
- `finalYaml` is resolved against `baseDir` when relative.

### Check mode

With `check=true` the computed YAML is compared byte-for-byte (UTF-8) against
`finalYaml`:

- Identical: build succeeds, nothing is written.
- Different: build fails with `Check failed: <finalYaml> is out of date`.
- Missing: build fails with `Check failed: <finalYaml> does not exist`.

`skip=true` takes precedence over `check`.

### Merge semantics

- Maps are merged recursively.
- Scalar values from later files override earlier values.
- Lists are merged according to `listMergeStrategy` at every nesting depth:
  - `APPEND` (default): later elements are appended.
  - `REPLACE`: a later list replaces the earlier list.
  - `PREPEND`: later elements are placed before earlier elements.
  - `UNIQUE`: later elements are appended, deduplicated by `equals`; the first
    occurrence wins and order is preserved (also within a single file).
- Lists cannot be merged with non-lists, and a map cannot be merged into a scalar
  regardless of `listMergeStrategy` (the build fails with an
  `IllegalArgumentException`).
- `nullHandling` applies to mapping values at every nesting depth (list
  elements containing `null` are untouched):
  - `KEEP` (default): `null` sets/overrides the key and stays in the output.
  - `SKIP`: `null` entries are ignored (never added, never override).
  - `REMOVE`: `null` deletes an existing key (no-op if absent).
- `keyIgnorePrefix` (non-empty, case-sensitive `startsWith`) removes matching
  keys at all map levels, including maps inside lists, **before** merging; they
  therefore cause no conflicts and never appear in the output. An empty prefix
  disables the feature.
- Files are read and written as UTF-8.
- YAML inputs are loaded with SnakeYAML `SafeConstructor`; custom/global tags
  (e.g. `!!java.net.URL`) are rejected and fail the build.

### Preserving comments

With `preserveComments=true`, inputs are parsed and merged as SnakeYAML Engine
node trees instead of Java collections, so YAML comments survive the merge:

- Documented comment slots (block/head, inline, end) are merged independently:
  a later non-empty comment overrides the earlier one; an absent comment keeps
  the earlier comment (base documentation from the first file survives overlays).
- New keys/values keep their comments; keys removed by `nullHandling=REMOVE` or
  `keyIgnorePrefix` lose their comments; `SKIP` ignores null entries and comments.
- List strategies keep comments attached to elements: `APPEND`/`PREPEND` keep
  both sides, `REPLACE` takes the later list including comments, `UNIQUE` keeps
  the first occurrence (and its comments) and drops duplicates.
- This path uses YAML 1.2 `CoreSchema`; plain scalars such as `yes`/`no` or
  timestamps may resolve differently than the default classic SnakeYAML path.
  Output formatting/blank lines may also differ slightly.
- Anchors/aliases, flow-collection comments, complex non-scalar keys and exact
  whitespace/blank-line preservation are out of scope.
- Default `preserveComments=false` keeps the classic path unchanged; see
  [`docs/adr/0001-comment-preserving-merge.md`](docs/adr/0001-comment-preserving-merge.md).

## Build

```sh
./mvnw verify
```

The build runs:

- JUnit 6 unit tests (`YamlMergerTest`, `MergeYamlMojoTest`) via Maven Surefire,
  producing JUnit XML reports in `target/surefire-reports`.
- `maven-invoker-plugin` integration tests under `src/it` (`two-files`,
  `two-files-flow`, `two-files-varsubstitution-none`, `merge-semantics`,
  `flow-style-block`, `mustache-substitution`, `errors-list-vs-non-list`,
  `errors-map-into-scalar`, `errors-unsafe-tag`, `config-options`, `globs`,
  `base-dir`, `check-mode`, `errors-check-mismatch`, `errors-no-match-glob`,
  `list-merge-strategy`, `null-handling`, `ignore-missing-files`,
  `key-ignore-prefix`, `errors-invalid-merge-option`, `preserve-comments`);
  Invoker reports are written to `target/invoker-reports`.
- `./mvnw site` generates the Maven site including plugin documentation
  (`target/site/plugin-info.html`).

## CI

GitHub Actions workflow [`maven-build.yml`](.github/workflows/maven-build.yml):

- Pull requests: `./mvnw verify` (no deploy).
- Push to `main`/`master`/`feature/**`/`release/**` and scheduled runs:
  `./mvnw deploy` as a branch-versioned snapshot to GitHub Packages.
- Maven 4 compatibility is tested via Renovate: the wrapper and release
  workflow stay on Maven 3.10.3, while Renovate proposes stable Maven 3.10.x
  and Maven 4 release-candidate wrapper updates as separate PRs. The Maven 4 PR
  runs the normal `./mvnw verify` build (unit tests and Invoker ITs) and stays
  unmerged until Maven 4 is final.
- Uses the committed Maven settings (Maven Central mirror + GitHub Packages server).
- Publishes Surefire and Maven Invoker IT reports (converted to JUnit XML) to the pull
  request checks and uploads native Invoker reports/build logs as the
  `maven-invoker-reports` artifact.
- Runs SonarCloud analysis on non-PR builds (JaCoCo coverage report):
  [dboeckli_merge-yaml-maven-plugin](https://sonarcloud.io/project/overview?id=dboeckli_merge-yaml-maven-plugin).

GitHub Actions workflow [`pages.yml`](.github/workflows/pages.yml):

- Deploys the static project page from [`docs/`](docs) to GitHub Pages on push to `main`
  (or manual `workflow_dispatch`): <https://dboeckli.github.io/merge-yaml-maven-plugin/>.

## Release

Snapshots are published to GitHub Packages. Release versions are published to Maven
Central (`io.github.dboeckli:merge-yaml-maven-plugin`) via the manual GitHub Actions
workflow [`release.yml`](.github/workflows/release.yml).

Required repository configuration:

- GitHub variable `MAVEN_SONATYPE_USER` and GitHub secret `MAVEN_SONATYPE_TOKEN`
  (Sonatype Central Portal user token)
- GitHub secrets `MAVEN_GPG_PRIVATE_KEY` and `MAVEN_GPG_PASSPHRASE`
- Existing release configuration: `RELEASE_TOKEN`, `CI_USER`, `CI_USER_EMAIL`
- Verified Sonatype Central Portal namespace `io.github.dboeckli`

Release steps:

1. Ensure `main` has a `-SNAPSHOT` version (e.g. `1.0.1-SNAPSHOT`).
2. Run the `Maven Release` workflow manually on `main` (`workflow_dispatch`). The optional
   `version` input selects the release version (e.g. `1.1.0`; a leading `v` is accepted).
   Leave it empty to release the current POM base version without `-SNAPSHOT`
   (e.g. `1.0.4-SNAPSHOT` → `1.0.4`). The version must be `MAJOR.MINOR.PATCH` and not
   lower than the current release base.
3. The workflow runs `./mvnw -B -Pcentral release:prepare release:perform` with
   `-DreleaseVersion=<version>` and `-DdevelopmentVersion=<next patch>-SNAPSHOT`: it creates the
   release commit/tag (`v<version>`, e.g. `v1.0.3`, so Renovate matches the GitHub Release
   and shows its release notes), attaches sources and Javadoc JARs, signs all artifacts
   with GPG and publishes the bundle via the Central Portal (`autoPublish=true`, waits for
   `published`), then commits the next `-SNAPSHOT` version. Older releases keep their
   legacy `merge-yaml-maven-plugin-<version>` tags.
4. After a successful publish it creates a GitHub Release for the release tag with
   auto-generated release notes (categories/exclusions configured in
   [`.github/release.yml`](.github/release.yml)).
5. The Pages workflow publishes versioned plugin docs under `/merge-yaml-maven-plugin/<version>/`
   and updates `/latest/` plus `versions.json` (stored in the `gh-pages` branch).

## License

Apache License 2.0. See [`LICENSE`](LICENSE) and [`NOTICE`](NOTICE).
