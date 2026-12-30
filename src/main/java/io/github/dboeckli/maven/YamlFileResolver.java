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

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

final class YamlFileResolver {

    private YamlFileResolver() {
    }

    static List<File> resolve(List<String> entries, File baseDir) throws IOException {
        Path base = baseDir.toPath().toAbsolutePath().normalize();
        List<File> resolved = new ArrayList<>();
        Set<Path> seen = new HashSet<>();
        for (String entry : entries) {
            List<Path> matches = resolveEntry(base, entry);
            for (Path match : matches) {
                Path normalized = match.toAbsolutePath().normalize();
                if (seen.add(normalized)) {
                    resolved.add(normalized.toFile());
                }
            }
        }
        return resolved;
    }

    private static List<Path> resolveEntry(Path base, String entry) throws IOException {
        Path candidate = base.resolve(entry).normalize();
        if (Files.isDirectory(candidate)) {
            return expandDirectory(base, candidate, entry);
        }
        if (hasGlobMeta(entry)) {
            return expandGlob(base, entry);
        }
        return List.of(candidate);
    }

    private static List<Path> expandDirectory(Path base, Path directory, String entry) throws IOException {
        try (Stream<Path> stream = Files.walk(directory)) {
            List<Path> matches = stream.filter(Files::isRegularFile)
                .filter(YamlFileResolver::isYamlFile)
                .sorted(Comparator.comparing((Path path) -> sortKey(base, path)))
                .toList();
            if (matches.isEmpty()) {
                throw new IllegalArgumentException("No YAML files found in directory: " + entry);
            }
            return matches;
        }
    }

    private static List<Path> expandGlob(Path base, String pattern) throws IOException {
        boolean absolute = Paths.get(pattern).isAbsolute();
        Path matchBase = absolute ? base.getRoot() : base;
        PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
        Path walkRoot = matchBase;
        for (String segment : pattern.split("[/\\\\]")) {
            if (segment.isEmpty()) {
                continue;
            }
            if (hasGlobMeta(segment)) {
                break;
            }
            walkRoot = walkRoot.resolve(segment);
        }
        if (!Files.isDirectory(walkRoot)) {
            throw new IllegalArgumentException("No files matched pattern: " + pattern);
        }
        try (Stream<Path> stream = Files.walk(walkRoot)) {
            List<Path> matches = stream.filter(Files::isRegularFile)
                .filter((path) -> matcher.matches(matchBase.relativize(path)))
                .sorted(Comparator.comparing((Path path) -> sortKey(base, path)))
                .toList();
            if (matches.isEmpty()) {
                throw new IllegalArgumentException("No files matched pattern: " + pattern);
            }
            return matches;
        }
    }

    private static boolean hasGlobMeta(String value) {
        return value.indexOf('*') >= 0 || value.indexOf('?') >= 0 || value.indexOf('[') >= 0 || value.indexOf(']') >= 0
                || value.indexOf('{') >= 0 || value.indexOf('}') >= 0;
    }

    private static boolean isYamlFile(Path path) {
        String name = path.getFileName().toString();
        return name.endsWith(".yaml") || name.endsWith(".yml");
    }

    private static String sortKey(Path base, Path path) {
        return base.relativize(path).toString().replace(File.separatorChar, '/');
    }

}
