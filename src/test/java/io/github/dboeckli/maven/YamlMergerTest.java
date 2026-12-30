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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlMergerTest {

    @TempDir
    Path tempDir;

    private File yaml(String name, String content) throws Exception {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toFile();
    }

    private Map<String, Object> merge(String varSubstitution, File... files) throws Exception {
        return YamlMerger.merge(List.of(files), new HashMap<>(), varSubstitution, DumperOptions.FlowStyle.AUTO, true);
    }

    @Test
    void mergesMapsRecursivelyAndOverridesScalars() throws Exception {
        File first = yaml("first.yaml", """
                foo:
                  bar: true
                  nested:
                    keep: 1
                    override: old
                baz: first
                """);
        File second = yaml("second.yaml", """
                foo:
                  nested:
                    override: new
                baz: second
                qux: added
                """);

        Map<String, Object> result = merge("NONE", first, second);

        @SuppressWarnings("unchecked")
        Map<String, Object> foo = (Map<String, Object>) result.get("foo");
        @SuppressWarnings("unchecked")
        Map<String, Object> nested = (Map<String, Object>) foo.get("nested");
        assertEquals(true, foo.get("bar"));
        assertEquals(1, nested.get("keep"));
        assertEquals("new", nested.get("override"));
        assertEquals("second", result.get("baz"));
        assertEquals("added", result.get("qux"));
    }

    @Test
    void appendsLists() throws Exception {
        File first = yaml("first.yaml", """
                items:
                  - one
                  - two
                """);
        File second = yaml("second.yaml", """
                items:
                  - three
                """);

        Map<String, Object> result = merge("NONE", first, second);

        assertEquals(List.of("one", "two", "three"), result.get("items"));
    }

    @Test
    void substitutesEnvironmentScopeWithMustache() throws Exception {
        File file = yaml("template.yaml", """
                value: "{{MY_VAR}}"
                """);
        Map<String, Object> scope = new HashMap<>();
        scope.put("MY_VAR", "from-env");

        Map<String, Object> result = YamlMerger.merge(List.of(file), scope, "MUSTACHE", DumperOptions.FlowStyle.AUTO,
                true);

        assertEquals("from-env", result.get("value"));
    }

    @Test
    void escapesHtmlAndReplacesMissingVariablesWithMustache() throws Exception {
        File file = yaml("template.yaml", """
                special: "{{SPECIAL}}"
                missing: "{{MISSING}}"
                """);
        Map<String, Object> scope = new HashMap<>();
        scope.put("SPECIAL", "a&b<c>");

        Map<String, Object> result = YamlMerger.merge(List.of(file), scope, "MUSTACHE", DumperOptions.FlowStyle.AUTO,
                true);

        assertEquals("a&amp;b&lt;c&gt;", result.get("special"));
        assertEquals("", result.get("missing"));
    }

    @Test
    void doesNotEscapeHtmlWhenDisabled() throws Exception {
        File file = yaml("template.yaml", """
                special: "{{SPECIAL}}"
                missing: "{{MISSING}}"
                """);
        Map<String, Object> scope = new HashMap<>();
        scope.put("SPECIAL", "a&b<c>");

        Map<String, Object> result = YamlMerger.merge(List.of(file), scope, "MUSTACHE", DumperOptions.FlowStyle.AUTO,
                false);

        assertEquals("a&b<c>", result.get("special"));
        assertEquals("", result.get("missing"));
    }

    @Test
    void keepsMustachePlaceholdersWhenDisabled() throws Exception {
        File file = yaml("template.yaml", """
                value: "{{MY_VAR}}"
                """);
        Map<String, Object> scope = new HashMap<>();
        scope.put("MY_VAR", "from-env");

        Map<String, Object> result = YamlMerger.merge(List.of(file), scope, "NONE", DumperOptions.FlowStyle.AUTO, true);

        assertEquals("{{MY_VAR}}", result.get("value"));
    }

    @Test
    void resolvesAnchorsAndAliasesWithinDefaultLimits() throws Exception {
        File file = yaml("anchors.yaml", """
                base: &base
                  value: shared
                copy: *base
                """);

        Map<String, Object> result = merge("NONE", file);

        @SuppressWarnings("unchecked")
        Map<String, Object> base = (Map<String, Object>) result.get("base");
        @SuppressWarnings("unchecked")
        Map<String, Object> copy = (Map<String, Object>) result.get("copy");
        assertEquals("shared", base.get("value"));
        assertEquals("shared", copy.get("value"));
    }

    @Test
    void rejectsUnsafeGlobalTags() throws Exception {
        File file = yaml("unsafe.yaml", "value: !!java.net.URL [\"https://example.com\"]\n");

        YAMLException error = assertThrows(YAMLException.class, () -> merge("NONE", file));

        assertTrue(error.getMessage().contains("java.net.URL"));
    }

    @Test
    void failsWhenMergingListWithNonList() throws Exception {
        File first = yaml("first.yaml", "items: scalar\n");
        File second = yaml("second.yaml", "items:\n  - one\n");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> merge("NONE", first, second));
        assertTrue(error.getMessage().contains("Cannot merge a list with a non-list: items"));
    }

    @Test
    void failsWhenMergingMapIntoSimpleElement() throws Exception {
        File first = yaml("first.yaml", "foo: scalar\n");
        File second = yaml("second.yaml", "foo:\n  bar: true\n");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> merge("NONE", first, second));
        assertTrue(error.getMessage().contains("Cannot merge complex element into a simple element: foo"));
    }

    @Test
    void ignoresEmptyYamlFile() throws Exception {
        File first = yaml("first.yaml", "foo: bar\n");
        File empty = yaml("empty.yaml", "");

        Map<String, Object> result = merge("NONE", first, empty);

        assertEquals("bar", result.get("foo"));
    }

    @Test
    void keepsNullValues() throws Exception {
        File file = yaml("null.yaml", "foo: null\n");

        Map<String, Object> result = merge("NONE", file);

        assertTrue(result.containsKey("foo"));
        assertNull(result.get("foo"));
    }

    @Test
    void overridesScalarWithDouble() throws Exception {
        File first = yaml("first.yaml", "value: 1.5\n");
        File second = yaml("second.yaml", "value: 2.5\n");

        Map<String, Object> result = merge("NONE", first, second);

        assertEquals(2.5d, result.get("value"));
    }

    @Test
    void supportsBooleanAndIntegerScalars() throws Exception {
        File file = yaml("scalars.yaml", "flag: true\ncount: 1\n");

        Map<String, Object> result = merge("NONE", file);

        assertEquals(true, result.get("flag"));
        assertEquals(1, result.get("count"));
    }

    @Test
    void failsWhenMergingMapIntoNonSimpleElement() throws Exception {
        File first = yaml("first.yaml", "foo:\n  - one\n");
        File second = yaml("second.yaml", "foo:\n  bar: true\n");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> merge("NONE", first, second));
        assertTrue(error.getMessage().startsWith("Cannot merge element of unknown type: foo: "));
    }

    @Test
    void failsWhenMergingUnknownValueTypeOverScalar() throws Exception {
        File first = yaml("first.yaml", "foo: scalar\n");
        File second = yaml("second.yaml", "foo: 2024-01-01\n");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> merge("NONE", first, second));
        assertTrue(error.getMessage().startsWith("Cannot merge element of unknown type: foo: "));
    }

    @Test
    void failsWhenMergingUnknownValueType() throws Exception {
        File file = yaml("unknown.yaml", "foo: 2024-01-01\n");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> merge("NONE", file));
        assertTrue(error.getMessage().startsWith("Cannot merge element of unknown type: foo: "));
    }

}
