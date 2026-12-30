#!/usr/bin/env python3
"""Convert Maven Invoker Plugin XML reports to JUnit XML for CI test reporting."""

import xml.etree.ElementTree as ET
from pathlib import Path

REPORTS_DIR = Path("target/invoker-reports")
OUTPUT_FILE = REPORTS_DIR / "junit" / "TEST-maven-invoker.xml"


def main() -> None:
    build_files = sorted(REPORTS_DIR.glob("BUILD-*.xml"))
    jobs = [ET.parse(path).getroot() for path in build_files]

    failures = sum(1 for job in jobs if job.get("result") != "success")
    total_time = sum(float(job.get("time", "0")) for job in jobs)
    suite = ET.Element(
        "testsuite",
        {
            "name": "maven-invoker",
            "tests": str(len(jobs)),
            "failures": str(failures),
            "errors": "0",
            "skipped": "0",
            "time": f"{total_time:.3f}",
        },
    )

    for job in jobs:
        name = job.get("project", "unknown").removesuffix("/pom.xml")
        testcase = ET.SubElement(
            suite,
            "testcase",
            {
                "classname": "maven-invoker",
                "name": name,
                "time": job.get("time", "0"),
            },
        )
        if job.get("result") != "success":
            failure = ET.SubElement(
                testcase,
                "failure",
                {"message": f"Invoker build result: {job.get('result')}"},
            )
            failure.text = f"Build log: {job.get('buildlog', '')}"

    OUTPUT_FILE.parent.mkdir(parents=True, exist_ok=True)
    ET.ElementTree(suite).write(OUTPUT_FILE, encoding="UTF-8", xml_declaration=True)


if __name__ == "__main__":
    main()
