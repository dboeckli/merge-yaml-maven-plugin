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
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    @Parameter(name = "indentSize", property = "merge-yaml.indentSize")
    int indentSize;

    @Parameter(name = "lineLength", property = "merge-yaml.lineLength")
    int lineLength;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        Map<String, Object> scope = new HashMap<String, Object>();
        scope.putAll(System.getenv());

        try {
            Map<String, Object> merged = YamlMerger.merge(files, scope, varSubstitution, flowStyle);

            DumperOptions opts = new DumperOptions();
            opts.setDefaultFlowStyle(flowStyle);
            String output = new Yaml(opts).dump(merged);

            FileUtils.write(new File(finalYaml), output, StandardCharsets.UTF_8);

            getLog().debug("Written " + finalYaml);
        }
        catch (IOException e) {
            throw new MojoFailureException("Unable to merge yaml", e);
        }
    }

}
