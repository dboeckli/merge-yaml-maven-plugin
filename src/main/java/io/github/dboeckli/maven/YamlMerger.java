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
 *
 * Based on merge-yaml-plugin by Richard Vowles (Connect, Apache-2.0,
 * https://github.com/featurehub-io/java-cloud-utils) and merge-yml by
 * Jonathan Cobb (Apache-2.0, https://github.com/cobbzilla/merge-yml).
 */
package io.github.dboeckli.maven;

import com.github.mustachejava.DefaultMustacheFactory;
import org.apache.commons.io.IOUtils;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class YamlMerger {

    private static final DefaultMustacheFactory DEFAULT_MUSTACHE_FACTORY = new DefaultMustacheFactory();

    enum VarSubstitution {

        NONE, MUSTACHE

    }

    private YamlMerger() {
    }

    static Map<String, Object> merge(List<File> files, Map<String, Object> scope, String varSubstitution,
            DumperOptions.FlowStyle flowStyle) throws IOException {
        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(flowStyle);
        Yaml yaml = new Yaml(opts);

        Map<String, Object> mergedResult = new LinkedHashMap<String, Object>();
        for (File file : files) {
            try (InputStream in = new FileInputStream(file)) {
                final String entireFile = IOUtils.toString(in, StandardCharsets.UTF_8);

                String substitutedFile = entireFile;
                if (VarSubstitution.valueOf(varSubstitution) == VarSubstitution.MUSTACHE) {
                    final StringWriter writer = new StringWriter(entireFile.length() + 10);
                    DEFAULT_MUSTACHE_FACTORY
                        .compile(new StringReader(entireFile), "mergeyml_" + System.currentTimeMillis())
                        .execute(writer, scope);
                    substitutedFile = writer.toString();
                }

                @SuppressWarnings("unchecked")
                final Map<String, Object> yamlContents = (Map<String, Object>) yaml.load(substitutedFile);

                mergeInternal(mergedResult, yamlContents);
            }
        }

        return mergedResult;
    }

    private static void mergeInternal(Map<String, Object> mergedResult, Map<String, Object> yamlContents) {
        if (yamlContents == null) {
            return;
        }

        for (Map.Entry<String, Object> entry : yamlContents.entrySet()) {
            mergeEntry(mergedResult, entry.getKey(), entry.getValue());
        }
    }

    private static void mergeEntry(Map<String, Object> mergedResult, String key, Object yamlValue) {
        if (yamlValue == null) {
            mergedResult.put(key, null);
            return;
        }

        Object existingValue = mergedResult.get(key);
        if (existingValue == null) {
            if (isMergeable(yamlValue)) {
                mergedResult.put(key, yamlValue);
            }
            else {
                throw unknownValueType(key, yamlValue);
            }
            return;
        }

        if (yamlValue instanceof Map) {
            mergeMapValue(key, existingValue, yamlValue);
        }
        else if (yamlValue instanceof List) {
            mergeLists(mergedResult, key, yamlValue);
        }
        else if (isScalar(yamlValue)) {
            mergedResult.put(key, yamlValue);
        }
        else {
            throw unknownValueType(key, yamlValue);
        }
    }

    @SuppressWarnings("unchecked")
    private static void mergeMapValue(String key, Object existingValue, Object yamlValue) {
        if (existingValue instanceof Map) {
            mergeInternal((Map<String, Object>) existingValue, (Map<String, Object>) yamlValue);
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
    private static void mergeLists(Map<String, Object> mergedResult, String key, Object yamlValue) {
        if (!(yamlValue instanceof List && mergedResult.get(key) instanceof List)) {
            throw new IllegalArgumentException("Cannot merge a list with a non-list: " + key);
        }

        List<Object> originalList = (List<Object>) mergedResult.get(key);
        originalList.addAll((List<Object>) yamlValue);
    }

}
