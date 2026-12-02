"""Build a plain UTF-8 classpath file from a local Forge/Minecraft installation."""
import argparse
import json
import platform
import re
import shutil
import zipfile
from pathlib import Path

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("side", choices=["server", "client"])
parser.add_argument("--forge", required=True, type=Path)
parser.add_argument("--libraries", required=True, type=Path)
parser.add_argument("--game", required=True, type=Path)
parser.add_argument("--vanilla-json", type=Path, help="Mojang 1.12.2 version JSON for the client")
parser.add_argument("--out", required=True, type=Path)
args = parser.parse_args()
out = args.out.resolve()
out.mkdir(exist_ok=True, parents=True)
(out / "mods").mkdir(exist_ok=True)
libs = args.libraries.resolve()
paths = [args.forge.resolve()]
with zipfile.ZipFile(paths[0]) as archive:
    manifest = archive.read("META-INF/MANIFEST.MF").decode().replace("\r\n", "\n").replace("\n ", "")
    entries = next(line[12:] for line in manifest.splitlines() if line.startswith("Class-Path: ")).split()
    paths.extend(libs / entry.removeprefix("libraries/") for entry in entries if entry.startswith("libraries/"))

if args.side == "client":
    if not args.vanilla_json:
        parser.error("--vanilla-json is required for the client")
    os_name = {"Windows": "windows", "Linux": "linux", "Darwin": "osx"}[platform.system()]
    natives = out / "natives"
    natives.mkdir(exist_ok=True)
    forge_artifacts = {path.parent.parent for path in paths[1:]}
    for library in json.loads(args.vanilla_json.read_text(encoding="utf-8"))["libraries"]:
        allowed = "rules" not in library
        for rule in library.get("rules", []):
            os_rule = rule.get("os", {})
            if os_rule.get("name", os_name) == os_name and re.search(os_rule.get("version", ""), platform.version()):
                allowed = rule["action"] == "allow"
        if not allowed:
            continue
        downloads = library["downloads"]
        if "artifact" in downloads and "natives" not in library:
            path = libs / downloads["artifact"]["path"]
            if path.parent.parent not in forge_artifacts:
                paths.append(path)
        classifier = library.get("natives", {}).get(os_name)
        if classifier:
            native_jar = libs / downloads["classifiers"][classifier.replace("${arch}", "64")]["path"]
            with zipfile.ZipFile(native_jar) as archive:
                for name in archive.namelist():
                    if name.lower().endswith((".dll", ".so", ".dylib", ".jnilib")):
                        with archive.open(name) as src, (natives / Path(name).name).open("wb") as dst:
                            shutil.copyfileobj(src, dst)

paths.append(args.game.resolve())
for path in paths:
    if not path.is_file():
        raise FileNotFoundError(path)
(out / "classpath.txt").write_text("\n".join(map(str, dict.fromkeys(paths))) + "\n", encoding="utf-8")
print(f"{args.side}: {len(paths)} classpath entries in {out}")
