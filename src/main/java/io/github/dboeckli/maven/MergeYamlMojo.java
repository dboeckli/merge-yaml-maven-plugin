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
    List<File> files;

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
        if (indentSize < 0) {
            throw new MojoFailureException("indentSize must not be negative");
        }
        if (lineLength < 0) {
            throw new MojoFailureException("lineLength must not be negative");
        }

        Map<String, Object> scope = buildScope(System.getenv(), System.getProperties(), project, varSubstitutionScope);

        try {
            Map<String, Object> merged = YamlMerger.merge(files, scope, varSubstitution, flowStyle, escapeHtml);

            DumperOptions opts = new DumperOptions();
            opts.setDefaultFlowStyle(flowStyle);
            if (indentSize > 0) {
                opts.setIndent(indentSize);
            }
            if (lineLength > 0) {
                opts.setWidth(lineLength);
            }
            String output = new Yaml(opts).dump(merged);

            FileUtils.write(new File(finalYaml), output, StandardCharsets.UTF_8);

            getLog().debug("Written " + finalYaml);
        }
        catch (IOException e) {
            throw new MojoFailureException("Unable to merge yaml", e);
        }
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
