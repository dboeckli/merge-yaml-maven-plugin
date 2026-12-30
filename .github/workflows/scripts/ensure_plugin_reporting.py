#!/usr/bin/env python3
"""Ensure a release-tag POM includes maven-plugin-report-plugin for site generation."""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

POM_NAMESPACE = "http://maven.apache.org/POM/4.0.0"
NAMESPACES = {"m": POM_NAMESPACE}

ET.register_namespace("", POM_NAMESPACE)


def main() -> None:
    pom_path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("pom.xml")
    output_path = Path(sys.argv[2]) if len(sys.argv) > 2 else pom_path
    tree = ET.parse(pom_path)
    root = tree.getroot()

    reporting = root.find("m:reporting", NAMESPACES)
    changed = False
    if reporting is None:
        reporting = ET.Element(f"{{{POM_NAMESPACE}}}reporting")
        ET.SubElement(reporting, f"{{{POM_NAMESPACE}}}plugins")
        profiles = root.find("m:profiles", NAMESPACES)
        build = root.find("m:build", NAMESPACES)
        if profiles is not None:
            root.insert(list(root).index(profiles), reporting)
        elif build is not None:
            root.insert(list(root).index(build) + 1, reporting)
        else:
            root.append(reporting)
        changed = True

    plugins = reporting.find("m:plugins", NAMESPACES)
    if plugins is None:
        plugins = ET.SubElement(reporting, f"{{{POM_NAMESPACE}}}plugins")
        changed = True

    report_plugin_exists = any(
        plugin.findtext("m:artifactId", namespaces=NAMESPACES) == "maven-plugin-report-plugin"
        for plugin in plugins.findall("m:plugin", NAMESPACES)
    )
    if not report_plugin_exists:
        plugin = ET.SubElement(plugins, f"{{{POM_NAMESPACE}}}plugin")
        ET.SubElement(plugin, f"{{{POM_NAMESPACE}}}groupId").text = "org.apache.maven.plugins"
        ET.SubElement(plugin, f"{{{POM_NAMESPACE}}}artifactId").text = "maven-plugin-report-plugin"
        ET.SubElement(plugin, f"{{{POM_NAMESPACE}}}version").text = "${maven.plugin-tools.version}"
        changed = True

    if changed or output_path != pom_path:
        tree.write(output_path, encoding="UTF-8", xml_declaration=True)


if __name__ == "__main__":
    main()
