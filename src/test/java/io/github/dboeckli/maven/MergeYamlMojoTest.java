/*
 * Copyright 2026 dboeckli
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.dboeckli.maven;

import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.project.MavenProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MergeYamlMojoTest {

    @TempDir
    Path tempDir;

    @Test
    void executesAndWritesMergedYaml() throws Exception {
        Path first = tempDir.resolve("first.yaml");
        Files.writeString(first, "foo:\n  bar: one\n");
        Path second = tempDir.resolve("second.yaml");
        Files.writeString(second, "foo:\n  baz: two\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.finalYaml = output.toString();
        mojo.files = List.of(first.toString(), second.toString());
        mojo.flowStyle = DumperOptions.FlowStyle.BLOCK;
        mojo.varSubstitution = "NONE";

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        @SuppressWarnings("unchecked")
        Map<String, Object> foo = (Map<String, Object>) parsed.get("foo");
        assertEquals("one", foo.get("bar"));
        assertEquals("two", foo.get("baz"));
    }

    @Test
    void throwsMojoFailureExceptionWhenOutputCannotBeWritten() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo: bar\n");

        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.finalYaml = tempDir.toString();
        mojo.files = List.of(input.toString());
        mojo.flowStyle = DumperOptions.FlowStyle.AUTO;
        mojo.varSubstitution = "NONE";

        MojoFailureException error = assertThrows(MojoFailureException.class, mojo::execute);

        assertEquals("Unable to merge yaml", error.getMessage());
        assertTrue(error.getCause() instanceof IOException);
    }

    @Test
    void skipsExecutionWhenSkipIsEnabled() throws Exception {
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.skip = true;
        mojo.finalYaml = output.toString();
        mojo.files = List.of(tempDir.resolve("missing.yaml").toString());

        mojo.execute();

        assertFalse(Files.exists(output));
    }

    @Test
    void appliesIndentSize() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo:\n  bar: baz\n");
        Path output = tempDir.resolve("indented.yaml");

        MergeYamlMojo mojo = baseMojo(input, output);
        mojo.indentSize = 4;

        mojo.execute();

        assertEquals("foo:\n    bar: baz\n", Files.readString(output));
    }

    @Test
    void appliesLineLength() throws Exception {
        Path input = tempDir.resolve("items.yaml");
        Files.writeString(input, "items:\n  - alpha\n  - beta\n  - gamma\n");
        Path output = tempDir.resolve("wrapped.yaml");

        MergeYamlMojo mojo = baseMojo(input, output);
        mojo.flowStyle = DumperOptions.FlowStyle.FLOW;
        mojo.lineLength = 20;

        mojo.execute();

        String yaml = Files.readString(output);
        assertTrue(yaml.lines().count() > 1);
    }

    @Test
    void rejectsNegativeIndentAndLineLength() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo: bar\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo indentMojo = baseMojo(input, output);
        indentMojo.indentSize = -1;
        MojoFailureException indentError = assertThrows(MojoFailureException.class, indentMojo::execute);
        assertEquals("indentSize must not be negative", indentError.getMessage());

        MergeYamlMojo lineLengthMojo = baseMojo(input, output);
        lineLengthMojo.lineLength = -1;
        MojoFailureException lineLengthError = assertThrows(MojoFailureException.class, lineLengthMojo::execute);
        assertEquals("lineLength must not be negative", lineLengthError.getMessage());
    }

    @Test
    void substitutesProjectPropertiesWithScopeAllAndDisabledHtmlEscaping() throws Exception {
        Path input = tempDir.resolve("template.yaml");
        Files.writeString(input, """
                groupId: "{{project.groupId}}"
                artifactId: "{{project.artifactId}}"
                version: "{{project.version}}"
                name: "{{project.name}}"
                basedir: "{{project.basedir}}"
                buildDir: "{{project.build.directory}}"
                custom: "{{custom.prop}}"
                """);
        Path output = tempDir.resolve("scope-all.yaml");
        MavenProject project = project();
        project.getProperties().setProperty("custom.prop", "a&b");

        MergeYamlMojo mojo = baseMojo(input, output);
        mojo.varSubstitution = "MUSTACHE";
        mojo.varSubstitutionScope = "ALL";
        mojo.escapeHtml = false;
        mojo.project = project;

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals("test.group", parsed.get("groupId"));
        assertEquals("test-artifact", parsed.get("artifactId"));
        assertEquals("2.3.4", parsed.get("version"));
        assertEquals("Test Project", parsed.get("name"));
        assertEquals(project.getBasedir().getAbsolutePath(), parsed.get("basedir"));
        assertEquals(project.getBuild().getDirectory(), parsed.get("buildDir"));
        assertEquals("a&b", parsed.get("custom"));
    }

    @Test
    void buildScopeHonorsPrecedenceAndValidation() {
        Map<String, String> env = new HashMap<>();
        env.put("ENV_ONLY", "env");
        env.put("SHARED", "env");
        Properties systemProperties = new Properties();
        systemProperties.setProperty("SYS_ONLY", "sys");
        systemProperties.setProperty("SHARED", "sys");
        MavenProject project = project();
        project.getProperties().setProperty("PROJECT_ONLY", "project");
        project.getProperties().setProperty("SHARED", "project");

        Map<String, Object> allScope = MergeYamlMojo.buildScope(env, systemProperties, project, "ALL");
        assertEquals("env", allScope.get("ENV_ONLY"));
        assertEquals("sys", allScope.get("SYS_ONLY"));
        assertEquals("project", allScope.get("PROJECT_ONLY"));
        assertEquals("project", allScope.get("SHARED"));
        assertEquals("test.group", allScope.get("project.groupId"));

        Map<String, Object> envScope = MergeYamlMojo.buildScope(env, systemProperties, null, "ENV");
        assertEquals("env", envScope.get("ENV_ONLY"));
        assertNull(envScope.get("SYS_ONLY"));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> MergeYamlMojo.buildScope(env, systemProperties, project, "UNKNOWN"));
        assertTrue(error.getMessage().contains("Unsupported varSubstitutionScope: UNKNOWN"));
    }

    @Test
    void expandsGlobsInDeclarationOrderWithDeterministicSorting() throws Exception {
        Path yamlDir = tempDir.resolve("yaml");
        Files.createDirectories(yamlDir);
        Files.writeString(yamlDir.resolve("b.yaml"), "b: 1\n");
        Files.writeString(yamlDir.resolve("a.yaml"), "a: 1\n");
        Path extra = tempDir.resolve("extra.yaml");
        Files.writeString(extra, "extra: 1\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(extra, output);
        mojo.baseDir = tempDir.toFile();
        mojo.files = List.of("yaml/*.yaml", "extra.yaml");

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals(List.of("a", "b", "extra"), List.copyOf(parsed.keySet()));
    }

    @Test
    void expandsDirectoriesRecursivelyForYamlAndYml() throws Exception {
        Path yamlDir = tempDir.resolve("yaml");
        Path subDir = yamlDir.resolve("sub");
        Files.createDirectories(subDir);
        Files.writeString(yamlDir.resolve("a.yaml"), "a: 1\n");
        Files.writeString(subDir.resolve("b.yml"), "b: 1\n");
        Files.writeString(subDir.resolve("c.yaml"), "c: 1\n");
        Files.writeString(yamlDir.resolve("ignore.txt"), "ignored");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(output, output);
        mojo.baseDir = tempDir.toFile();
        mojo.files = List.of("yaml");

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals(List.of("a", "b", "c"), List.copyOf(parsed.keySet()));
    }

    @Test
    void resolvesRelativeInputsAndOutputAgainstBaseDir() throws Exception {
        Path base = tempDir.resolve("base");
        Path yaml = base.resolve("yaml/a.yaml");
        Files.createDirectories(yaml.getParent());
        Files.writeString(yaml, "foo: bar\n");

        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.baseDir = base.toFile();
        mojo.finalYaml = "result.yaml";
        mojo.files = List.of("yaml/a.yaml");
        mojo.flowStyle = DumperOptions.FlowStyle.BLOCK;
        mojo.varSubstitution = "NONE";

        mojo.execute();

        assertEquals("foo: bar\n", Files.readString(base.resolve("result.yaml")));
    }

    @Test
    void deduplicatesResolvedFilesKeepingFirstOccurrence() throws Exception {
        Path yaml = tempDir.resolve("yaml/a.yaml");
        Files.createDirectories(yaml.getParent());
        Files.writeString(yaml, "items:\n  - one\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(yaml, output);
        mojo.baseDir = tempDir.toFile();
        mojo.files = List.of("yaml/a.yaml", "yaml/*.yaml");

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        @SuppressWarnings("unchecked")
        List<Object> items = (List<Object>) parsed.get("items");
        assertEquals(List.of("one"), items);
    }

    @Test
    void resolvesAbsoluteGlobPatterns() throws Exception {
        Path yamlDir = tempDir.resolve("yaml");
        Files.createDirectories(yamlDir);
        Files.writeString(yamlDir.resolve("b.yaml"), "b: 1\n");
        Files.writeString(yamlDir.resolve("a.yaml"), "a: 1\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(output, output);
        mojo.baseDir = tempDir.toFile();
        mojo.files = List.of(yamlDir.resolve("*.yaml").toString());

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals(List.of("a", "b"), List.copyOf(parsed.keySet()));
    }

    @Test
    void failsOnMissingLiteralFileWhenIgnoreMissingFilesIsDisabled() throws Exception {
        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.baseDir = tempDir.toFile();
        mojo.finalYaml = tempDir.resolve("out.yaml").toString();
        mojo.files = List.of("missing.yaml");
        mojo.flowStyle = DumperOptions.FlowStyle.BLOCK;
        mojo.varSubstitution = "NONE";

        MojoFailureException error = assertThrows(MojoFailureException.class, mojo::execute);

        assertEquals("Unable to merge yaml", error.getMessage());
        assertFalse(Files.exists(tempDir.resolve("out.yaml")));
    }

    @Test
    void usesCurrentDirectoryWhenProjectHasNoBasedir() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo: bar\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(input, output);
        mojo.project = new MavenProject();

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals("bar", parsed.get("foo"));
    }

    @Test
    void logsResolvedFilesWhenEnabled() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo: bar\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(input, output);
        mojo.logFiles = true;

        mojo.execute();

        assertEquals("foo: bar\n", Files.readString(output));
    }

    @Test
    void failsOnNonMatchingGlobAndEmptyDirectory() throws Exception {
        Path yamlDir = tempDir.resolve("yaml");
        Files.createDirectories(yamlDir);
        Files.writeString(yamlDir.resolve("a.yaml"), "a: 1\n");

        MergeYamlMojo globMojo = new MergeYamlMojo();
        globMojo.baseDir = tempDir.toFile();
        globMojo.finalYaml = tempDir.resolve("out.yaml").toString();
        globMojo.files = List.of("yaml/*.missing");
        globMojo.varSubstitution = "NONE";
        IllegalArgumentException globError = assertThrows(IllegalArgumentException.class, globMojo::execute);
        assertEquals("No files matched pattern: yaml/*.missing", globError.getMessage());

        MergeYamlMojo missingDirMojo = new MergeYamlMojo();
        missingDirMojo.baseDir = tempDir.toFile();
        missingDirMojo.finalYaml = tempDir.resolve("out.yaml").toString();
        missingDirMojo.files = List.of("missing/*.yaml");
        missingDirMojo.varSubstitution = "NONE";
        IllegalArgumentException missingDirError = assertThrows(IllegalArgumentException.class,
                missingDirMojo::execute);
        assertEquals("No files matched pattern: missing/*.yaml", missingDirError.getMessage());

        Path emptyDir = tempDir.resolve("empty");
        Files.createDirectories(emptyDir);
        MergeYamlMojo dirMojo = new MergeYamlMojo();
        dirMojo.baseDir = tempDir.toFile();
        dirMojo.finalYaml = tempDir.resolve("out.yaml").toString();
        dirMojo.files = List.of("empty");
        dirMojo.varSubstitution = "NONE";
        IllegalArgumentException dirError = assertThrows(IllegalArgumentException.class, dirMojo::execute);
        assertEquals("No YAML files found in directory: empty", dirError.getMessage());
        assertFalse(Files.exists(tempDir.resolve("out.yaml")));
    }

    @Test
    void checkModeFailsWhenOutputMissingOrOutdatedAndNeverWrites() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo: bar\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo missingMojo = baseMojo(input, output);
        missingMojo.check = true;
        MojoFailureException missing = assertThrows(MojoFailureException.class, missingMojo::execute);
        assertEquals("Check failed: " + output + " does not exist", missing.getMessage());
        assertFalse(Files.exists(output));

        MergeYamlMojo writeMojo = baseMojo(input, output);
        writeMojo.execute();
        String written = Files.readString(output);

        MergeYamlMojo upToDateMojo = baseMojo(input, output);
        upToDateMojo.check = true;
        upToDateMojo.execute();
        assertEquals(written, Files.readString(output));

        Files.writeString(output, "foo: other\n");
        MergeYamlMojo outdatedMojo = baseMojo(input, output);
        outdatedMojo.check = true;
        MojoFailureException outdated = assertThrows(MojoFailureException.class, outdatedMojo::execute);
        assertEquals("Check failed: " + output + " is out of date", outdated.getMessage());
        assertEquals("foo: other\n", Files.readString(output));
    }

    @Test
    void ignoresMissingFilesAndEmptyGlobsWithWarnings() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "present: true\n");
        Path emptyDir = tempDir.resolve("empty");
        Files.createDirectories(emptyDir);
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(input, output);
        mojo.baseDir = tempDir.toFile();
        mojo.ignoreMissingFiles = true;
        mojo.files = List.of("missing.yaml", "*.missing", "missing/*.yaml", "empty", "input.yaml");

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals(true, parsed.get("present"));
    }

    @Test
    void failsWhenIgnoreMissingFilesLeavesNoFiles() {
        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.baseDir = tempDir.toFile();
        mojo.finalYaml = tempDir.resolve("out.yaml").toString();
        mojo.files = List.of("missing.yaml");
        mojo.ignoreMissingFiles = true;
        mojo.varSubstitution = "NONE";

        MojoFailureException error = assertThrows(MojoFailureException.class, mojo::execute);

        assertEquals("No YAML files to merge", error.getMessage());
        assertFalse(Files.exists(tempDir.resolve("out.yaml")));
    }

    @Test
    void rejectsUnsupportedListMergeStrategyAndNullHandling() throws Exception {
        Path input = tempDir.resolve("input.yaml");
        Files.writeString(input, "foo: bar\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo strategyMojo = baseMojo(input, output);
        strategyMojo.listMergeStrategy = "BOGUS";
        MojoFailureException strategyError = assertThrows(MojoFailureException.class, strategyMojo::execute);
        assertTrue(strategyError.getMessage().contains("Unsupported listMergeStrategy: BOGUS"));

        MergeYamlMojo nullMojo = baseMojo(input, output);
        nullMojo.nullHandling = "BOGUS";
        MojoFailureException nullError = assertThrows(MojoFailureException.class, nullMojo::execute);
        assertTrue(nullError.getMessage().contains("Unsupported nullHandling: BOGUS"));
    }

    @Test
    void preservesCommentsWhenEnabledAndDropsByDefault() throws Exception {
        Path first = tempDir.resolve("first.yaml");
        Files.writeString(first, "# Header\nservice:\n  # Name docs\n  name: demo # inline name\n");

        Path outputComments = tempDir.resolve("with-comments.yaml");
        MergeYamlMojo withComments = baseMojo(first, outputComments);
        withComments.preserveComments = true;
        withComments.execute();
        String preserved = Files.readString(outputComments);
        assertTrue(preserved.contains("# Header"));
        assertTrue(preserved.contains("# Name docs"));
        assertTrue(preserved.contains("name: demo # inline name"));

        Path outputDefault = tempDir.resolve("without-comments.yaml");
        MergeYamlMojo withoutComments = baseMojo(first, outputDefault);
        withoutComments.execute();
        String defaultOutput = Files.readString(outputDefault);
        assertFalse(defaultOutput.contains("# Header"));
        assertFalse(defaultOutput.contains("# Name docs"));
    }

    @Test
    void appliesMergeBehaviorOptions() throws Exception {
        Path first = tempDir.resolve("first.yaml");
        Files.writeString(first, "items:\n  - a\nhelper: null\n_helper: drop\n");
        Path second = tempDir.resolve("second.yaml");
        Files.writeString(second, "items:\n  - b\n");
        Path output = tempDir.resolve("out.yaml");

        MergeYamlMojo mojo = baseMojo(first, output);
        mojo.files = List.of(first.toString(), second.toString());
        mojo.listMergeStrategy = "REPLACE";
        mojo.nullHandling = "SKIP";
        mojo.keyIgnorePrefix = "_";

        mojo.execute();

        Map<String, Object> parsed = new Yaml().load(Files.readString(output));
        assertEquals(List.of("b"), parsed.get("items"));
        assertFalse(parsed.containsKey("helper"));
        assertFalse(parsed.containsKey("_helper"));
    }

    private MergeYamlMojo baseMojo(Path input, Path output) {
        MergeYamlMojo mojo = new MergeYamlMojo();
        mojo.finalYaml = output.toString();
        mojo.files = List.of(input.toString());
        mojo.flowStyle = DumperOptions.FlowStyle.BLOCK;
        mojo.varSubstitution = "NONE";
        return mojo;
    }

    private MavenProject project() {
        MavenProject project = new MavenProject();
        project.setGroupId("test.group");
        project.setArtifactId("test-artifact");
        project.setVersion("2.3.4");
        project.setName("Test Project");
        project.setFile(tempDir.resolve("pom.xml").toFile());
        project.getBuild().setDirectory(tempDir.resolve("target").toString());
        return project;
    }

}
