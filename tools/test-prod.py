#!/usr/bin/env python3
"""Runs tools/prod_smoke.py for every jar in dist/ on every Minecraft version its range covers.

  tools/build-all.sh && python3 tools/test-prod.py               # everything
  python3 tools/test-prod.py 1.21.9 1.21.10 --loaders fabric quilt  # versions first, then loaders
  python3 tools/test-prod.py --parallel 2

Loader versions come from versions/<mc>.properties (fabric_api_version, neoforge_version,
forge_version); Quilt uses its newest loader for that Minecraft version, when Quilt has one.
Needs xvfb-run. Writes build/smoke/prod-summary.txt; exit code 0 = everything passed.
"""
import argparse
import concurrent.futures
import json
import os
import re
import subprocess
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAR = re.compile(r"^chatlink-(fabric|neoforge|forge)-([0-9.]+?)(?:-([0-9.]+))?-(\d+\.\d+\.\d+(?:-beta)?)\.jar$")


def key(v):
    return [int(x) for x in v.split(".")]


def props(mc):
    out = {}
    for line in open(os.path.join(ROOT, "versions", mc + ".properties")):
        if "=" in line and not line.startswith("#"):
            k, v = line.strip().split("=", 1)
            out[k] = v
    return out


def quilt_supports(mc):
    try:
        with urllib.request.urlopen(f"https://meta.quiltmc.org/v3/versions/loader/{mc}", timeout=30) as r:
            return bool(json.load(r))
    except Exception:
        return False


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--loaders", nargs="+", default=["fabric", "quilt", "neoforge", "forge"])
    ap.add_argument("--parallel", type=int, default=3)
    ap.add_argument("versions", nargs="*")
    a = ap.parse_args()
    versions = a.versions or sorted((f[:-11] for f in os.listdir(os.path.join(ROOT, "versions")) if f.endswith(".properties")), key=key)

    jars = []
    for f in sorted(os.listdir(os.path.join(ROOT, "dist"))):
        m = JAR.match(f)
        if m:
            jars.append((m.group(1), m.group(2), m.group(3) or m.group(2), os.path.join(ROOT, "dist", f)))

    jobs = []
    for mc in versions:
        p = props(mc)
        for loader in a.loaders:
            built_by = "fabric" if loader == "quilt" else loader
            match = [j for j in jars if j[0] == built_by and key(j[1]) <= key(mc) <= key(j[2])]
            if not match:
                continue
            args = [sys.executable, os.path.join(ROOT, "tools", "prod_smoke.py"), loader, mc, "--jar", match[0][3]]
            if loader in ("fabric", "quilt"):
                if loader == "quilt" and not quilt_supports(mc):
                    continue
                args += ["--fabric-api", p["fabric_api_version"]]
            elif loader == "neoforge":
                if "neoforge_version" not in p:
                    continue
                args += ["--loader-version", p["neoforge_version"]]
            else:
                if "forge_version" not in p:
                    continue
                args += ["--loader-version", p["forge_version"]]
            jobs.append((loader, mc, os.path.basename(match[0][3]), args))

    os.makedirs(os.path.join(ROOT, "build", "smoke"), exist_ok=True)
    summary = os.path.join(ROOT, "build", "smoke", "prod-summary.txt")

    def run(job):
        loader, mc, jar, args = job
        out = os.path.join(ROOT, "build", "smoke", f"prod-{loader}-{mc}.out")
        # A display number of its own: with -a, parallel runs can pick the same one and close it on each other.
        cmd = ["xvfb-run", "-n", str(100 + jobs.index(job)), "-s", "-screen 0 1280x720x24", *args]
        try:
            subprocess.run(cmd, stdout=open(out, "w"), stderr=subprocess.STDOUT, timeout=1500)
        except subprocess.TimeoutExpired:
            pass
        # xvfb-run's own cleanup can fail after a passing run, so read the verdict, not the exit code.
        ok = "PROD PASS" in open(out, errors="replace").read()
        why = ""
        if not ok:
            lines = [l.strip() for l in open(out, errors="replace") if "NO" in l or "crashed" in l or "TIMEOUT" in l or "Error" in l]
            why = " (" + "; ".join(lines[:2]) + ")"
        line = f"{'PASS' if ok else 'FAIL'} {loader} {mc} {jar}{why}"
        print(line, flush=True)
        return line

    with concurrent.futures.ThreadPoolExecutor(a.parallel) as ex:
        results = list(ex.map(run, jobs))
    open(summary, "w").write("\n".join(sorted(results)) + "\n")
    print(f"\n{sum(r.startswith('PASS') for r in results)}/{len(results)} passed; summary in {summary}")
    sys.exit(0 if all(r.startswith("PASS") for r in results) else 1)


if __name__ == "__main__":
    main()
