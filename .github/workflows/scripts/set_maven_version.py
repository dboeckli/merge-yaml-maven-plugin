#!/usr/bin/env python3
"""Derive the Maven version for the current branch and write GitHub Actions outputs."""

import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def error_exit(message: str) -> None:
    print(f"Error: {message}", file=sys.stderr)
    raise SystemExit(1)


def require_env(name: str) -> str:
    value = os.environ.get(name)
    if value is None:
        error_exit(f"Environment variable {name} is not set")
    return value


def write_output(name: str, value: str) -> None:
    output_path = os.environ.get("GITHUB_OUTPUT")
    if not output_path:
        error_exit("Environment variable GITHUB_OUTPUT is not set")
    with Path(output_path).open("a", encoding="utf-8") as output:
        output.write(f"{name}={value}\n")


def text(element: ET.Element | None) -> str:
    if element is None or element.text is None:
        return ""
    return element.text.strip()


def child_text(root: ET.Element, tag: str) -> str:
    return text(root.find(f"{{*}}{tag}"))


def read_pom_values() -> tuple[str, str, str, str]:
    try:
        root = ET.parse("pom.xml").getroot()
    except Exception as exc:
        print(f"failed to parse pom.xml: {exc}", file=sys.stderr)
        raise SystemExit(1)

    properties: dict[str, str] = {}
    properties_element = root.find("{*}properties")
    if properties_element is not None:
        for element in properties_element:
            properties[element.tag.split("}")[-1]] = text(element)

    def resolve(value: str) -> str:
        return re.sub(r"\$\{([^}]+)\}", lambda match: properties.get(match.group(1), match.group(0)), value)

    parent = root.find("{*}parent")
    version = resolve(child_text(root, "version"))
    if not version and parent is not None:
        version = resolve(text(parent.find("{*}version")))
    group_id = resolve(child_text(root, "groupId"))
    if not group_id and parent is not None:
        group_id = resolve(text(parent.find("{*}groupId")))
    artifact_id = resolve(child_text(root, "artifactId"))
    organization = ""
    organization_element = root.find("{*}organization")
    if organization_element is not None:
        organization = resolve(text(organization_element.find("{*}name")))

    if not version:
        error_exit("pom.xml: missing project version")
    if not artifact_id:
        error_exit("pom.xml: missing project artifactId")
    if not group_id:
        error_exit("pom.xml: missing project groupId")

    return version, artifact_id, group_id, organization


def main() -> None:
    event_name = os.environ.get("EVENT_NAME", "")
    if event_name == "pull_request":
        branch_name = f"PR_{require_env('HEAD_REF')}"
    else:
        branch_name = require_env("BRANCH_NAME")

    print(f"### Branch is {branch_name}")

    branch = re.sub(r"[^a-zA-Z0-9]", "_", branch_name)
    print(f"### Cleaned branch is  {branch}")
    write_output("BRANCH_NAME", branch)

    mvn_version, artifact_id, group_id, organization = read_pom_values()
    write_output("MVN_VERSION", mvn_version)
    write_output("ARTIFACT_ID", artifact_id)
    write_output("GROUP_ID", group_id)
    write_output("ORGANIZATION", organization)
    print(f"### Current version is: {mvn_version}")

    parts = mvn_version.split("-")
    prefix = parts[0]
    suffix = parts[1] if len(parts) > 1 else mvn_version
    print(f"### Suffix is: {suffix}")
    print(f"### Prefix is: {prefix}")

    if branch not in ("master", "main"):
        available_length = 63 - len(prefix) - len(suffix) - 2
        truncated_branch = branch[:max(available_length, 0)]
        new_version = f"{prefix}_{truncated_branch}-{suffix}"
    else:
        new_version = mvn_version

    write_output("BRANCH_MVN_VERSION", new_version)
    print(f"### Changed version in pom.xml files to {new_version}")


if __name__ == "__main__":
    main()
