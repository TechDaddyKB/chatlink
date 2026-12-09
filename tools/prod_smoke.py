#!/usr/bin/env python3
"""Smoke-test a built ChatLink jar in a real production client: any loader, any Minecraft version.

Builds a throwaway game install from official sources only (Mojang's version files, the loader's
own profile or installer, Fabric API from the Fabric maven), drops in the jar, starts straight in a
world (quick play) and runs tools/smoke.script against the mock bot. Linux: run under xvfb-run.

  python3 tools/prod_smoke.py fabric 1.21.10 --jar dist/chatlink-fabric-1.21.9-1.21.10-0.3.0.jar \
      --fabric-api 0.138.4+1.21.10
  python3 tools/prod_smoke.py quilt 1.21.1 --jar ... --fabric-api ...
  python3 tools/prod_smoke.py neoforge 1.21.1 --jar ... --loader-version 21.1.268
  python3 tools/prod_smoke.py forge 1.20.1 --jar ... --loader-version 47.4.28

The world comes from build/smoke-world/<mc>/chatlink-smoke; if it is missing, a vanilla dedicated
server of that version generates it (its EULA is accepted for that throwaway server).
Exit code 0 = every check passed.
"""
import argparse
import concurrent.futures
import contextlib
import fcntl
import glob
import hashlib
import json
import os
import re
import shutil
import socket
import subprocess
import sys
import time
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROD = os.path.join(ROOT, "build", "prod")
LIBS = os.path.join(PROD, "libraries")
# Vanilla, Fabric and Forge say "Crash report saved"; Quilt "Crashed! The full crash report has been saved".
CRASHED = re.compile(r"(?i)crash report saved|crash report has been saved|Crashed!")
MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"


def opener(url, timeout):
    # Some mavens refuse Python's default user agent.
    return urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "chatlink-smoke-test/1"}), timeout=timeout)


def fetch(url, dest, sha1=None):
    if os.path.exists(dest) and (sha1 is None or hashlib.sha1(open(dest, "rb").read()).hexdigest() == sha1):
        return dest
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    for attempt in range(3):
        try:
            part = f"{dest}.{os.getpid()}.part"  # parallel runs can fetch the same file
            with opener(url, 120) as r, open(part, "wb") as f:
                shutil.copyfileobj(r, f)
            os.replace(part, dest)
            return dest
        except Exception:
            if attempt == 2:
                raise
            time.sleep(2)


@contextlib.contextmanager
def locked(name):
    """Serialises world generation and loader installs between parallel runs."""
    os.makedirs(os.path.join(PROD, "locks"), exist_ok=True)
    with open(os.path.join(PROD, "locks", name), "w") as f:
        fcntl.flock(f, fcntl.LOCK_EX)
        yield


def get_json(url, dest=None):
    if dest:
        fetch(url, dest)
        return json.load(open(dest))
    with opener(url, 60) as r:
        return json.load(r)


def allowed(rules):
    """Mojang rule lists: no rules = allowed; otherwise the last matching rule decides (Linux, no features)."""
    if not rules:
        return True
    ok = False
    for rule in rules:
        if rule.get("features"):
            continue
        name = rule.get("os", {}).get("name")
        if name is None or name == "linux":
            ok = rule["action"] == "allow"
    return ok


def maven_path(name):
    parts = name.split(":")
    group, artifact, version = parts[0], parts[1], parts[2]
    ext = "jar"
    if "@" in version:
        version, ext = version.split("@")
    classifier = ""
    if len(parts) > 3:
        classifier = "-" + parts[3]
        if "@" in classifier:
            classifier, ext = classifier.split("@")
    return f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}{classifier}.{ext}"


def lib_key(name):
    p = name.split(":")
    return ":".join([p[0], p[1]] + p[3:])  # group:artifact[:classifier]


def vanilla(mc):
    manifest = get_json(MANIFEST)
    entry = next(v for v in manifest["versions"] if v["id"] == mc)
    return get_json(entry["url"], os.path.join(PROD, "versions", mc, mc + ".json"))


def assets(version):
    index_info = version["assetIndex"]
    base = os.path.join(PROD, "assets")
    index = get_json(index_info["url"], os.path.join(base, "indexes", index_info["id"] + ".json"))
    jobs = []
    for obj in index["objects"].values():
        h = obj["hash"]
        dest = os.path.join(base, "objects", h[:2], h)
        if not os.path.exists(dest):
            jobs.append((f"https://resources.download.minecraft.net/{h[:2]}/{h}", dest, h))
    if jobs:
        print(f"downloading {len(jobs)} assets...")
        with concurrent.futures.ThreadPoolExecutor(16) as ex:
            list(ex.map(lambda j: fetch(*j), jobs))
    return base


def libraries(version, cp, seen):
    for lib in version.get("libraries", []):
        if not allowed(lib.get("rules")):
            continue
        name = lib["name"]
        key = lib_key(name)
        if key in seen:
            continue
        art = lib.get("downloads", {}).get("artifact")
        if art:
            path = os.path.join(LIBS, art["path"])
            if art.get("url"):
                fetch(art["url"], path, art.get("sha1"))
        elif "downloads" in lib:
            continue  # natives-only entry of old formats
        else:
            path = os.path.join(LIBS, maven_path(name))
            fetch(lib.get("url", "https://libraries.minecraft.net/").rstrip("/") + "/" + maven_path(name), path)
        if os.path.exists(path):
            seen.add(key)
            cp.append(path)


def child_profile(loader, mc, loader_version, java):
    """The loader's version file (it inherits from the vanilla one)."""
    if loader == "fabric":
        return get_json(f"https://meta.fabricmc.net/v2/versions/loader/{mc}/{loader_version}/profile/json")
    if loader == "quilt":
        return get_json(f"https://meta.quiltmc.org/v3/versions/loader/{mc}/{loader_version}/profile/json")
    if loader == "neoforge":
        url = f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{loader_version}/neoforge-{loader_version}-installer.jar"
        vid = f"neoforge-{loader_version}"
    else:
        url = f"https://maven.minecraftforge.net/net/minecraftforge/forge/{mc}-{loader_version}/forge-{mc}-{loader_version}-installer.jar"
        vid = f"{mc}-forge-{loader_version}"
    vjson = os.path.join(PROD, "versions", vid, vid + ".json")
    with locked("install-" + vid):
        install(url, vid, vjson, loader, java)
    if not os.path.exists(vjson):  # some Forge installers name it 1.20.3-forge49.0.2
        hits = glob.glob(os.path.join(PROD, "versions", f"*{loader_version}*", f"*{loader_version}*.json"))
        if hits:
            vjson = hits[0]
    return json.load(open(vjson))


def install(url, vid, vjson, loader, java):
    lv = vid.replace("neoforge-", "").split("forge-")[-1]  # the loader version part of the id
    if not os.path.exists(vjson) and not glob.glob(os.path.join(PROD, "versions", f"*{lv}*", "*.json")):
        installer = fetch(url, os.path.join(PROD, "installers", os.path.basename(url)))
        profiles = os.path.join(PROD, "launcher_profiles.json")
        if not os.path.exists(profiles):
            json.dump({"profiles": {}}, open(profiles, "w"))
        print(f"running the {loader} installer...")
        subprocess.run([java, "-jar", installer, "--installClient", PROD], cwd=os.path.join(PROD, "installers"),
                       stdout=open(os.path.join(PROD, "installers", vid + ".log"), "w"), stderr=subprocess.STDOUT, check=True)


def make_world(mc, java, version):
    """A fresh world of this version's format, generated by its vanilla dedicated server."""
    with locked("world-" + mc):
        return make_world_locked(mc, java, version)


def make_world_locked(mc, java, version):
    template = os.path.join(ROOT, "build", "smoke-world", mc, "chatlink-smoke")
    if os.path.isdir(template):
        return template
    server_dir = os.path.join(PROD, "servers", mc)
    shutil.rmtree(server_dir, ignore_errors=True)
    os.makedirs(server_dir)
    jar = fetch(version["downloads"]["server"]["url"], os.path.join(PROD, "servers", f"server-{mc}.jar"),
                version["downloads"]["server"]["sha1"])
    with open(os.path.join(server_dir, "eula.txt"), "w") as f:
        f.write("eula=true\n")  # throwaway test server; the user agreed to accept the EULA for these
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    with open(os.path.join(server_dir, "server.properties"), "w") as f:
        # Superflat: a safe spawn every time (a normal world can drop the test player into lava).
        f.write(f"level-name=chatlink-smoke\nserver-port={port}\nonline-mode=false\nspawn-protection=0\n"
                "level-type=minecraft\\:flat\ngenerate-structures=false\n")
    print(f"generating a {mc} world with the dedicated server...")
    p = subprocess.Popen([java, "-Xmx2G", "-jar", jar, "--nogui"], cwd=server_dir, stdin=subprocess.PIPE,
                         stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    for line in p.stdout:
        if re.search(r"Done \(", line):
            # No natural mob spawning (superflat slimes would kill the test player); commands still
            # spawn mobs. The rule was renamed in 1.21.11; the unknown spelling is just an error.
            p.stdin.write("gamerule doMobSpawning false\ngamerule spawn_mobs false\nstop\n")
            p.stdin.flush()
    p.wait(120)
    os.makedirs(os.path.dirname(template), exist_ok=True)
    shutil.copytree(os.path.join(server_dir, "chatlink-smoke"), template)
    return template


def substitute(arg, values):
    return re.sub(r"\$\{(\w+)\}", lambda m: values.get(m.group(1), m.group(0)), arg)


def string_args(args):
    out = []
    for a in args:
        if isinstance(a, str):
            out.append(a)
        elif allowed(a.get("rules")):
            v = a["value"]
            out.extend(v if isinstance(v, list) else [v])
    return out


def find_java(major):
    for pattern in [f"/usr/lib/jvm/java-{major}-openjdk/bin/java", os.path.expanduser(f"~/.gradle/jdks/*-{major}-*/bin/java"),
                    os.path.expanduser(f"~/.gradle/jdks/*{major}*/bin/java")]:
        hits = sorted(glob.glob(pattern))
        if hits:
            return hits[0]
    return None


def java_for(mc):
    need = 25 if re.match(r"^2\d\.", mc) else 21 if [int(x) for x in mc.split(".")] >= [1, 20, 5] else 17
    for major in ([need] if need == 25 else [need, 21]):
        j = find_java(major)
        if j:
            return j
    sys.exit(f"no Java {need} found (build once with Gradle to download it)")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("loader", choices=["fabric", "quilt", "neoforge", "forge"])
    ap.add_argument("mc")
    ap.add_argument("--jar", required=True)
    ap.add_argument("--loader-version")
    ap.add_argument("--fabric-api")
    ap.add_argument("--java")
    ap.add_argument("--script", default=os.path.join(ROOT, "tools", "smoke.script"), help="mock bot script to run")
    a = ap.parse_args()
    java = a.java or java_for(a.mc)
    loader_version = a.loader_version
    if not loader_version and a.loader == "fabric":
        loader_version = re.search(r"^fabric_loader_version=(.+)$", open(os.path.join(ROOT, "gradle.properties")).read(), re.M).group(1)
    if not loader_version and a.loader == "quilt":
        # Quilt's list is not in release order: take the newest, preferring stable builds.
        found = [x["loader"]["version"] for x in get_json(f"https://meta.quiltmc.org/v3/versions/loader/{a.mc}")]
        rank = lambda v: ("-" not in v, [int(n) for n in re.findall(r"\d+", v)])
        loader_version = max(found, key=rank)
    if not loader_version:
        sys.exit("--loader-version is required for " + a.loader)

    version = vanilla(a.mc)
    child = child_profile(a.loader, a.mc, loader_version, java)
    cp, seen = [], set()
    libraries(child, cp, seen)
    libraries(version, cp, seen)
    client = version["downloads"]["client"]
    client_jar = fetch(client["url"], os.path.join(PROD, "versions", a.mc, a.mc + ".jar"), client["sha1"])
    # Forge and NeoForge bring their own patched game from the installer; the plain jar would
    # load as a second copy of Minecraft.
    if a.loader in ("fabric", "quilt"):
        cp.append(client_jar)
    with locked("assets"):
        asset_dir = assets(version)
    world = make_world(a.mc, java, version)

    tag = f"{a.loader}-{a.mc}"
    game = os.path.join(PROD, "games", tag)
    shutil.rmtree(game, ignore_errors=True)
    mods = os.path.join(game, "mods")
    os.makedirs(mods)
    shutil.copy(a.jar, mods)
    if a.loader in ("fabric", "quilt"):
        if not a.fabric_api:
            sys.exit("--fabric-api is required for " + a.loader)
        url = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{a.fabric_api}/fabric-api-{a.fabric_api}.jar"
        shutil.copy(fetch(url, os.path.join(PROD, "fabric-api", f"fabric-api-{a.fabric_api}.jar")), mods)

    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        port = s.getsockname()[1]
    shutil.copytree(world, os.path.join(game, "saves", "chatlink-smoke"))
    os.makedirs(os.path.join(game, "config", "chatlink"))
    json.dump({"serverUrl": f"ws://127.0.0.1:{port}/", "reconnectSeconds": 5, "graceJoinSeconds": 0, "harmfulGapSeconds": 0,
               "paidSpacingSeconds": 1, "waitWhileInMenus": False, "refundWaitSeconds": 30},
              open(os.path.join(game, "config", "chatlink", "chatlink.json"), "w"))
    with open(os.path.join(game, "options.txt"), "w") as f:
        f.write("onboardAccessibility:false\ntutorialStep:none\nnarrator:0\npauseOnLostFocus:false\nsoundCategory_master:0.0\n")

    natives = os.path.join(game, "natives")
    os.makedirs(natives)
    values = {"library_directory": LIBS, "classpath_separator": os.pathsep, "version_name": child.get("id", a.mc),
              "natives_directory": natives, "launcher_name": "chatlink-smoke", "launcher_version": "1",
              "classpath": os.pathsep.join(cp), "game_directory": game}
    jvm = [substitute(x, values) for x in string_args(child.get("arguments", {}).get("jvm", []))]
    if a.loader in ("forge", "neoforge") and not any(x.startswith("-DlibraryDirectory") for x in jvm):
        jvm.append(f"-DlibraryDirectory={LIBS}")  # older Forge profiles leave it to the launcher
    extra_game = [substitute(x, values) for x in string_args(child.get("arguments", {}).get("game", []))]
    cmd = [java, "-Xmx3G", f"-Djava.library.path={natives}", *jvm, "-cp", os.pathsep.join(cp), child["mainClass"],
           "--username", "SmokeTest", "--version", child.get("id", a.mc), "--gameDir", game, "--assetsDir", asset_dir,
           "--assetIndex", version["assetIndex"]["id"], "--uuid", "00000000-0000-0000-0000-000000000000",
           "--accessToken", "0", "--userType", "legacy", "--versionType", "release", *extra_game]
    if a.loader == "forge":
        # Forge opens a quick-play world before starting its event bus; ChatLink's test hook opens
        # it from the title screen instead, after loading has finished.
        cmd.insert(cmd.index(child["mainClass"]), "-Dchatlink.test.openWorld=chatlink-smoke")
    else:
        cmd += ["--quickPlaySingleplayer", "chatlink-smoke"]

    log_base = os.path.join(ROOT, "build", "smoke", f"prod-{tag}")
    os.makedirs(os.path.dirname(log_base), exist_ok=True)
    mock = subprocess.Popen([sys.executable, "-I", os.path.join(ROOT, "tools", "mock_cuebot.py"), "--port", str(port),
                             "--script", a.script, "--timeout", "600"],
                            stdout=open(log_base + ".mock.log", "w"), stderr=subprocess.STDOUT)
    env = dict(os.environ)
    env.pop("WAYLAND_DISPLAY", None)
    env["XDG_SESSION_TYPE"] = "x11"
    env["ALSOFT_DRIVERS"] = "null"  # no sound from test games (OpenAL's silent output)
    proc = subprocess.Popen(cmd, cwd=game, env=env, stdout=open(log_base + ".game.log", "w"), stderr=subprocess.STDOUT)

    def log():
        return open(log_base + ".game.log", errors="replace").read()

    result = 1
    while True:
        if mock.poll() is not None:
            result = mock.returncode
            break
        if proc.poll() is not None or CRASHED.search(log()):
            print("the game crashed or exited early")
            mock.kill()
            break
        time.sleep(2)
    for _ in range(15):  # the checks can finish before the first frame is drawn
        if "ChatLink status line drawn" in log():
            break
        time.sleep(2)
    proc.terminate()
    try:
        proc.wait(15)
    except subprocess.TimeoutExpired:
        proc.kill()

    text = log()
    for line in open(log_base + ".mock.log", errors="replace"):
        if "** " in line:
            print(line.rstrip())
    name = {"fabric": "Fabric", "quilt": "Fabric", "neoforge": "NeoForge", "forge": "Forge"}[a.loader]
    checks = [f"ChatLink loaded ({name})", "ChatLink status line drawn"]
    # Forge before 1.20.6 (SRG names) ships no mixins; it uses Forge events instead.
    if not (a.loader == "forge" and [int(x) for x in a.mc.split(".")] < [1, 20, 6]):
        checks += ["ChatLink mixin applied: PlayerAdvancementsMixin", "ChatLink mixin applied: ServerGamePacketListenerImplMixin"]
    for check in checks:
        ok = check in text
        print(f"** {check}: {'yes' if ok else 'NO'}")
        if not ok:
            result = 1
    print(("PROD PASS " if result == 0 else "PROD FAIL ") + f"{a.loader} {a.mc} {os.path.basename(a.jar)} (logs: {log_base}.*)")
    sys.exit(result)


if __name__ == "__main__":
    main()
