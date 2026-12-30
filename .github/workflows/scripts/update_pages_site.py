#!/usr/bin/env python3
"""Update the persistent gh-pages site with versioned Maven plugin documentation."""

import argparse
import json
import re
import shutil
from pathlib import Path

VERSION_PATTERN = re.compile(r"^\d+(?:\.\d+)*$")

REDIRECT_HTML = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta http-equiv="refresh" content="0; url=latest/plugin-info.html">
<link rel="canonical" href="latest/plugin-info.html">
<title>Plugin Details</title>
</head>
<body>
<p>Redirecting to <a href="latest/plugin-info.html">latest/plugin-info.html</a>...</p>
</body>
</html>
"""


def version_key(version: str) -> tuple:
    return tuple(int(part) for part in version.split("."))


def copy_tree(source: Path, target: Path) -> None:
    if target.exists():
        shutil.rmtree(target)
    shutil.copytree(source, target)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--site", required=True, type=Path)
    parser.add_argument("--built-site", required=True, type=Path)
    parser.add_argument("--docs", required=True, type=Path)
    parser.add_argument("--version", required=True)
    parser.add_argument("--latest-version", required=True)
    parser.add_argument("--release-event", action="store_true")
    args = parser.parse_args()

    if not (args.built_site / "plugin-info.html").exists():
        raise SystemExit(f"Missing generated plugin documentation in {args.built_site}")

    args.site.mkdir(parents=True, exist_ok=True)

    version_dir = args.site / args.version
    if args.release_event or not (version_dir / "plugin-info.html").exists():
        copy_tree(args.built_site, version_dir)

    if args.version == args.latest_version:
        copy_tree(version_dir, args.site / "latest")

    for child in args.docs.iterdir():
        destination = args.site / child.name
        if child.is_dir():
            copy_tree(child, destination)
        else:
            if destination.exists():
                destination.unlink()
            shutil.copy2(child, destination)

    (args.site / "plugin-info.html").write_text(REDIRECT_HTML, encoding="UTF-8")

    versions = sorted(
        [
            entry.name
            for entry in args.site.iterdir()
            if entry.is_dir()
            and VERSION_PATTERN.match(entry.name)
            and (entry / "plugin-info.html").exists()
        ],
        key=version_key,
        reverse=True,
    )
    if args.latest_version not in versions:
        raise SystemExit(f"Latest version directory missing: {args.latest_version}")

    versions_json = {"latest": args.latest_version, "versions": versions}
    (args.site / "versions.json").write_text(json.dumps(versions_json, indent=2) + "\n", encoding="UTF-8")


if __name__ == "__main__":
    main()
