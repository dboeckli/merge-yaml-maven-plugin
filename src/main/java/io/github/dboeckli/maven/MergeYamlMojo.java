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

import org.apache.commons.io.FileUtils;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

@Mojo(name = "mergeYaml", defaultPhase = LifecyclePhase.INITIALIZE, requiresDependencyResolution = ResolutionScope.NONE,
        threadSafe = true)
public class MergeYamlMojo extends AbstractMojo {

    @Parameter(name = "finalYaml", required = true, property = "merge-yaml.finalYaml")
    String finalYaml;

    @Parameter(name = "files", required = true, property = "merge-yaml.files")
    List<String> files;

    @Parameter(name = "baseDir", property = "merge-yaml.baseDir", defaultValue = "${project.basedir}")
    File baseDir;

    @Parameter(name = "check", property = "merge-yaml.check", defaultValue = "false")
    boolean check;

    @Parameter(name = "logFiles", property = "merge-yaml.logFiles", defaultValue = "false")
    boolean logFiles;

    @Parameter(name = "listMergeStrategy", property = "merge-yaml.listMergeStrategy", defaultValue = "APPEND")
    String listMergeStrategy = "APPEND";

    @Parameter(name = "nullHandling", property = "merge-yaml.nullHandling", defaultValue = "KEEP")
    String nullHandling = "KEEP";

    @Parameter(name = "ignoreMissingFiles", property = "merge-yaml.ignoreMissingFiles", defaultValue = "false")
    boolean ignoreMissingFiles;

    @Parameter(name = "keyIgnorePrefix", property = "merge-yaml.keyIgnorePrefix")
    String keyIgnorePrefix;

    @Parameter(name = "preserveComments", property = "merge-yaml.preserveComments", defaultValue = "false")
    boolean preserveComments;

    @Parameter(name = "flowStyle", property = "merge-yaml.flowStyle", defaultValue = "AUTO")
    DumperOptions.FlowStyle flowStyle;

    @Parameter(name = "varSubstitution", property = "merge-yaml.varSubstitution", defaultValue = "MUSTACHE")
    String varSubstitution;

    @Parameter(name = "varSubstitutionScope", property = "merge-yaml.varSubstitutionScope", defaultValue = "ENV")
    String varSubstitutionScope = "ENV";

    @Parameter(name = "escapeHtml", property = "merge-yaml.escapeHtml", defaultValue = "true")
    boolean escapeHtml = true;

    @Parameter(name = "skip", property = "merge-yaml.skip", defaultValue = "false")
    boolean skip;

    @Parameter(name = "indentSize", property = "merge-yaml.indentSize")
    int indentSize;

    @Parameter(name = "lineLength", property = "merge-yaml.lineLength")
    int lineLength;

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    MavenProject project;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping YAML merge");
            return;
        }
        validateFormattingOptions();

        MergeOptions options = mergeOptions();
        Map<String, Object> scope = buildScope(System.getenv(), System.getProperties(), project, varSubstitutionScope);
        File effectiveBaseDir = effectiveBaseDir();

        try {
            List<File> resolvedFiles = resolveFiles(effectiveBaseDir);
            String output = renderOutput(resolvedFiles, scope, options);
            writeOutput(resolveOutputFile(effectiveBaseDir), output);
        }
        catch (IOException e) {
            throw new MojoFailureException("Unable to merge yaml", e);
        }
    }

    private void validateFormattingOptions() throws MojoFailureException {
        if (indentSize < 0) {
            throw new MojoFailureException("indentSize must not be negative");
        }
        if (lineLength < 0) {
            throw new MojoFailureException("lineLength must not be negative");
        }
    }

    private List<File> resolveFiles(File effectiveBaseDir) throws MojoFailureException, IOException {
        YamlFileResolver.Resolution resolution = YamlFileResolver.resolve(files, effectiveBaseDir, ignoreMissingFiles);
        for (String warning : resolution.warnings()) {
            getLog().warn(warning);
        }
        List<File> resolvedFiles = resolution.files();
        if (resolvedFiles.isEmpty()) {
            throw new MojoFailureException("No YAML files to merge");
        }
        if (logFiles) {
            logResolvedFiles(resolvedFiles);
        }
        return resolvedFiles;
    }

    private void logResolvedFiles(List<File> resolvedFiles) {
        for (int i = 0; i < resolvedFiles.size(); i++) {
            getLog().info("Merging YAML file " + (i + 1) + "/" + resolvedFiles.size() + ": " + resolvedFiles.get(i));
        }
    }

    private String renderOutput(List<File> resolvedFiles, Map<String, Object> scope, MergeOptions options)
            throws IOException {
        if (options.preserveComments()) {
            CommentPreservingYamlMerger.MergeSettings settings = new CommentPreservingYamlMerger.MergeSettings(scope,
                    varSubstitution, flowStyle, escapeHtml, indentSize, lineLength);
            return CommentPreservingYamlMerger.merge(resolvedFiles, settings, options);
        }
        Map<String, Object> merged = YamlMerger.merge(resolvedFiles, scope, varSubstitution, flowStyle, escapeHtml,
                options);
        return new Yaml(dumperOptions()).dump(merged);
    }

    private DumperOptions dumperOptions() {
        DumperOptions opts = new DumperOptions();
        opts.setDefaultFlowStyle(flowStyle);
        if (indentSize > 0) {
            opts.setIndent(indentSize);
        }
        if (lineLength > 0) {
            opts.setWidth(lineLength);
        }
        return opts;
    }

    private void writeOutput(File outputFile, String output) throws IOException, MojoFailureException {
        if (check) {
            checkOutput(outputFile, output);
        }
        else {
            FileUtils.write(outputFile, output, StandardCharsets.UTF_8);
            getLog().debug("Written " + finalYaml);
        }
    }

    private MergeOptions mergeOptions() throws MojoFailureException {
        MergeOptions.ListMergeStrategy strategy;
        try {
            strategy = MergeOptions.ListMergeStrategy.valueOf(listMergeStrategy);
        }
        catch (IllegalArgumentException | NullPointerException e) {
            throw new MojoFailureException("Unsupported listMergeStrategy: " + listMergeStrategy
                    + " (expected APPEND, REPLACE, PREPEND or UNIQUE)");
        }
        MergeOptions.NullHandling nullMode;
        try {
            nullMode = MergeOptions.NullHandling.valueOf(nullHandling);
        }
        catch (IllegalArgumentException | NullPointerException e) {
            throw new MojoFailureException(
                    "Unsupported nullHandling: " + nullHandling + " (expected KEEP, SKIP or REMOVE)");
        }
        return new MergeOptions(strategy, nullMode, keyIgnorePrefix, preserveComments);
    }

    private void checkOutput(File outputFile, String output) throws MojoFailureException, IOException {
        if (!outputFile.isFile()) {
            throw new MojoFailureException("Check failed: " + finalYaml + " does not exist");
        }
        byte[] existing = Files.readAllBytes(outputFile.toPath());
        if (!Arrays.equals(existing, output.getBytes(StandardCharsets.UTF_8))) {
            throw new MojoFailureException("Check failed: " + finalYaml + " is out of date");
        }
        getLog().info("YAML output is up to date: " + finalYaml);
    }

    private File effectiveBaseDir() {
        if (baseDir != null) {
            return baseDir;
        }
        if (project != null && project.getBasedir() != null) {
            return project.getBasedir();
        }
        return new File(".");
    }

    private File resolveOutputFile(File effectiveBaseDir) {
        File outputFile = new File(finalYaml);
        if (outputFile.isAbsolute()) {
            return outputFile;
        }
        return new File(effectiveBaseDir, finalYaml);
    }

    static Map<String, Object> buildScope(Map<String, String> env, Properties systemProperties, MavenProject project,
            String varSubstitutionScope) {
        if ("ENV".equals(varSubstitutionScope)) {
            return new HashMap<String, Object>(env);
        }
        if (!"ALL".equals(varSubstitutionScope)) {
            throw new IllegalArgumentException("Unsupported varSubstitutionScope: " + varSubstitutionScope);
        }
        Map<String, Object> scope = new HashMap<String, Object>(env);
        for (String name : systemProperties.stringPropertyNames()) {
            scope.put(name, systemProperties.getProperty(name));
        }
        for (String name : project.getProperties().stringPropertyNames()) {
            scope.put(name, project.getProperties().getProperty(name));
        }
        scope.put("project.groupId", project.getGroupId());
        scope.put("project.artifactId", project.getArtifactId());
        scope.put("project.version", project.getVersion());
        scope.put("project.name", project.getName());
        scope.put("project.basedir", project.getBasedir().getAbsolutePath());
        scope.put("project.build.directory", project.getBuild().getDirectory());
        return scope;
    }

}
