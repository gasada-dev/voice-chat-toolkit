"""Build the three Fabric jars using Python 3 and a JDK 25 on PATH."""
import hashlib
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import urllib.request
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parent
CACHE = Path(os.environ.get("VOICEHELPER_CACHE", ROOT / "build" / "cache")).resolve()
CACHE.mkdir(parents=True, exist_ok=True)
FABRIC = "https://maven.fabricmc.net/"
MOD_VERSION = "1.2.0"
VERSIONS = {
    "1.21.1": ("lZkOuATd", "voicechat-fabric-1.21.1-2.5.20.jar"),
    "26.2": ("XOyGNG2m", "voicechat-fabric-2.6.18+26.2.jar"),
    "26.3": ("3fRw6NfP", "voicechat-fabric-2.6.23+26.3.jar"),
}

def fetch(url, name, sha1=None):
    target = CACHE / name
    if not target.exists() or (sha1 and hashlib.sha1(target.read_bytes()).hexdigest() != sha1):
        temp = target.with_suffix(target.suffix + ".download")
        with urllib.request.urlopen(url, timeout=90) as response, temp.open("wb") as out:
            shutil.copyfileobj(response, out)
        if sha1 and hashlib.sha1(temp.read_bytes()).hexdigest() != sha1:
            raise RuntimeError(f"Checksum mismatch: {url}")
        temp.replace(target)
    return target

def run(*args):
    subprocess.run(list(map(str, args)), check=True)

def remap(remapper, source, target, mapping, before, after, *classpath):
    # Write to a directory so Tiny Remapper does not need a writable ZIP filesystem.
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        output = Path(temp) / "classes"
        run("java", "-Xmx2G", "-jar", remapper, source, output, mapping, before, after, *classpath, "--ignoreConflicts")
        archive = Path(temp) / "remapped.jar"
        with ZipFile(archive, "w", ZIP_DEFLATED) as z:
            for entry in output.rglob("*"):
                if entry.is_file():
                    z.write(entry, entry.relative_to(output))
        archive.replace(target)

def legacy_names(meta, client, voice):
    tool = fetch(FABRIC + "net/fabricmc/tiny-remapper/0.14.0/tiny-remapper-0.14.0-fat.jar", "remapper.jar")
    tiny = fetch(FABRIC + "net/fabricmc/intermediary/1.21.1/intermediary-1.21.1-v2.jar", "intermediary.jar")
    names = CACHE / "intermediary.tiny"
    names.write_bytes(ZipFile(tiny).read("mappings/mappings.tiny"))
    artifact = meta["downloads"]["client_mappings"]
    official = fetch(artifact["url"], "official.txt", artifact["sha1"])
    mapping = CACHE / "merged.tiny"
    run("java", "-cp", tool, ROOT / "tools/LegacyMappings.java", names, official, mapping)
    named_mc, named_voice = CACHE / "named-client.jar", CACHE / "named-voice.jar"
    remap(tool, client, named_mc, mapping, "official", "named")
    remap(tool, voice, named_voice, mapping, "intermediary", "named")
    return named_mc, named_voice, tool, mapping

def build(version, manifest):
    legacy = version == "1.21.1"
    folder = ROOT / "build" / version
    classes = folder / "classes"
    if classes.exists():
        shutil.rmtree(classes)
    classes.mkdir(parents=True)
    info = next(v for v in manifest["versions"] if v["id"] == version)
    meta = json.loads(fetch(info["url"], version + ".json", info["sha1"]).read_bytes())
    artifact = meta["downloads"]["client"]
    client = fetch(artifact["url"], "client-" + version + ".jar", artifact["sha1"])
    vid, filename = VERSIONS[version]
    voice = fetch(f"https://cdn.modrinth.com/data/9eGKb6K1/versions/{vid}/" + filename.replace("+", "%2B"), "svc-" + version + ".jar")
    with ZipFile(voice) as z:
        svc = json.loads(z.read("fabric.mod.json"))
    if legacy:
        client, voice, tool, mapping = legacy_names(meta, client, voice)
    loader = svc["depends"]["fabricloader"].removeprefix(">=")
    libs = [client, voice,
            fetch(FABRIC + f"net/fabricmc/fabric-loader/{loader}/fabric-loader-{loader}.jar", f"loader-{loader}.jar"),
            fetch(FABRIC + "net/fabricmc/sponge-mixin/0.15.0+mixin.0.8.7/sponge-mixin-0.15.0+mixin.0.8.7.jar", "mixin.jar")]
    # Types referenced by Minecraft signatures used by javac.
    for lib in meta["libraries"]:
        if lib["name"].split(":")[1] in {"brigadier", "datafixerupper", "authlib", "joml", "jspecify", "gson", "guava", "fastutil"}:
            a = lib["downloads"]["artifact"]
            libs.append(fetch(a["url"], Path(a["path"]).name, a["sha1"]))
    release = "21" if legacy else "25"
    sources = [*ROOT.glob("src/main/**/*.java"), *ROOT.glob(("src/legacy" if legacy else "src/modern") + "/**/*.java")]
    run("javac", "-proc:none", "--release", release, "-encoding", "UTF-8", "-cp", os.pathsep.join(map(str, libs)), "-d", classes, *sources)
    dest = ROOT / "dist" / f"voice-helper-{MOD_VERSION}+{version}-fabric.jar"
    dest.parent.mkdir(exist_ok=True)
    compiled = folder / "compiled.jar"
    metadata = dict(schemaVersion=1, id="voice_helper", name="Voice Helper", version=MOD_VERSION,
                    description="Local rolling Simple Voice Chat recordings for helpers.", authors=["gasada"],
                    environment="client", mixins=["voice_helper.mixins.json"],
                    depends={"fabricloader": ">=" + loader, "minecraft": version, "java": ">=" + release,
                             "voicechat": ">=" + svc["version"]})
    with ZipFile(compiled, "w", ZIP_DEFLATED) as z:
        for directory in [classes, ROOT / "resources"]:
            for f in directory.rglob("*"):
                if f.is_file():
                    z.write(f, f.relative_to(directory))
        z.writestr("fabric.mod.json", json.dumps(metadata, indent=2))
    if legacy:
        remap(tool, compiled, dest, mapping, "named", "intermediary", client, voice)
    else:
        shutil.copyfile(compiled, dest)
    with ZipFile(dest) as z:
        assert z.testzip() is None
        assert json.loads(z.read("fabric.mod.json")) == metadata
        cfg = json.loads(z.read("voice_helper.mixins.json"))
        for name in cfg["client"]:
            assert cfg["package"].replace(".", "/") + "/" + name + ".class" in z.namelist()
    print(f"Verified {dest.name}", flush=True)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft", choices=VERSIONS)
    target = parser.parse_args().minecraft
    manifest = json.loads(fetch("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", "mc.json").read_bytes())
    for version in ([target] if target else VERSIONS):
        build(version, manifest)
