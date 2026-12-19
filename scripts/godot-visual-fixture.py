#!/usr/bin/env python3
"""Exercise the shipped visual probe on desktop; this is not an Android device test."""
from pathlib import Path
from tempfile import TemporaryDirectory
import argparse
import json
import os
import subprocess

parser = argparse.ArgumentParser()
parser.add_argument("--parse-only", action="store_true")
parser.add_argument("--through-pack", action="store_true")
options = parser.parse_args()
probe = Path(__file__).resolve().parents[1] / "app/src/main/assets/godot/orqen_visual_probe.gd"
nonce = "633f8e32-2e2d-4a42-bad9-65470ccda013"
config = """config_version=5
[application]
run/main_scene="res://main.tscn"
[autoload]
OrqenVisualProbeV1="*res://__orqen_visual_probe.gd"
[display]
window/size/viewport_width=480
window/size/viewport_height=320
[rendering]
renderer/rendering_method="gl_compatibility"
"""
background = """[node name="Color" type="ColorRect" parent="."]
offset_right = 480.0
offset_bottom = 320.0
mouse_filter = 2
color = Color({color}, 1)
"""
menu = """
[node name="Start" type="Button" parent="."]
offset_left = 70.0
offset_top = 90.0
offset_right = 230.0
offset_bottom = 145.0
text = "Start Game"
"""
script = """extends Control
func _ready() -> void:
    $Start.pressed.connect(func(): get_tree().change_scene_to_file("res://next.tscn"))
"""
def launch(args, root, environment=None):
    cmd = [os.getenv("GODOT_BIN", "godot4"), "--path", str(root), *args]
    result = subprocess.run(cmd, capture_output=True, text=True, env=environment, timeout=18)
    if result.returncode or "SCRIPT ERROR:" in result.stderr or "Parse Error" in result.stderr:
        raise RuntimeError(result.stdout + result.stderr)

for with_start in (True, False):
    with TemporaryDirectory(prefix="orqen-visual-fixture-") as td:
        root = Path(td)
        evidence = root / "evidence"
        evidence.mkdir()
        (root / "project.godot").write_text(config)
        (root / "__orqen_visual_probe.gd").write_text(
            probe.read_text().replace("@ORQEN_OUTPUT@", json.dumps(str(evidence))).replace("@ORQEN_NONCE@", json.dumps(nonce))
        )
        header = '[gd_scene format=3]\n'
        node = '[node name="Main" type="Control"]\n'
        if with_start:
            (root / "menu.gd").write_text(script)
            (root / "main.tscn").write_text(header + '[ext_resource type="Script" path="res://menu.gd" id="1"]\n' + node +
                'script = ExtResource("1")\n' + background.format(color="0.2, 0.65, 0.8") + menu)
        else:
            (root / "main.tscn").write_text(header + node + background.format(color="0, 0, 0"))
        (root / "next.tscn").write_text(header + node + background.format(color="0.2, 0.85, 0.45"))
        environment = {**os.environ, "XDG_CACHE_HOME": str(root / "cache"), "XDG_DATA_HOME": str(root / "data")}
        launch(["--headless", "--check-only", "--script", "res://__orqen_visual_probe.gd"], root, environment)
        if options.parse_only:
            continue
        if options.through_pack:
            (root / "export_presets.cfg").write_text("""[preset.0]
name="Orqen Local Preview"
platform="Android"
runnable=true
export_filter="all_resources"

[preset.0.options]
architectures/arm64-v8a=true
gradle_build/use_gradle_build=false
""")
            launch(["--headless", "--editor", "--import"], root, environment)
            pack = evidence / "fixture.pck"
            launch(["--headless", "--export-pack", "Orqen Local Preview", str(pack)], root, environment)
            assert pack.is_file()
            launch(["--rendering-method", "gl_compatibility", "--main-pack", str(pack)], evidence, environment)
        else:
            launch(["--rendering-method", "gl_compatibility"], root, environment)
        report = json.loads((evidence / "visual-report.json").read_text())
        assert (evidence / "visual.done").read_text() == nonce and report["nonce"] == nonce, report
        assert (evidence / "visual-before.png").read_bytes().startswith(b"\x89PNG"), report
        if with_start:
            assert report["button"] == "responded" and report["scene_changed"], report
            assert not report["before"]["dark"] and not report["after"]["dark"], report
            assert (evidence / "visual-after.png").read_bytes().startswith(b"\x89PNG"), report
            assert (evidence / "visual-after.png").read_bytes() != (evidence / "visual-before.png").read_bytes(), report
        else:
            assert report["button"] == "not_found" and not report["scene_changed"] and report["before"]["dark"], report
            assert not (evidence / "visual-after.png").exists(), report
        print("Rendered fixture:", report)
if options.parse_only:
    print("The embedded GDScript parsed. No renderer was asserted in parse-only mode.")
