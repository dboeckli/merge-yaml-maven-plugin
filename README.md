# merge-yaml-maven-plugin

Maven plugin to merge YAML files. Drop-in replacement for the unmaintained
`cd.connect.maven:merge-yaml-plugin` (Apache-2.0), with modernized dependencies
and Maven 4 compatibility.

## Coordinates

```xml
<plugin>
  <groupId>io.github.dboeckli</groupId>
  <artifactId>merge-yaml-maven-plugin</artifactId>
  <version>1.0.0-SNAPSHOT</version>
</plugin>
```

Goal prefix: `merge-yaml`, goal: `mergeYaml`.

## Usage

```xml
<plugin>
  <groupId>io.github.dboeckli</groupId>
  <artifactId>merge-yaml-maven-plugin</artifactId>
  <version>1.0.0-SNAPSHOT</version>
  <executions>
    <execution>
      <id>merge-values-yaml-files</id>
      <goals>
        <goal>mergeYaml</goal>
      </goals>
      <phase>process-resources</phase>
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

### Parameters

| Parameter | Default | Description |
| --- | --- | --- |
| `files` | required | YAML files to merge, in order |
| `finalYaml` | required | Output file |
| `flowStyle` | `AUTO` | SnakeYAML flow style (`AUTO`, `BLOCK`, `FLOW`) |
| `varSubstitution` | `MUSTACHE` | `MUSTACHE` substitutes environment variables into each file before parsing; `NONE` disables substitution |
| `indentSize` | ignored | Accepted for configuration compatibility; not applied |
| `lineLength` | ignored | Accepted for configuration compatibility; not applied |

Merge semantics: maps are merged recursively, lists are appended, scalar values
from later files override earlier ones.

## Build

```sh
mvn verify
```

Requires JDK 17+ and Maven 3.10+ or Maven 4.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).
