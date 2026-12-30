#!/usr/bin/env python3
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).with_name("set_maven_version.py")

POM = """<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>demo</artifactId>
  <version>1.2.3-SNAPSHOT</version>
  <organization>
    <name>Example Org</name>
  </organization>
</project>
"""

PARENT_POM = """<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.example</groupId>
    <artifactId>parent</artifactId>
    <version>${revision}</version>
  </parent>
  <artifactId>demo</artifactId>
  <properties>
    <revision>2.0.0-SNAPSHOT</revision>
  </properties>
</project>
"""


class SetMavenVersionTest(unittest.TestCase):

    def run_script(self, pom: str | None, event_name: str = "push", branch_name: str = "main",
            head_ref: str = "") -> tuple[subprocess.CompletedProcess, dict[str, str]]:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            if pom is not None:
                (root / "pom.xml").write_text(pom, encoding="UTF-8")
            output_path = root / "github-output.txt"
            env = os.environ.copy()
            env.update({
                "EVENT_NAME": event_name,
                "BRANCH_NAME": branch_name,
                "HEAD_REF": head_ref,
                "GITHUB_OUTPUT": str(output_path),
            })
            completed = subprocess.run(
                [sys.executable, str(SCRIPT)],
                cwd=root,
                env=env,
                capture_output=True,
                text=True,
                check=False,
            )
            outputs = {}
            if output_path.exists():
                for line in output_path.read_text(encoding="UTF-8").splitlines():
                    key, _, value = line.partition("=")
                    outputs[key] = value
            return completed, outputs

    def test_main_keeps_snapshot_version(self) -> None:
        completed, outputs = self.run_script(POM, branch_name="main")

        self.assertEqual(0, completed.returncode, completed.stderr)
        self.assertEqual("main", outputs["BRANCH_NAME"])
        self.assertEqual("1.2.3-SNAPSHOT", outputs["MVN_VERSION"])
        self.assertEqual("demo", outputs["ARTIFACT_ID"])
        self.assertEqual("com.example", outputs["GROUP_ID"])
        self.assertEqual("Example Org", outputs["ORGANIZATION"])
        self.assertEqual("1.2.3-SNAPSHOT", outputs["BRANCH_MVN_VERSION"])

    def test_feature_branch_sanitizes_name_and_builds_version(self) -> None:
        completed, outputs = self.run_script(POM, branch_name="feature/foo-bar#1")

        self.assertEqual(0, completed.returncode, completed.stderr)
        self.assertEqual("feature_foo_bar_1", outputs["BRANCH_NAME"])
        self.assertEqual("1.2.3_feature_foo_bar_1-SNAPSHOT", outputs["BRANCH_MVN_VERSION"])

    def test_pull_request_uses_head_ref(self) -> None:
        completed, outputs = self.run_script(
                POM,
                event_name="pull_request",
                branch_name="ignored",
                head_ref="feature/pr-1")

        self.assertEqual(0, completed.returncode, completed.stderr)
        self.assertEqual("PR_feature_pr_1", outputs["BRANCH_NAME"])
        self.assertEqual("1.2.3_PR_feature_pr_1-SNAPSHOT", outputs["BRANCH_MVN_VERSION"])

    def test_long_branch_is_truncated_to_63_characters(self) -> None:
        branch = "x" * 100
        completed, outputs = self.run_script(POM, branch_name=branch)

        self.assertEqual(0, completed.returncode, completed.stderr)
        expected = "1.2.3_" + ("x" * 48) + "-SNAPSHOT"
        self.assertEqual(63, len(expected))
        self.assertEqual(expected, outputs["BRANCH_MVN_VERSION"])

    def test_parent_and_property_resolution(self) -> None:
        completed, outputs = self.run_script(PARENT_POM, branch_name="main")

        self.assertEqual(0, completed.returncode, completed.stderr)
        self.assertEqual("2.0.0-SNAPSHOT", outputs["MVN_VERSION"])
        self.assertEqual("com.example", outputs["GROUP_ID"])
        self.assertEqual("demo", outputs["ARTIFACT_ID"])
        self.assertEqual("", outputs["ORGANIZATION"])

    def test_missing_pom_fails(self) -> None:
        completed, outputs = self.run_script(None, branch_name="main")

        self.assertEqual(1, completed.returncode)
        self.assertIn("failed to parse pom.xml", completed.stderr)
        self.assertEqual("main", outputs["BRANCH_NAME"])

    def test_missing_version_fails(self) -> None:
        pom = """<project xmlns="http://maven.apache.org/POM/4.0.0">
          <groupId>com.example</groupId>
          <artifactId>demo</artifactId>
        </project>"""
        completed, _ = self.run_script(pom, branch_name="main")

        self.assertEqual(1, completed.returncode)
        self.assertIn("missing project version", completed.stderr)


if __name__ == "__main__":
    unittest.main()
