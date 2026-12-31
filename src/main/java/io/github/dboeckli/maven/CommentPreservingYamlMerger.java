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

import org.snakeyaml.engine.v2.api.Dump;
import org.snakeyaml.engine.v2.api.DumpSettings;
import org.snakeyaml.engine.v2.api.DumpSettingsBuilder;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.api.StreamDataWriter;
import org.snakeyaml.engine.v2.comments.CommentLine;
import org.snakeyaml.engine.v2.common.FlowStyle;
import org.snakeyaml.engine.v2.composer.Composer;
import org.snakeyaml.engine.v2.nodes.CollectionNode;
import org.snakeyaml.engine.v2.nodes.MappingNode;
import org.snakeyaml.engine.v2.nodes.Node;
import org.snakeyaml.engine.v2.nodes.NodeTuple;
import org.snakeyaml.engine.v2.nodes.ScalarNode;
import org.snakeyaml.engine.v2.nodes.SequenceNode;
import org.snakeyaml.engine.v2.nodes.Tag;
import org.snakeyaml.engine.v2.parser.ParserImpl;
import org.snakeyaml.engine.v2.scanner.StreamReader;
import org.snakeyaml.engine.v2.schema.CoreSchema;
import org.yaml.snakeyaml.DumperOptions;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CommentPreservingYamlMerger {

    private CommentPreservingYamlMerger() {
    }

    static String merge(List<File> files, MergeSettings settings, MergeOptions options) throws IOException {
        LoadSettings loadSettings = LoadSettings.builder()
            .setParseComments(true)
            .setAllowNonScalarKeys(true)
            .setSchema(new CoreSchema())
            .build();
        MappingNode merged = new MappingNode(Tag.MAP, new ArrayList<NodeTuple>(), FlowStyle.BLOCK);
        for (File file : files) {
            String content = YamlMerger.readAndSubstitute(file, settings.scope(), settings.varSubstitution(),
                    settings.escapeHtml());
            Node root = parse(content, loadSettings);
            if (root == null) {
                continue;
            }
            if (!(root instanceof MappingNode mapping)) {
                throw new IllegalArgumentException("Expected YAML mapping at document root in file: " + file);
            }
            validateNode(mapping);
            filterIgnoredKeys(mapping, options.keyIgnorePrefix());
            mergeMapping(merged, mapping, options);
        }
        applyFlowStyle(merged, settings.flowStyle());
        return dump(merged, settings.flowStyle(), settings.indentSize(), settings.lineLength());
    }

    private static Node parse(String content, LoadSettings loadSettings) {
        Composer composer = new Composer(loadSettings,
                new ParserImpl(loadSettings, new StreamReader(loadSettings, content)));
        return composer.getSingleNode().orElse(null);
    }

    private static void validateNode(Node node) {
        if (node instanceof MappingNode map) {
            ensureTag(node, Tag.MAP);
            for (NodeTuple tuple : map.getValue()) {
                validateNode(tuple.getKeyNode());
                validateNode(tuple.getValueNode());
            }
        }
        else if (node instanceof SequenceNode sequence) {
            ensureTag(node, Tag.SEQ);
            for (Node item : sequence.getValue()) {
                validateNode(item);
            }
        }
        else {
            ScalarNode scalar = (ScalarNode) node;
            Tag tag = scalar.getTag();
            if (!Tag.STR.equals(tag) && !Tag.INT.equals(tag) && !Tag.FLOAT.equals(tag) && !Tag.BOOL.equals(tag)
                    && !Tag.NULL.equals(tag)) {
                throw new IllegalArgumentException("Unsupported YAML tag: " + tag);
            }
        }
    }

    private static void ensureTag(Node node, Tag expected) {
        if (!expected.equals(node.getTag())) {
            throw new IllegalArgumentException("Unsupported YAML tag: " + node.getTag());
        }
    }

    private static void filterIgnoredKeys(Node node, String prefix) {
        if (prefix.isEmpty()) {
            return;
        }
        if (node instanceof MappingNode map) {
            List<NodeTuple> kept = new ArrayList<>();
            for (NodeTuple tuple : map.getValue()) {
                if (!keyName(tuple.getKeyNode()).startsWith(prefix)) {
                    filterIgnoredKeys(tuple.getValueNode(), prefix);
                    kept.add(new NodeTuple(tuple.getKeyNode(), tuple.getValueNode()));
                }
            }
            map.setValue(kept);
        }
        else if (node instanceof SequenceNode sequence) {
            for (Node item : sequence.getValue()) {
                filterIgnoredKeys(item, prefix);
            }
        }
    }

    private static void mergeMapping(MappingNode target, MappingNode source, MergeOptions options) {
        applyMergedComments(target, source, target);
        Map<String, NodeTuple> tuples = indexTuples(target);
        for (NodeTuple incomingTuple : source.getValue()) {
            mergeTuple(tuples, incomingTuple, options);
        }
        target.setValue(new ArrayList<>(tuples.values()));
    }

    private static Map<String, NodeTuple> indexTuples(MappingNode target) {
        Map<String, NodeTuple> tuples = new LinkedHashMap<>();
        for (NodeTuple tuple : target.getValue()) {
            tuples.put(keyId(tuple.getKeyNode()), tuple);
        }
        return tuples;
    }

    private static void mergeTuple(Map<String, NodeTuple> tuples, NodeTuple incomingTuple, MergeOptions options) {
        Node incomingKey = incomingTuple.getKeyNode();
        Node incomingValue = incomingTuple.getValueNode();
        String keyId = keyId(incomingKey);
        NodeTuple existing = tuples.get(keyId);
        if (existing == null) {
            mergeNewKey(tuples, keyId, incomingKey, incomingValue, options);
            return;
        }
        if (isNull(incomingValue)) {
            mergeNullValue(tuples, keyId, existing, incomingKey, incomingValue, options);
            return;
        }
        mergeExistingKey(tuples, keyId, existing, incomingKey, incomingValue, options);
    }

    private static void mergeNewKey(Map<String, NodeTuple> tuples, String keyId, Node incomingKey, Node incomingValue,
            MergeOptions options) {
        if (isNull(incomingValue) && (options.nullHandling() == MergeOptions.NullHandling.SKIP
                || options.nullHandling() == MergeOptions.NullHandling.REMOVE)) {
            return;
        }
        tuples.put(keyId, new NodeTuple(incomingKey, initialValue(incomingValue, options)));
    }

    private static void mergeNullValue(Map<String, NodeTuple> tuples, String keyId, NodeTuple existing,
            Node incomingKey, Node incomingValue, MergeOptions options) {
        if (options.nullHandling() == MergeOptions.NullHandling.KEEP) {
            applyMergedComments(existing.getKeyNode(), incomingKey, existing.getKeyNode());
            applyMergedComments(existing.getValueNode(), incomingValue, incomingValue);
            tuples.put(keyId, new NodeTuple(existing.getKeyNode(), incomingValue));
        }
        else if (options.nullHandling() == MergeOptions.NullHandling.REMOVE) {
            tuples.remove(keyId);
        }
    }

    private static void mergeExistingKey(Map<String, NodeTuple> tuples, String keyId, NodeTuple existing,
            Node incomingKey, Node incomingValue, MergeOptions options) {
        String keyName = keyName(incomingKey);
        Node existingValue = existing.getValueNode();
        applyMergedComments(existing.getKeyNode(), incomingKey, existing.getKeyNode());
        if (isNull(existingValue)) {
            Node initial = initialValue(incomingValue, options);
            applyMergedComments(existingValue, initial, initial);
            tuples.put(keyId, new NodeTuple(existing.getKeyNode(), initial));
            return;
        }
        if (incomingValue instanceof MappingNode incomingMap) {
            mergeExistingMap(tuples, keyId, existing, existingValue, incomingMap, keyName, options);
        }
        else if (incomingValue instanceof SequenceNode incomingSequence) {
            mergeExistingSequence(tuples, keyId, existing, existingValue, incomingSequence, keyName, options);
        }
        else {
            applyMergedComments(existingValue, incomingValue, incomingValue);
            tuples.put(keyId, new NodeTuple(existing.getKeyNode(), incomingValue));
        }
    }

    private static void mergeExistingMap(Map<String, NodeTuple> tuples, String keyId, NodeTuple existing,
            Node existingValue, MappingNode incomingMap, String keyName, MergeOptions options) {
        if (existingValue instanceof MappingNode existingMap) {
            mergeMapping(existingMap, incomingMap, options);
            tuples.put(keyId, new NodeTuple(existing.getKeyNode(), existingMap));
        }
        else if (isStringScalar(existingValue)) {
            throw new IllegalArgumentException("Cannot merge complex element into a simple element: " + keyName);
        }
        else {
            throw unknownValueType(keyName);
        }
    }

    private static void mergeExistingSequence(Map<String, NodeTuple> tuples, String keyId, NodeTuple existing,
            Node existingValue, SequenceNode incomingSequence, String keyName, MergeOptions options) {
        if (existingValue instanceof SequenceNode existingSequence) {
            SequenceNode mergedSequence = mergeSequence(existingSequence, incomingSequence, options);
            tuples.put(keyId, new NodeTuple(existing.getKeyNode(), mergedSequence));
        }
        else {
            throw new IllegalArgumentException("Cannot merge a list with a non-list: " + keyName);
        }
    }

    private static SequenceNode mergeSequence(SequenceNode existing, SequenceNode incoming, MergeOptions options) {
        List<Node> items = new ArrayList<>();
        MergeOptions.ListMergeStrategy strategy = options.listMergeStrategy();
        if (strategy == MergeOptions.ListMergeStrategy.APPEND) {
            items.addAll(existing.getValue());
            items.addAll(incoming.getValue());
        }
        else if (strategy == MergeOptions.ListMergeStrategy.PREPEND) {
            items.addAll(incoming.getValue());
            items.addAll(existing.getValue());
        }
        else if (strategy == MergeOptions.ListMergeStrategy.REPLACE) {
            items.addAll(incoming.getValue());
        }
        else {
            List<Object> values = new ArrayList<>();
            for (Node item : existing.getValue()) {
                items.add(item);
                values.add(toValue(item));
            }
            for (Node item : incoming.getValue()) {
                Object value = toValue(item);
                if (!values.contains(value)) {
                    values.add(value);
                    items.add(item);
                }
            }
        }
        SequenceNode result = new SequenceNode(existing.getTag(), items, existing.getFlowStyle());
        applyMergedComments(existing, incoming, result);
        return result;
    }

    private static Node initialValue(Node node, MergeOptions options) {
        if (options.listMergeStrategy() != MergeOptions.ListMergeStrategy.UNIQUE) {
            return node;
        }
        return uniqueNormalize(node);
    }

    private static Node uniqueNormalize(Node node) {
        if (node instanceof MappingNode map) {
            List<NodeTuple> tuples = new ArrayList<>();
            for (NodeTuple tuple : map.getValue()) {
                tuples.add(new NodeTuple(tuple.getKeyNode(), uniqueNormalize(tuple.getValueNode())));
            }
            MappingNode result = new MappingNode(map.getTag(), tuples, map.getFlowStyle());
            copyComments(map, result);
            return result;
        }
        if (node instanceof SequenceNode sequence) {
            List<Node> items = new ArrayList<>();
            List<Object> values = new ArrayList<>();
            for (Node item : sequence.getValue()) {
                Node normalized = uniqueNormalize(item);
                Object value = toValue(normalized);
                if (!values.contains(value)) {
                    values.add(value);
                    items.add(normalized);
                }
            }
            SequenceNode result = new SequenceNode(sequence.getTag(), items, sequence.getFlowStyle());
            copyComments(sequence, result);
            return result;
        }
        return node;
    }

    private static Object toValue(Node node) {
        if (node instanceof MappingNode map) {
            Map<Object, Object> result = new LinkedHashMap<>();
            for (NodeTuple tuple : map.getValue()) {
                result.put(toValue(tuple.getKeyNode()), toValue(tuple.getValueNode()));
            }
            return result;
        }
        if (node instanceof SequenceNode sequence) {
            List<Object> result = new ArrayList<>();
            for (Node item : sequence.getValue()) {
                result.add(toValue(item));
            }
            return result;
        }
        return scalarToValue((ScalarNode) node);
    }

    private static Object scalarToValue(ScalarNode scalar) {
        Tag tag = scalar.getTag();
        String value = scalar.getValue();
        if (Tag.NULL.equals(tag)) {
            return null;
        }
        if (Tag.BOOL.equals(tag)) {
            return Boolean.parseBoolean(value);
        }
        if (Tag.INT.equals(tag)) {
            return parseInteger(value);
        }
        if (Tag.FLOAT.equals(tag)) {
            return parseFloat(value);
        }
        return value;
    }

    private static Object parseInteger(String value) {
        try {
            return Integer.valueOf(value);
        }
        catch (NumberFormatException ex) {
            try {
                return Long.valueOf(value);
            }
            catch (NumberFormatException ignored) {
                return value;
            }
        }
    }

    private static Object parseFloat(String value) {
        try {
            return Double.valueOf(value);
        }
        catch (NumberFormatException ex) {
            return value;
        }
    }

    private static boolean isNull(Node node) {
        return node instanceof ScalarNode scalar && Tag.NULL.equals(scalar.getTag());
    }

    private static boolean isStringScalar(Node node) {
        return node instanceof ScalarNode scalar && Tag.STR.equals(scalar.getTag());
    }

    private static String keyName(Node keyNode) {
        if (keyNode instanceof ScalarNode scalar) {
            return scalar.getValue();
        }
        throw new IllegalArgumentException("Unsupported non-scalar map key");
    }

    private static String keyId(Node keyNode) {
        if (keyNode instanceof ScalarNode scalar) {
            return scalar.getTag().getValue() + "\u0000" + scalar.getValue();
        }
        throw new IllegalArgumentException("Unsupported non-scalar map key");
    }

    private static IllegalArgumentException unknownValueType(String key) {
        return new IllegalArgumentException(
                "Cannot merge element of unknown type: " + key + ": java.util.LinkedHashMap");
    }

    private static void applyMergedComments(Node earlier, Node later, Node result) {
        List<CommentLine> block = pick(earlier.getBlockComments(), later.getBlockComments());
        List<CommentLine> inLine = pick(earlier.getInLineComments(), later.getInLineComments());
        List<CommentLine> end = pick(earlier.getEndComments(), later.getEndComments());
        result.setBlockComments(block);
        result.setInLineComments(inLine);
        result.setEndComments(end);
    }

    private static void copyComments(Node source, Node target) {
        target.setBlockComments(source.getBlockComments());
        target.setInLineComments(source.getInLineComments());
        target.setEndComments(source.getEndComments());
    }

    private static List<CommentLine> pick(List<CommentLine> earlier, List<CommentLine> later) {
        return later != null && !later.isEmpty() ? later : earlier;
    }

    private static void applyFlowStyle(Node node, DumperOptions.FlowStyle flowStyle) {
        if (flowStyle != DumperOptions.FlowStyle.BLOCK && flowStyle != DumperOptions.FlowStyle.FLOW) {
            return;
        }
        FlowStyle target = FlowStyle.valueOf(flowStyle.name());
        if (node instanceof CollectionNode<?> collection) {
            collection.setFlowStyle(target);
        }
        if (node instanceof MappingNode map) {
            for (NodeTuple tuple : map.getValue()) {
                applyFlowStyle(tuple.getKeyNode(), flowStyle);
                applyFlowStyle(tuple.getValueNode(), flowStyle);
            }
        }
        else if (node instanceof SequenceNode sequence) {
            for (Node item : sequence.getValue()) {
                applyFlowStyle(item, flowStyle);
            }
        }
    }

    private static String dump(Node node, DumperOptions.FlowStyle flowStyle, int indentSize, int lineLength) {
        DumpSettingsBuilder builder = DumpSettings.builder()
            .setDumpComments(true)
            .setDefaultFlowStyle(toEngineFlowStyle(flowStyle));
        if (indentSize > 0) {
            builder.setIndent(indentSize);
        }
        if (lineLength > 0) {
            builder.setWidth(lineLength);
        }
        Dump dump = new Dump(builder.build());
        StringWriter writer = new StringWriter();
        dump.dumpNode(node, new StreamDataWriter() {

            @Override
            public void write(String str) {
                writer.write(str);
            }

            @Override
            public void write(String str, int start, int end) {
                writer.write(str, start, end - start);
            }

        });
        return writer.toString();
    }

    private static FlowStyle toEngineFlowStyle(DumperOptions.FlowStyle flowStyle) {
        if (flowStyle == null) {
            return FlowStyle.AUTO;
        }
        return FlowStyle.valueOf(flowStyle.name());
    }

    record MergeSettings(Map<String, Object> scope, String varSubstitution, DumperOptions.FlowStyle flowStyle,
            boolean escapeHtml, int indentSize, int lineLength) {
    }

}
