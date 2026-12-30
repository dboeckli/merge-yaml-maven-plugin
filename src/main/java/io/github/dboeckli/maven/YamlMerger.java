/*
 * Copyright 2026 dboeckli
 * Copyright Connect / Richard Vowles (merge-yaml-plugin)
 * Copyright 2013-2015 Jonathan Cobb (merge-yml)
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
 *
 * Modified by dboeckli. Based on merge-yaml-plugin by Richard Vowles (Connect,
 * Apache-2.0, https://github.com/featurehub-io/java-cloud-utils) and merge-yml
 * by Jonathan Cobb (Apache-2.0, https://github.com/cobbzilla/merge-yml).
 */
package io.github.dboeckli.maven;

import com.samskivert.mustache.Mustache;
import org.apache.commons.io.IOUtils;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.representer.Representer;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class YamlMerger {

    private static final Mustache.Compiler MUSTACHE_COMPILER = Mustache.compiler().escapeHTML(true).defaultValue("");

    @SuppressWarnings("java:S5247")
    private static final Mustache.Compiler MUSTACHE_COMPILER_UNESCAPED = Mustache.compiler()
        .escapeHTML(false)
        .defaultValue("");

    enum VarSubstitution {

        NONE, MUSTACHE

    }

    private YamlMerger() {
    }

    static Map<String, Object> merge(List<File> files, Map<String, Object> scope, String varSubstitution,
            DumperOptions.FlowStyle flowStyle, boolean escapeHtml) throws IOException {
        return merge(files, scope, varSubstitution, flowStyle, escapeHtml, MergeOptions.DEFAULTS);
    }

    static Map<String, Object> merge(List<File> files, Map<String, Object> scope, String varSubstitution,
            DumperOptions.FlowStyle flowStyle, boolean escapeHtml, MergeOptions options) throws IOException {
        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(flowStyle);
        LoaderOptions loaderOptions = new LoaderOptions();
        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions), new Representer(opts), opts, loaderOptions);

        Map<String, Object> mergedResult = new LinkedHashMap<String, Object>();
        for (File file : files) {
            String substitutedFile = readAndSubstitute(file, scope, varSubstitution, escapeHtml);

            @SuppressWarnings("unchecked")
            final Map<String, Object> yamlContents = (Map<String, Object>) yaml.load(substitutedFile);

            mergeInternal(mergedResult, filterIgnoredKeys(yamlContents, options.keyIgnorePrefix()), options);
        }

        return mergedResult;
    }

    static String readAndSubstitute(File file, Map<String, Object> scope, String varSubstitution, boolean escapeHtml)
            throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            final String entireFile = IOUtils.toString(in, StandardCharsets.UTF_8);
            if (VarSubstitution.valueOf(varSubstitution) == VarSubstitution.MUSTACHE) {
                Mustache.Compiler compiler = escapeHtml ? MUSTACHE_COMPILER : MUSTACHE_COMPILER_UNESCAPED;
                return compiler.compile(entireFile).execute(scope);
            }
            return entireFile;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> filterIgnoredKeys(Map<String, Object> yamlContents, String prefix) {
        if (yamlContents == null || prefix.isEmpty()) {
            return yamlContents;
        }
        Map<String, Object> filtered = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> entry : yamlContents.entrySet()) {
            if (!entry.getKey().startsWith(prefix)) {
                filtered.put(entry.getKey(), filterIgnoredValue(entry.getValue(), prefix));
            }
        }
        return filtered;
    }

    @SuppressWarnings("unchecked")
    private static Object filterIgnoredValue(Object value, String prefix) {
        if (value instanceof Map) {
            return filterIgnoredKeys((Map<String, Object>) value, prefix);
        }
        if (value instanceof List) {
            List<Object> filtered = new ArrayList<Object>();
            for (Object element : (List<Object>) value) {
                filtered.add(filterIgnoredValue(element, prefix));
            }
            return filtered;
        }
        return value;
    }

    private static void mergeInternal(Map<String, Object> mergedResult, Map<String, Object> yamlContents,
            MergeOptions options) {
        if (yamlContents == null) {
            return;
        }

        for (Map.Entry<String, Object> entry : yamlContents.entrySet()) {
            mergeEntry(mergedResult, entry.getKey(), entry.getValue(), options);
        }
    }

    private static void mergeEntry(Map<String, Object> mergedResult, String key, Object yamlValue,
            MergeOptions options) {
        if (yamlValue == null) {
            if (options.nullHandling() == MergeOptions.NullHandling.KEEP) {
                mergedResult.put(key, null);
            }
            else if (options.nullHandling() == MergeOptions.NullHandling.REMOVE) {
                mergedResult.remove(key);
            }
            return;
        }

        Object existingValue = mergedResult.get(key);
        if (existingValue == null) {
            if (isMergeable(yamlValue)) {
                mergedResult.put(key, initialValue(yamlValue, options));
            }
            else {
                throw unknownValueType(key, yamlValue);
            }
            return;
        }

        if (yamlValue instanceof Map) {
            mergeMapValue(key, existingValue, yamlValue, options);
        }
        else if (yamlValue instanceof List) {
            mergeLists(mergedResult, key, (List<?>) yamlValue, options);
        }
        else if (isScalar(yamlValue)) {
            mergedResult.put(key, yamlValue);
        }
        else {
            throw unknownValueType(key, yamlValue);
        }
    }

    @SuppressWarnings("unchecked")
    private static Object initialValue(Object yamlValue, MergeOptions options) {
        if (options.listMergeStrategy() != MergeOptions.ListMergeStrategy.UNIQUE) {
            return yamlValue;
        }
        if (yamlValue instanceof List) {
            List<Object> unique = new ArrayList<Object>();
            for (Object element : (List<Object>) yamlValue) {
                Object normalized = initialValue(element, options);
                if (!unique.contains(normalized)) {
                    unique.add(normalized);
                }
            }
            return unique;
        }
        if (yamlValue instanceof Map) {
            Map<String, Object> copy = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) yamlValue).entrySet()) {
                copy.put(entry.getKey(), initialValue(entry.getValue(), options));
            }
            return copy;
        }
        return yamlValue;
    }

    @SuppressWarnings("unchecked")
    private static void mergeMapValue(String key, Object existingValue, Object yamlValue, MergeOptions options) {
        if (existingValue instanceof Map) {
            mergeInternal((Map<String, Object>) existingValue, (Map<String, Object>) yamlValue, options);
        }
        else if (existingValue instanceof String) {
            throw new IllegalArgumentException("Cannot merge complex element into a simple element: " + key);
        }
        else {
            throw unknownValueType(key, yamlValue);
        }
    }

    private static boolean isMergeable(Object yamlValue) {
        return yamlValue instanceof Map || yamlValue instanceof List || isScalar(yamlValue);
    }

    private static boolean isScalar(Object value) {
        return value instanceof String || value instanceof Boolean || value instanceof Double
                || value instanceof Integer;
    }

    private static IllegalArgumentException unknownValueType(String key, Object yamlValue) {
        return new IllegalArgumentException(
                "Cannot merge element of unknown type: " + key + ": " + yamlValue.getClass().getName());
    }

    @SuppressWarnings("unchecked")
    private static void mergeLists(Map<String, Object> mergedResult, String key, List<?> yamlValue,
            MergeOptions options) {
        if (!(mergedResult.get(key) instanceof List)) {
            throw new IllegalArgumentException("Cannot merge a list with a non-list: " + key);
        }

        List<Object> originalList = (List<Object>) mergedResult.get(key);
        MergeOptions.ListMergeStrategy strategy = options.listMergeStrategy();
        if (strategy == MergeOptions.ListMergeStrategy.APPEND) {
            originalList.addAll(yamlValue);
        }
        else if (strategy == MergeOptions.ListMergeStrategy.PREPEND) {
            originalList.addAll(0, yamlValue);
        }
        else if (strategy == MergeOptions.ListMergeStrategy.REPLACE) {
            List<Object> replacement = new ArrayList<Object>();
            replacement.addAll(yamlValue);
            mergedResult.put(key, replacement);
        }
        else {
            uniqueList(originalList, yamlValue);
        }
    }

    private static List<Object> uniqueList(List<Object> target, List<?> source) {
        for (Object element : source) {
            if (!target.contains(element)) {
                target.add(element);
            }
        }
        return target;
    }

}
