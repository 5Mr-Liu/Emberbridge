"""Compare live Forge heaps using copies of a stopped dedicated-server instance."""
import argparse
import pathlib
import shutil
import subprocess
import tempfile

parser = argparse.ArgumentParser(description=__doc__)
for arg in ("jdk", "bridge", "instance", "output"):
    parser.add_argument(arg, type=pathlib.Path)
parser.add_argument("--pairs", type=int, default=3)
parser.add_argument("--feature", choices=("lazyLight", "sharedStates"), default="lazyLight")
args = parser.parse_args()
jdk, bridge, instance, output = (p.resolve() for p in (args.jdk, args.bridge, args.instance, args.output))
output.mkdir(parents=True, exist_ok=True)
classpath = [(instance / line.strip()).resolve() for line in
             (instance / "classpath.txt").read_text(encoding="utf-8").splitlines() if line.strip()]


def measure(tag, enabled):
    with tempfile.TemporaryDirectory() as temp:
        game = pathlib.Path(temp) / "game"
        shutil.copytree(instance, game, ignore=shutil.ignore_patterns("logs", "crash-reports"))
        (game / "classpath.txt").write_text("\n".join(map(str, classpath)), encoding="utf-8")
        with (game / "server.properties").open("ab") as props:
            props.write(b"\nserver-ip=127.0.0.1\nserver-port=0\n")
        command = [jdk / "bin/java", "-Xms512m", "-Xmx1536m", "-XX:+UseCompactObjectHeaders",
                   f"-Demberbridge.{args.feature}={str(enabled).lower()}", "-jar", bridge, "server"]
        with (output / f"{tag}.log").open("w", encoding="utf-8") as log, subprocess.Popen(
            command, cwd=game, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            text=True, errors="replace",
        ) as process:
            histogram = None
            applied = False
            try:
                for line in process.stdout:
                    log.write(line)
                    if "[EmberBridge] lazy light arrays enabled" in line:
                        applied = True
                    if "Done (" in line and "For help" in line:
                        histogram = subprocess.check_output(
                            [jdk / "bin/jcmd", str(process.pid), "GC.class_histogram"], text=True)
                        (output / f"{tag}.histogram.txt").write_text(histogram, encoding="utf-8")
                        process.stdin.write("save-all flush\nstop\n")
                        process.stdin.flush()
                if histogram is not None and args.feature == "sharedStates":
                    applied = "com.google.common.collect.EmberStateTable" in histogram
                if process.wait() or histogram is None or applied != enabled:
                    raise RuntimeError(f"Benchmark failed. See {tag}.log")
            finally:
                if process.poll() is None:
                    process.kill()
        total = next(line for line in histogram.splitlines() if line.startswith("Total"))
        print(f"{tag}  live heap = {int(total.split()[2]) / 1024**2:.2f} MiB", flush=True)


for pair in range(1, args.pairs + 1):
    for enabled in ((False, True) if pair % 2 else (True, False)):
        measure(f"pair-{pair}-{'on' if enabled else 'off'}", enabled)
