#!/usr/bin/env python3
"""Smoke-test the Fabric jar on Quilt Loader (Quilt has no API for 26.x; it runs Fabric mods).

Builds a throwaway Quilt client from Quilt's official loader profile, Mojang's libraries and
Fabric API, drops in the ChatLink Fabric jar, starts straight in a world (quick play) and runs
tools/smoke.script against the mock bot. Linux: run under xvfb-run.

  python3 tools/quilt_smoke.py 26.3 --loader 0.31.0-beta.6 --fabric-api 0.169.0+26.3 \
      --jar dist/chatlink-fabric-26.3-0.2.0.jar --java /path/to/java25

A world for quick play must exist in build/smoke-world/<mc>/chatlink-smoke (tools/smoke-test.sh
makes one).
"""
import argparse
import hashlib
import json
import os
import shutil
import socket
import subprocess
import sys
import time
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def fetch(url, dest, sha1=None):
    if os.path.exists(dest) and (sha1 is None or hashlib.sha1(open(dest, "rb").read()).hexdigest() == sha1):
        return dest
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    with urllib.request.urlopen(url, timeout=120) as r, open(dest + ".part", "wb") as f:
        shutil.copyfileobj(r, f)
    os.replace(dest + ".part", dest)
    return dest


def allowed(lib):
    """Mojang library rules: no rules means allowed; otherwise the last matching rule decides."""
    rules = lib.get("rules")
    if not rules:
        return True
    ok = False
    for rule in rules:
        os_name = rule.get("os", {}).get("name")
        if os_name is None or os_name == "linux":
            ok = rule["action"] == "allow"
    return ok


def maven_path(name):
    parts = name.split(":")
    group, artifact, version = parts[0], parts[1], parts[2]
    classifier = f"-{parts[3]}" if len(parts) > 3 else ""
    return f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}{classifier}.jar"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("mc")
    ap.add_argument("--loader", required=True)
    ap.add_argument("--fabric-api", required=True)
    ap.add_argument("--jar", required=True)
    ap.add_argument("--java", required=True)
    a = ap.parse_args()

    work = os.path.join(ROOT, "build", "quilt", a.mc)
    libs = os.path.join(ROOT, "build", "quilt", "libraries")
    game = os.path.join(work, "game")
    os.makedirs(game, exist_ok=True)

    manifest = json.load(urllib.request.urlopen("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"))
    entry = next(v for v in manifest["versions"] if v["id"] == a.mc)
    version = json.load(urllib.request.urlopen(entry["url"]))
    profile = json.load(urllib.request.urlopen(f"https://meta.quiltmc.org/v3/versions/loader/{a.mc}/{a.loader}/profile/json"))

    cp = []
    for lib in version["libraries"]:
        if not allowed(lib):
            continue
        art = lib.get("downloads", {}).get("artifact")
        if art:
            cp.append(fetch(art["url"], os.path.join(libs, art["path"]), art.get("sha1")))
    for lib in profile["libraries"]:
        path = maven_path(lib["name"])
        cp.append(fetch(lib["url"].rstrip("/") + "/" + path, os.path.join(libs, path)))
    client = version["downloads"]["client"]
    cp.append(fetch(client["url"], os.path.join(work, f"minecraft-{a.mc}-client.jar"), client["sha1"]))

    mods = os.path.join(game, "mods")
    shutil.rmtree(mods, ignore_errors=True)
    os.makedirs(mods)
    shutil.copy(a.jar, mods)
    fapi = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{a.fabric_api}/fabric-api-{a.fabric_api}.jar"
    shutil.copy(fetch(fapi, os.path.join(libs, "fabric-api", f"fabric-api-{a.fabric_api}.jar")), mods)

    # Same preparation as tools/smoke-test.sh.
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    world_src = os.path.join(ROOT, "build", "smoke-world", a.mc, "chatlink-smoke")
    shutil.rmtree(os.path.join(game, "saves"), ignore_errors=True)
    shutil.copytree(world_src, os.path.join(game, "saves", "chatlink-smoke"))
    shutil.rmtree(os.path.join(game, "config", "chatlink"), ignore_errors=True)
    os.makedirs(os.path.join(game, "config", "chatlink"))
    json.dump({"serverUrl": f"ws://127.0.0.1:{port}/", "reconnectSeconds": 5, "graceJoinSeconds": 0, "harmfulGapSeconds": 0,
               "paidSpacingSeconds": 1, "waitWhileInMenus": False, "refundWaitSeconds": 30},
              open(os.path.join(game, "config", "chatlink", "chatlink.json"), "w"))
    with open(os.path.join(game, "options.txt"), "w") as f:
        f.write("onboardAccessibility:false\ntutorialStep:none\nnarrator:0\npauseOnLostFocus:false\n")

    assets = os.path.expanduser("~/.gradle/caches/fabric-loom/assets")
    log_base = os.path.join(ROOT, "build", "smoke", f"quilt-{a.mc}")
    mock = subprocess.Popen([sys.executable, "-I", os.path.join(ROOT, "tools", "mock_cuebot.py"), "--port", str(port),
                             "--script", os.path.join(ROOT, "tools", "smoke.script"), "--timeout", "600"],
                            stdout=open(log_base + ".mock.log", "w"), stderr=subprocess.STDOUT)
    env = dict(os.environ)
    env.pop("WAYLAND_DISPLAY", None)
    env["XDG_SESSION_TYPE"] = "x11"
    cmd = [a.java, "-Xmx2G", *profile.get("arguments", {}).get("jvm", []), "-cp", os.pathsep.join(cp), profile["mainClass"],
           "--username", "QuiltTest", "--version", a.mc, "--gameDir", game, "--assetsDir", assets,
           "--assetIndex", version["assetIndex"]["id"], "--uuid", "00000000-0000-0000-0000-000000000000",
           "--accessToken", "0", "--userType", "legacy", "--quickPlaySingleplayer", "chatlink-smoke"]
    game_log = open(log_base + ".game.log", "w")
    proc = subprocess.Popen(cmd, cwd=game, env=env, stdout=game_log, stderr=subprocess.STDOUT)

    result = 1
    while True:
        if mock.poll() is not None:
            result = mock.returncode
            break
        if proc.poll() is not None or "Crash report saved" in open(log_base + ".game.log", errors="replace").read():
            print("the game crashed or exited early")
            mock.kill()
            break
        time.sleep(2)
    for _ in range(15):  # the checks can finish before the first frame is drawn
        if "ChatLink status line drawn" in open(log_base + ".game.log", errors="replace").read():
            break
        time.sleep(2)
    proc.terminate()
    try:
        proc.wait(15)
    except subprocess.TimeoutExpired:
        proc.kill()

    log = open(log_base + ".game.log", errors="replace").read()
    for line in open(log_base + ".mock.log", errors="replace"):
        if "** " in line:
            print(line.rstrip())
    for check in ["ChatLink loaded (Fabric)", "ChatLink mixin applied: PlayerAdvancementsMixin",
                  "ChatLink mixin applied: ServerGamePacketListenerImplMixin", "ChatLink status line drawn"]:
        ok = check in log
        print(f"** {check}: {'yes' if ok else 'NO'}")
        if not ok:
            result = 1
    loader_line = next((l for l in log.splitlines() if "Loading" in l and "quilt" in l.lower()), "")
    print("** " + loader_line.strip()[:160])
    print(("QUILT PASS " if result == 0 else "QUILT FAIL ") + a.mc)
    sys.exit(result)


if __name__ == "__main__":
    main()
