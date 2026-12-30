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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        mojo.files = List.of(first.toFile(), second.toFile());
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
        mojo.files = List.of(input.toFile());
        mojo.flowStyle = DumperOptions.FlowStyle.AUTO;
        mojo.varSubstitution = "NONE";

        MojoFailureException error = assertThrows(MojoFailureException.class, mojo::execute);

        assertEquals("Unable to merge yaml", error.getMessage());
        assertTrue(error.getCause() instanceof IOException);
    }

}
