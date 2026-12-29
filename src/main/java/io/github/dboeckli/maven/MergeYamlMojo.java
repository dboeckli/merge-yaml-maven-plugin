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
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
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
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mojo(name = "mergeYaml",
	defaultPhase = LifecyclePhase.INITIALIZE,
	requiresDependencyResolution = ResolutionScope.NONE, threadSafe = true)
public class MergeYamlMojo extends AbstractMojo {
	private static final DefaultMustacheFactory DEFAULT_MUSTACHE_FACTORY = new DefaultMustacheFactory();

	enum VarSubstitution { NONE, MUSTACHE }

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
		DumperOptions opts = new DumperOptions();
		opts.setDefaultFlowStyle(flowStyle);
		Yaml yaml = new Yaml(opts);
		Map<String, Object> scope = new HashMap<String, Object>();

		scope.putAll(System.getenv());


		try {
			String output = yaml.dump(merge(files, scope, yaml));

			FileUtils.write(new File(finalYaml), output, StandardCharsets.UTF_8);

			getLog().debug("Written " + finalYaml);
		} catch (IOException e) {
			throw new MojoFailureException("Unable to merge yaml", e);
		}
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> merge(List<File> files, Map<String, Object> scope, Yaml yaml) throws IOException {
		Map<String, Object> mergedResult = new LinkedHashMap<String, Object>();
		for (File file : files) {
			try (InputStream in = new FileInputStream(file)) {
				final String entireFile = IOUtils.toString(in, StandardCharsets.UTF_8);

				String substitutedFile;
				switch(VarSubstitution.valueOf(varSubstitution)) {
					case MUSTACHE:
						final StringWriter writer = new StringWriter(entireFile.length() + 10);
						DEFAULT_MUSTACHE_FACTORY.compile(new StringReader(entireFile), "mergeyml_"+System.currentTimeMillis()).execute(writer, scope);
						substitutedFile = writer.toString();
						break;

					default:
						substitutedFile = entireFile;
						break;
				}

				final Map<String, Object> yamlContents = (Map<String, Object>) yaml.load(substitutedFile);

				merge_internal(mergedResult, yamlContents);
				getLog().info("loaded YML from "+file+": "+yamlContents);
			}
		}

		return mergedResult;
	}

	@SuppressWarnings("unchecked")
	private void merge_internal(Map<String, Object> mergedResult, Map<String, Object> yamlContents) {

		if (yamlContents == null) return;

		for (String key : yamlContents.keySet()) {

			Object yamlValue = yamlContents.get(key);
			if (yamlValue == null) {
				addToMergedResult(mergedResult, key, yamlValue);
				continue;
			}

			Object existingValue = mergedResult.get(key);
			if (existingValue != null) {
				if (yamlValue instanceof Map) {
					if (existingValue instanceof Map) {
						merge_internal((Map<String, Object>) existingValue, (Map<String, Object>)  yamlValue);
					} else if (existingValue instanceof String) {
						throw new IllegalArgumentException("Cannot merge complex element into a simple element: "+key);
					} else {
						throw unknownValueType(key, yamlValue);
					}
				} else if (yamlValue instanceof List) {
					mergeLists(mergedResult, key, yamlValue);

				} else if (yamlValue instanceof String
					|| yamlValue instanceof Boolean
					|| yamlValue instanceof Double
					|| yamlValue instanceof Integer) {
					getLog().debug("overriding value of "+key+" with value "+yamlValue);
					addToMergedResult(mergedResult, key, yamlValue);

				} else {
					throw unknownValueType(key, yamlValue);
				}

			} else {
				if (yamlValue instanceof Map
					|| yamlValue instanceof List
					|| yamlValue instanceof String
					|| yamlValue instanceof Boolean
					|| yamlValue instanceof Integer
					|| yamlValue instanceof Double) {
					getLog().debug("adding new key->value: "+key+"->"+yamlValue);
					addToMergedResult(mergedResult, key, yamlValue);
				} else {
					throw unknownValueType(key, yamlValue);
				}
			}
		}
	}

	private IllegalArgumentException unknownValueType(String key, Object yamlValue) {
		final String msg = "Cannot merge element of unknown type: " + key + ": " + yamlValue.getClass().getName();
		getLog().error(msg);
		return new IllegalArgumentException(msg);
	}

	private Object addToMergedResult(Map<String, Object> mergedResult, String key, Object yamlValue) {
		return mergedResult.put(key, yamlValue);
	}

	@SuppressWarnings("unchecked")
	private void mergeLists(Map<String, Object> mergedResult, String key, Object yamlValue) {
		if (! (yamlValue instanceof List && mergedResult.get(key) instanceof List)) {
			throw new IllegalArgumentException("Cannot merge a list with a non-list: "+key);
		}

		List<Object> originalList = (List<Object>) mergedResult.get(key);
		originalList.addAll((List<Object>) yamlValue);
	}
}
