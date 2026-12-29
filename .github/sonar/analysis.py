"""Configure one analysis over the original files and check its published inventory."""

import json
import os
from pathlib import Path
import subprocess
import sys
import time
from urllib.parse import urlencode
from urllib.request import urlopen

PROJECT = "Hiveko75_presentation-tweaks"
OUTPUT = Path("build/sonar")
LANGUAGES = {"java": "Java", "py": "Python"}
TEST = "tools/test_analysis.py"


def tracked_files():
    return subprocess.check_output(
        ["git", "ls-tree", "-r", "--name-only", "-z", os.environ["GITHUB_SHA"]],
        text=True,
    ).split("\0")[:-1]


def api(endpoint, **params):
    url = f"https://sonarcloud.io/api/{endpoint}?{urlencode(params)}"
    with urlopen(url, timeout=30) as response:
        return json.load(response)


def latest():
    return api("project_analyses/search", project=PROJECT, ps=1)["analyses"][0]


def modules():
    # Keep one module per original root, using the newest target that compiles it.
    owners = {}
    versions = [path.stem for path in Path("versions").glob("*.properties")]
    versions.extend(path.parent.name[2:] for path in Path(".").glob("mc1.21.*/gradle.properties"))
    for version in sorted(versions, key=lambda v: tuple(map(int, v.split(".")))):
        out = OUTPUT / version
        if not any((out / "main").rglob("*.class")):
            raise SystemExit(f"No analysis bytecode for {version}")
        java = (out / "release").read_text().strip()
        for source in (out / "roots").read_text().splitlines():
            folder = Path(source).parent
            owners[folder] = (version, java)
    tracked = {p for p in tracked_files() if p.endswith(".java")}
    mapped = {p.as_posix() for folder in owners for scope in ("java", "test")
              for p in (folder / scope).rglob("*.java")}
    if not tracked or tracked != mapped:
        raise SystemExit(f"Java source roots differ from Git: {sorted(tracked ^ mapped)}")
    return owners


def configure():
    settings = {
        "sonar.projectKey": PROJECT,
        "sonar.organization": "hiveko75",
        "sonar.sources": ".github",
        "sonar.tests": TEST,
        "sonar.python.version": "3.12",
        "sonar.python.coverage.reportPaths": "build/sonar/python.xml",
        "sonar.sourceEncoding": "UTF-8",
    }
    names = []
    for folder, (version, java) in modules().items():
        name = folder.name.replace(".", "_")
        names.append(name)
        out = (OUTPUT / version).resolve()
        libs = (out / "libraries").read_text()
        sources = ["java", "resources"]
        prefix = name + ".sonar."
        settings[prefix + "projectBaseDir"] = folder.as_posix()
        settings[prefix + "sources"] = ",".join(s for s in sources if (folder / s).is_dir())
        settings[prefix + "java.source"] = java
        settings[prefix + "java.jdkHome"] = os.environ[f"JAVA_HOME_{java}_X64"]
        settings[prefix + "java.binaries"] = str(out / "main")
        settings[prefix + "java.libraries"] = libs
        report = out / "jacoco.xml"
        if report.is_file():
            settings[prefix + "coverage.jacoco.xmlReportPaths"] = str(report)
        if (folder / "test").is_dir():
            if not report.is_file() or not any((out / "test").rglob("*.class")):
                raise SystemExit(f"Missing test bytecode or coverage for {version}")
            settings[prefix + "tests"] = "test"
            settings[prefix + "java.test.binaries"] = f"{out / 'test'},{out / 'main'}"
            settings[prefix + "java.test.libraries"] = libs + "," + (out / "test-libraries").read_text()
        print(f"{folder} uses Minecraft {version}, Java {java}")
    settings["sonar.modules"] = ",".join(names)
    Path("sonar-project.properties").write_text("".join(f"{k}={v}\n" for k, v in settings.items()))
    (OUTPUT / "previous").write_text(latest()["key"])


def inventory():
    page = 1
    result = []
    while True:
        data = api("components/tree", component=PROJECT, qualifiers="FIL,UTS", ps=500, p=page)
        result.extend((c["language"], c["path"], c["qualifier"]) for c in data["components"]
                      if c.get("language") in LANGUAGES)
        if page * 500 >= data["paging"]["total"]:
            return sorted(result)
        page += 1


def verify():
    revision = os.environ["GITHUB_SHA"]
    previous = (OUTPUT / "previous").read_text()
    expected = sorted((lang, path, "UTS" if path == TEST or "/test/" in path else "FIL")
                      for path in tracked_files() for lang in LANGUAGES if path.endswith("." + lang))
    for _ in range(60):
        analysis = latest()
        if analysis["key"] != previous and analysis.get("revision") == revision:
            actual = inventory()
            if latest()["key"] != analysis["key"]:
                raise SystemExit("Analysis changed during verification")
            if actual != expected or not expected:
                print("Missing:", sorted(set(expected) - set(actual)))
                print("Unexpected:", sorted(set(actual) - set(expected)))
                raise SystemExit(f"Inventory mismatch: {len(actual)} reported, {len(expected)} tracked")
            counts = []
            for lang, name in LANGUAGES.items():
                kinds = [kind for language, _, kind in actual if language == lang]
                counts.append(f"{len(kinds)} {name} files ({kinds.count('FIL')} source, {kinds.count('UTS')} test)")
            message = f"SonarQube analysis {analysis['key']} verified {' and '.join(counts)} at {revision}."
            print(message)
            with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
                print(message, file=summary)
            return
        time.sleep(10)
    raise SystemExit(f"No new SonarQube analysis for {revision} within ten minutes")


if __name__ == "__main__":
    {"configure": configure, "verify": verify}[sys.argv[1]]()
