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
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommentPreservingYamlMergerTest {

    @TempDir
    Path tempDir;

    private File yaml(String name, String content) throws Exception {
        Path file = tempDir.resolve(name);
        Files.writeString(file, content);
        return file.toFile();
    }

    private String merge(MergeOptions options, File... files) throws Exception {
        return merge(options, "NONE", new HashMap<>(), files);
    }

    private String merge(MergeOptions options, String varSubstitution, Map<String, Object> scope, File... files)
            throws Exception {
        CommentPreservingYamlMerger.MergeSettings settings = new CommentPreservingYamlMerger.MergeSettings(scope,
                varSubstitution, DumperOptions.FlowStyle.BLOCK, true, 0, 0);
        return CommentPreservingYamlMerger.merge(java.util.List.of(files), settings, options);
    }

    private String mergeWithFormatting(MergeOptions options, DumperOptions.FlowStyle flowStyle, int indentSize,
            int lineLength, File... files) throws Exception {
        CommentPreservingYamlMerger.MergeSettings settings = new CommentPreservingYamlMerger.MergeSettings(
                new HashMap<>(), "NONE", flowStyle, true, indentSize, lineLength);
        return CommentPreservingYamlMerger.merge(java.util.List.of(files), settings, options);
    }

    private MergeOptions options(MergeOptions.ListMergeStrategy strategy, MergeOptions.NullHandling nullHandling,
            String prefix) {
        return new MergeOptions(strategy, nullHandling, prefix, true);
    }

    private MergeOptions defaults() {
        return options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.KEEP, "");
    }

    @Test
    void preservesHeaderInlineNestedAndListComments() throws Exception {
        File file = yaml("one.yaml", """
                # Header
                service:
                  # Name docs
                  name: demo # inline name
                  replicas: 1
                items:
                  # first item
                  - one # inline one
                  - two
                # EOF
                """);

        String output = merge(defaults(), file);

        assertTrue(output.contains("# Header"), output);
        assertTrue(output.contains("# Name docs"), output);
        assertTrue(output.contains("name: demo # inline name"), output);
        assertTrue(output.contains("# first item"), output);
        assertTrue(output.contains("one # inline one"), output);
        assertTrue(output.contains("# EOF"), output);
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = (Map<String, Object>) new Yaml().load(output);
        @SuppressWarnings("unchecked")
        Map<String, Object> service = (Map<String, Object>) parsed.get("service");
        assertEquals("demo", service.get("name"));
        assertEquals(1, service.get("replicas"));
        assertEquals(java.util.List.of("one", "two"), parsed.get("items"));
    }

    @Test
    void keepsEarlierCommentsWhenLaterFileHasNoneAndOverridesWhenPresent() throws Exception {
        File first = yaml("first.yaml", """
                # Header
                service:
                  # Name docs
                  name: demo # inline name
                  replicaCount: 1
                """);
        File second = yaml("second.yaml", """
                service:
                  # Override docs
                  name: prod
                  extra: true # inline extra
                """);

        String output = merge(defaults(), first, second);

        assertTrue(output.contains("# Header"), output);
        assertTrue(output.contains("# Override docs"), output);
        assertFalse(output.contains("# Name docs"), output);
        assertTrue(output.contains("name: prod # inline name"), output);
        assertTrue(output.contains("extra: true # inline extra"), output);
    }

    @Test
    void keepsListElementCommentsWithAppendAndUniqueStrategies() throws Exception {
        File first = yaml("first.yaml", """
                items:
                  # keep first
                  - a # first inline
                  - b
                """);
        File second = yaml("second.yaml", """
                items:
                  # duplicate comment
                  - b
                  # new comment
                  - c # c inline
                """);

        String appended = merge(defaults(), first, second);
        assertTrue(appended.contains("# keep first"), appended);
        assertTrue(appended.contains("# duplicate comment"), appended);
        assertTrue(appended.contains("# new comment"), appended);

        String unique = merge(options(MergeOptions.ListMergeStrategy.UNIQUE, MergeOptions.NullHandling.KEEP, ""), first,
                second);
        assertTrue(unique.contains("# keep first"), unique);
        assertFalse(unique.contains("# duplicate comment"), unique);
        assertTrue(unique.contains("# new comment"), unique);
        assertTrue(unique.contains("c # c inline"), unique);
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = (Map<String, Object>) new Yaml().load(unique);
        assertEquals(java.util.List.of("a", "b", "c"), parsed.get("items"));
    }

    @Test
    void keepsListCommentsForReplaceAndPrependStrategies() throws Exception {
        File first = yaml("first.yaml", """
                items:
                  # first a
                  - a
                  - b
                """);
        File second = yaml("second.yaml", """
                items:
                  # second c
                  - c
                """);

        String replaced = merge(options(MergeOptions.ListMergeStrategy.REPLACE, MergeOptions.NullHandling.KEEP, ""),
                first, second);
        assertTrue(replaced.contains("# second c"), replaced);
        assertFalse(replaced.contains("# first a"), replaced);

        String prepended = merge(options(MergeOptions.ListMergeStrategy.PREPEND, MergeOptions.NullHandling.KEEP, ""),
                first, second);
        int secondIndex = prepended.indexOf("# second c");
        int firstIndex = prepended.indexOf("# first a");
        assertTrue(secondIndex >= 0 && firstIndex > secondIndex, prepended);
    }

    @Test
    void appliesNullHandlingAndDropsOrIgnoresComments() throws Exception {
        File first = yaml("first.yaml", """
                keep: present
                remove: present
                # removed key docs
                gone:
                  # nested docs
                  value: 1
                """);
        File second = yaml("second.yaml", """
                keep: null # keep inline
                remove: null # remove inline
                gone: null # gone inline
                added: null # added inline
                """);

        String kept = merge(options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.KEEP, ""), first,
                second);
        assertTrue(kept.contains("keep: null # keep inline"), kept);
        assertTrue(kept.contains("added: null # added inline"), kept);

        String skipped = merge(options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.SKIP, ""),
                first, second);
        assertTrue(skipped.contains("keep: present"), skipped);
        assertTrue(skipped.contains("remove: present"), skipped);
        assertFalse(skipped.contains("keep inline"), skipped);
        assertFalse(skipped.contains("added"), skipped);
        assertTrue(skipped.contains("# removed key docs"), skipped);

        String removed = merge(options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.REMOVE, ""),
                first, second);
        assertFalse(removed.contains("keep:"), removed);
        assertFalse(removed.contains("remove:"), removed);
        assertFalse(removed.contains("# removed key docs"), removed);
        assertFalse(removed.contains("added"), removed);
    }

    @Test
    void ignoresPrefixedKeysWithTheirCommentsBeforeMerging() throws Exception {
        File first = yaml("first.yaml", """
                # Keep docs
                keep: one
                # Drop docs
                _helper:
                  nested: 1
                nested:
                  # inner drop
                  _secret: x
                  value: old
                items:
                  - _secret: drop
                    name: first
                """);
        File second = yaml("second.yaml", """
                keep: two
                _helper:
                  - conflicting-type
                """);

        String output = merge(options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.KEEP, "_"),
                first, second);

        assertTrue(output.contains("# Keep docs"), output);
        assertTrue(output.contains("keep: two"), output);
        assertFalse(output.contains("# Drop docs"), output);
        assertFalse(output.contains("_helper"), output);
        assertFalse(output.contains("_secret"), output);
        assertTrue(output.contains("name: first"), output);
    }

    @Test
    void substitutesVariablesBeforeParsingWhileKeepingComments() throws Exception {
        File file = yaml("var.yaml", """
                # Variable docs
                name: "{{value}}"
                """);
        Map<String, Object> scope = new HashMap<>();
        scope.put("value", "demo");

        String output = merge(defaults(), "MUSTACHE", scope, file);

        assertTrue(output.contains("# Variable docs"), output);
        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = (Map<String, Object>) new Yaml().load(output);
        assertEquals("demo", parsed.get("name"));
    }

    @Test
    void rejectsUnsupportedTags() throws Exception {
        File file = yaml("tag.yaml", "foo: !!java.net.URL \"http://example.com\"\n");
        MergeOptions options = defaults();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> merge(options, file));
        assertTrue(error.getMessage().startsWith("Unsupported YAML tag: "), error.getMessage());
    }

    @Test
    void handlesEmptyDocumentsNonMappingRootsAndCollectionTags() throws Exception {
        File empty = yaml("empty.yaml", "");
        MergeOptions options = defaults();
        String output = merge(options, empty);
        assertFalse(output.isEmpty());

        File listRoot = yaml("list-root.yaml", "- one\n");
        IllegalArgumentException rootError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, listRoot));
        assertTrue(rootError.getMessage().startsWith("Expected YAML mapping at document root in file: "),
                rootError.getMessage());

        File taggedMap = yaml("tagged-map.yaml", "!custom {foo: bar}\n");
        IllegalArgumentException mapTagError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, taggedMap));
        assertTrue(mapTagError.getMessage().startsWith("Unsupported YAML tag: !custom"), mapTagError.getMessage());

        File taggedSequence = yaml("tagged-sequence.yaml", "foo: !custom [a]\n");
        IllegalArgumentException sequenceTagError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, taggedSequence));
        assertTrue(sequenceTagError.getMessage().startsWith("Unsupported YAML tag: !custom"),
                sequenceTagError.getMessage());
    }

    @Test
    void replacesExistingNullValueWithKeepStrategy() throws Exception {
        File first = yaml("null.yaml", "foo: null # null docs\n");
        File second = yaml("value.yaml", "foo: bar\n");

        String output = merge(options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.KEEP, ""), first,
                second);

        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = (Map<String, Object>) new Yaml().load(output);
        assertEquals("bar", parsed.get("foo"));
        assertTrue(output.contains("# null docs"), output);
    }

    @Test
    void uniqueStrategyHandlesComplexValuesAndScalarTypes() throws Exception {
        String content = """
                items:
                  - a
                  - a
                  - key: one
                    nested:
                      - 1
                  - [1, 2]
                  - null
                  - true
                  - 1
                  - 3000000000
                  - 999999999999999999999999
                  - 1.5
                  - .inf
                  - text
                """;
        File first = yaml("first.yaml", content);
        File second = yaml("second.yaml", content + "  - new\n");

        String output = merge(options(MergeOptions.ListMergeStrategy.UNIQUE, MergeOptions.NullHandling.KEEP, ""), first,
                second);

        @SuppressWarnings("unchecked")
        Map<String, Object> parsed = (Map<String, Object>) new Yaml().load(output);
        @SuppressWarnings("unchecked")
        java.util.List<Object> items = (java.util.List<Object>) parsed.get("items");
        assertEquals(12, items.size());
        assertEquals("new", items.get(11));
    }

    @Test
    void supportsFlowStylesFormattingOptionsAndNullFlowStyle() throws Exception {
        File file = yaml("format.yaml", """
                service:
                  name: demo
                items:
                  - one
                  - two
                """);

        String flow = mergeWithFormatting(defaults(), DumperOptions.FlowStyle.FLOW, 4, 20, file);
        assertTrue(flow.contains("{"), flow);
        String auto = mergeWithFormatting(defaults(), DumperOptions.FlowStyle.AUTO, 0, 0, file);
        assertTrue(auto.contains("service:"), auto);
        String nullStyle = mergeWithFormatting(defaults(), null, 0, 0, file);
        assertFalse(nullStyle.isEmpty());
    }

    @Test
    void rejectsNonScalarMapKeys() throws Exception {
        File file = yaml("complex-key.yaml", "? [a, b]\n: value\n");
        MergeOptions defaultOptions = defaults();
        MergeOptions prefixOptions = options(MergeOptions.ListMergeStrategy.APPEND, MergeOptions.NullHandling.KEEP,
                "_");

        IllegalArgumentException keyIdError = assertThrows(IllegalArgumentException.class,
                () -> merge(defaultOptions, file));
        assertEquals("Unsupported non-scalar map key", keyIdError.getMessage());

        IllegalArgumentException keyNameError = assertThrows(IllegalArgumentException.class,
                () -> merge(prefixOptions, file));
        assertEquals("Unsupported non-scalar map key", keyNameError.getMessage());
    }

    @Test
    void keepsConflictErrorMessages() throws Exception {
        File scalar = yaml("scalar.yaml", "items: scalar\n");
        File list = yaml("list.yaml", "items:\n  - a\n");
        MergeOptions options = defaults();
        IllegalArgumentException listError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, scalar, list));
        assertEquals("Cannot merge a list with a non-list: items", listError.getMessage());

        File stringValue = yaml("string.yaml", "foo: scalar\n");
        File mapValue = yaml("map.yaml", "foo:\n  bar: true\n");
        IllegalArgumentException mapError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, stringValue, mapValue));
        assertEquals("Cannot merge complex element into a simple element: foo", mapError.getMessage());

        File intValue = yaml("int.yaml", "foo: 1\n");
        IllegalArgumentException unknownError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, intValue, mapValue));
        assertTrue(unknownError.getMessage().startsWith("Cannot merge element of unknown type: foo: "),
                unknownError.getMessage());

        File listValue = yaml("list-conflict.yaml", "foo:\n  - a\n");
        IllegalArgumentException listMapError = assertThrows(IllegalArgumentException.class,
                () -> merge(options, listValue, mapValue));
        assertTrue(listMapError.getMessage().startsWith("Cannot merge element of unknown type: foo: "),
                listMapError.getMessage());
    }

}
