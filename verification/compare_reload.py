"""Measure three resource reloads per setting on a prepared, plain Forge client."""
import argparse
import io
import json
import pathlib
import subprocess
import zipfile

p = argparse.ArgumentParser(description=__doc__)
for argument in ("jdk", "bridge", "client", "assets", "output"):
    p.add_argument(argument, type=pathlib.Path)
p.add_argument("--heap", default="1g")
p.add_argument("--hd", action="store_true", help="Use 192 nearest-neighbor 256x256 textures (requires Pillow)")
a = p.parse_args()
jdk, bridge, client, assets, out = (v.resolve() for v in (a.jdk, a.bridge, a.client, a.assets, a.output))
out.mkdir(parents=True, exist_ok=True)
classes = out / "classes"
classes.mkdir(exist_ok=True)
subprocess.run([jdk / "bin/javac", "-d", classes, pathlib.Path(__file__).with_name("ReloadProbe.java")], check=True)
manifest = out / "probe.mf"
manifest.write_text("Premain-Class: emberbridge.verification.ReloadProbe\n", encoding="ascii")
probe = out / "reload-probe.jar"
subprocess.run([jdk / "bin/jar", "cfm", probe, manifest, "-C", classes, "."], check=True)


def make_pack(game):
    from PIL import Image
    pack = game / "resourcepacks/bench"
    pack.mkdir(parents=True, exist_ok=True)
    (pack / "pack.mcmeta").write_text(json.dumps({"pack": {"pack_format": 3, "description": "Atlas benchmark"}}))
    jars = (client / "classpath.txt").read_text(encoding="utf-8").splitlines()
    with zipfile.ZipFile(client / jars[-1]) as archive:
        names = set(archive.namelist())
        count = 0
        for name in sorted(names):
            if not name.startswith(("assets/minecraft/textures/blocks/", "assets/minecraft/textures/items/")):
                continue
            if not name.endswith(".png") or name + ".mcmeta" in names:
                continue
            with Image.open(io.BytesIO(archive.read(name))) as image:
                if image.size != (16, 16):
                    continue
                dest = pack / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                image.resize((256, 256), Image.Resampling.NEAREST).save(dest)
            count += 1
            if count == 192:
                break


for enabled in ("false", "true"):
    game = out / enabled
    game.mkdir(exist_ok=True)
    if a.hd:
        make_pack(game)
    packs = ["bench"] if a.hd else []
    (game / "options.txt").write_text(f"resourcePacks:{json.dumps(packs)}\nmipmapLevels:2\nsoundCategory_master:0.0\n")
    cmd = [jdk / "bin/java", "-Xms" + a.heap, "-Xmx" + a.heap, "-XX:+UseCompactObjectHeaders",
           f"-javaagent:{probe}", f"-Demberbridge.batchResources={enabled}", f"-Djava.library.path={client / 'natives'}",
           "-jar", bridge, "client", client / "classpath.txt", "--gameDir", game, "--assetsDir", assets,
           "--assetIndex", "1.12", "--version", "1.12.2", "--username", "EmberTester", "--uuid",
           "00000000000030008000000000000007", "--accessToken", "0", "--userType", "legacy", "--width", "700", "--height", "450"]
    log = game / "console.log"
    with log.open("wb") as stream:
        subprocess.run(cmd, cwd=game, stdout=stream, stderr=subprocess.STDOUT, timeout=240, check=True)
    rows = [s for s in log.read_text(errors="replace").splitlines() if "RELOAD peak=" in s]
    if len(rows) != 3:
        raise RuntimeError(f"Incomplete reloads. See {log}")
    print(enabled, *rows, sep="\n")
