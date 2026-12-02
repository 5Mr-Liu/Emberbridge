"""Compare the two decoder outputs, including entry order and duplicate names."""
import argparse
import hashlib
import lzma
import os
from pathlib import Path
import subprocess
import zipfile

p = argparse.ArgumentParser(description=__doc__)
for arg in ("forge", "emberbridge", "jdk8", "jdk25", "output"):
    p.add_argument(arg, type=Path)
a = p.parse_args()
out = a.output.resolve()
out.mkdir(parents=True, exist_ok=True)
packed = out / "binpatches.pack"
with zipfile.ZipFile(a.forge) as z:
    packed.write_bytes(lzma.decompress(z.read("binpatches.pack.lzma")))
subprocess.run([a.jdk8 / "bin/javac", "-d", out, Path(__file__).with_name("Unpack.java")], check=True)
results = []
for name, jdk in (("jdk8", a.jdk8), ("jdk25", a.jdk25)):
    jar = out / (name + ".jar")
    subprocess.run([jdk / "bin/java", "-cp", str(out) + os.pathsep + str(a.emberbridge.resolve()),
                    "Unpack", name, packed, jar], check=True)
    with zipfile.ZipFile(jar) as z:
        lines = [f"{info.filename}\t{info.file_size}\t{hashlib.sha256(z.read(info)).hexdigest()}\n"
                 for info in z.infolist()]
    results.append(lines)
    (out / (name + ".tsv")).write_bytes("".join(lines).encode())
if results[0] != results[1]:
    raise SystemExit("Pack200 entry manifests differ")
print(f"PASS {len(results[0])} entries; manifest SHA-256 "
      + hashlib.sha256("".join(results[0]).encode()).hexdigest())
