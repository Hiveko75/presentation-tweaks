"""Exercise the actual scanner configuration and inventory checks without network access."""
from contextlib import chdir
import importlib.util
import io
import json
import os
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch


spec = importlib.util.spec_from_file_location("analysis", ".github/sonar/analysis.py")
analysis = importlib.util.module_from_spec(spec)
spec.loader.exec_module(analysis)


class AnalysisTests(unittest.TestCase):
    def setUp(self):
        self.enterContext(patch("sys.stdout", new_callable=io.StringIO))
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.out = Path(directory.name)
        self.enterContext(patch.object(analysis, "OUTPUT", self.out))
        # Isolate the scanner settings without replacing the process environment inherited by Git.
        self.enterContext(patch.object(analysis, "os")).environ = {
            "GITHUB_SHA": "HEAD", "GITHUB_STEP_SUMMARY": str(self.out / "summary"),
            "JAVA_HOME_21_X64": "/jdk21", "JAVA_HOME_25_X64": "/jdk25",
        }
        self.previous = {"key": "old", "revision": "before"}
        self.current = {"key": "current", "revision": "HEAD"}
        (self.out / "previous").write_text("old")

    def prepare_targets(self):
        for version in ("1.21.1", "1.21.11", "26.1.2", "26.2", "26.3", "26.4"):
            folder = self.out / version
            (folder / "main").mkdir(parents=True)
            (folder / "main/example.class").touch()
            (folder / "libraries").write_text(f"/{version}.jar")
            (folder / "release").write_text("21" if version.startswith("1.") else "25")
            (folder / "test").mkdir()
            (folder / "test/example.class").touch()
            (folder / "test-libraries").write_text("/fixtures.jar")
            (folder / "jacoco.xml").touch()
            roots = ["src/main/java", f"platform/mc{version}/java", "platform/bloomAll/java"]
            if version in ("26.2", "26.3"):
                roots.append("platform/skyCopy/java")
            if version != "1.21.1":
                roots.append("platform/mc26/java")
                graphics = "renderpearl" if version in ("26.3", "26.4") else "blaze3d"
                roots.append(f"platform/{graphics}/java")
                roots.append("platform/bloom/java")
                roots.append(f"platform/{'bloomGl' if version in ('1.21.11', '26.1.2') else 'bloomSubmit'}/java")
            if version.startswith("26."):
                roots.append("platform/bloom26/java")
            if version in ("1.21.1", "1.21.11", "26.1.2"):
                roots.append("platform/gl/java")
            if version != "26.4":
                roots.append("platform/bloomWriter/java")
                roots.append("platform/horizon/java")
                if version != "1.21.1":
                    roots.append("platform/modernFog/java")
            if version in ("1.21.11", "26.1.2"):
                roots.append("platform/glCloud/java")
            (folder / "roots").write_text("\n".join(roots))

    def test_client_mixins_are_registered_for_each_target(self):
        # The game calls private injection handlers through these configurations.
        self.prepare_targets()
        for roots in self.out.glob("*/roots"):
            version = roots.parent.name
            with self.subTest(version=version):
                sources = set()
                for folder in roots.read_text().splitlines():
                    for source in Path(folder).rglob("*.java"):
                        if "@Mixin(" in source.read_text(encoding="utf-8"):
                            name = ".".join(source.relative_to(folder).with_suffix("").parts)
                            self.assertNotIn(name, sources)
                            sources.add(name)
                if version == "26.4":
                    # This version of cbbg skips the final pass itself.
                    sources.remove("io.github.hiveko.presentationtweaks.mixin.fxaa.CbbgLastStepMixin")
                registered = set()
                resources = Path(f"platform/mc{version}/resources")
                for path in resources.glob("*.mixins.json"):
                    config = json.loads(path.read_text(encoding="utf-8"))
                    for client in config["client"]:
                        name = f"{config['package']}.{client}"
                        self.assertNotIn(name, registered)
                        registered.add(name)
                self.assertTrue(registered)
                self.assertEqual(sources, registered)

    def test_scopes_and_isolation(self):
        self.prepare_targets()
        with patch.object(analysis, "latest", return_value=self.previous), patch.object(Path, "write_text") as write:
            analysis.configure()
        settings = dict(line.split("=", 1) for line in write.call_args_list[0].args[0].splitlines())
        self.assertEqual(settings["sonar.tests"], "tools/test_analysis.py")
        self.assertEqual(settings["sonar.sources"], ".github")
        self.assertEqual(len(settings["sonar.modules"].split(",")), 21)
        for module, version in (("main", "26.4"), ("gl", "26.1.2"), ("blaze3d", "26.2"),
                                ("mc1_21_1", "1.21.1"), ("mc1_21_11", "1.21.11"), ("mc26_3", "26.3"),
                                ("renderpearl", "26.4"), ("mc26", "26.4"),
                                ("horizon", "26.3"), ("modernFog", "26.3"), ("skyCopy", "26.3"), ("glCloud", "26.1.2"),
                                ("bloom", "26.4"), ("bloom26", "26.4"), ("bloomAll", "26.4"),
                                ("bloomGl", "26.1.2"), ("bloomSubmit", "26.4"), ("bloomWriter", "26.3")):
            prefix = module + ".sonar."
            self.assertEqual(settings[prefix + "java.jdkHome"], "/jdk21" if version.startswith("1.") else "/jdk25")
            self.assertEqual(settings[prefix + "java.libraries"], f"/{version}.jar")
            self.assertEqual(Path(settings[prefix + "java.binaries"]), self.out / version / "main")
            self.assertEqual(Path(settings[prefix + "coverage.jacoco.xmlReportPaths"]),
                             self.out / version / "jacoco.xml")
        self.assertEqual(settings["renderpearl.sonar.tests"], "test")
        self.assertEqual(settings["renderpearl.sonar.java.test.libraries"], "/26.4.jar,/fixtures.jar")
        for module in ("main", "gl", "blaze3d", "bloomWriter", "horizon", "mc26"):
            self.assertEqual(settings[module + ".sonar.tests"], "test")
        self.assertEqual(settings["glCloud.sonar.tests"], "test")

    def test_missing_java_coverage(self):
        self.prepare_targets()
        (self.out / "26.3/jacoco.xml").unlink()
        with self.assertRaisesRegex(SystemExit, "Missing test bytecode or coverage for 26.3"):
            analysis.configure()

    def test_incomplete_mapping(self):
        with self.assertRaisesRegex(SystemExit, "No analysis bytecode"):
            analysis.modules()
        self.prepare_targets()
        (self.out / "26.4/roots").write_text("src/main/java")
        with self.assertRaisesRegex(SystemExit, "Java source roots differ"):
            analysis.modules()

    def test_paginated_inventory(self):
        def page(path, language, kind):
            return {"paging": {"total": 501}, "components": [{"path": path, "language": language, "qualifier": kind}]}
        with patch.object(analysis, "api", side_effect=[page("Build.java", "java", "FIL"),
                                                       page("tools/test_x.py", "py", "UTS")]) as api:
            self.assertEqual(analysis.inventory(), [("java", "Build.java", "FIL"), ("py", "tools/test_x.py", "UTS")])
            self.assertEqual(api.call_args.kwargs["p"], 2)

    def assert_analysis_rejected(self, candidate):
        with (
            patch.object(analysis, "tracked_files", return_value=["A.java"]),
            patch.object(analysis, "latest", return_value=candidate),
            patch.object(analysis.time, "sleep"),
            patch.object(analysis, "inventory", return_value=[("java", "A.java", "FIL")]) as inventory,
            self.assertRaisesRegex(SystemExit, "No new"),
        ):
            analysis.verify()
        inventory.assert_not_called()

    def test_rejects_new_analysis_for_wrong_revision(self):
        self.assert_analysis_rejected({**self.current, "revision": "other"})

    def test_rejects_previous_analysis_for_current_revision(self):
        self.assert_analysis_rejected({**self.current, "key": self.previous["key"]})

    def test_revision_and_classification(self):
        files = ["src/main/java/Test.java", ".github/sonar/analysis.py", "tools/test_analysis.py",
                 "platform/renderpearl/test/BloomTest.java"]
        rows = [("java", files[3], "UTS"), ("java", files[0], "FIL"), ("py", files[1], "FIL"), ("py", files[2], "UTS")]
        self.enterContext(patch.object(analysis, "tracked_files", return_value=files))
        self.enterContext(patch.object(analysis.time, "sleep"))
        with patch.object(analysis, "inventory", return_value=rows), patch.object(
                analysis, "latest", side_effect=[self.previous, self.current, self.current]):
            analysis.verify()
        self.assertIn("2 Python files", (self.out / "summary").read_text())
        with patch.object(analysis, "latest", return_value=self.previous), self.assertRaisesRegex(SystemExit, "No new"):
            analysis.verify()
        with patch.object(analysis, "latest", side_effect=[self.current, self.previous]), patch.object(
                analysis, "inventory", return_value=rows), self.assertRaisesRegex(SystemExit, "changed"):
            analysis.verify()
        for wrong in (rows[:-1], rows + rows[:1], rows[:-1] + [("py", files[2], "FIL")]):
            with patch.object(analysis, "latest", return_value=self.current), patch.object(
                    analysis, "inventory", return_value=wrong), self.assertRaisesRegex(SystemExit, "mismatch"):
                analysis.verify()

    def test_verify_command(self):
        script = Path(analysis.__file__).resolve()
        summary = self.out / "summary"
        latest = b'{"analyses":[{"key":"scan","revision":"abc"}]}'
        tree = b'{"paging":{"total":1},"components":[{"language":"java","path":"A.java","qualifier":"FIL"}]}'
        with (
            chdir(self.out),
            patch.dict(os.environ, GITHUB_SHA="abc", GITHUB_STEP_SUMMARY=str(summary)),
            patch("sys.argv", [str(script), "verify"]),
            patch("subprocess.check_output", return_value="A.java\0") as git,
            patch("urllib.request.urlopen", side_effect=[io.BytesIO(b) for b in (latest, tree, latest)]),
        ):
            Path("build/sonar").mkdir(parents=True)
            Path("build/sonar/previous").write_text("old")
            runpy.run_path(str(script), run_name="__main__")
        self.assertEqual(git.call_args.args[0][-1], "abc")
        self.assertIn("analysis scan verified 1 Java files", summary.read_text())
        self.assertIn("at abc.", summary.read_text())

    def test_api(self):
        with patch.object(analysis, "urlopen", return_value=io.BytesIO(b'{"analyses":[{"key":"a"}]}')) as get:
            self.assertEqual(analysis.latest()["key"], "a")
            self.assertIn(analysis.PROJECT, get.call_args.args[0])
        with patch.object(analysis, "urlopen", side_effect=TimeoutError), self.assertRaises(TimeoutError):
            analysis.latest()
