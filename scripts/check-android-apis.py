"""Finds calls in the finished Android app that the oldest supported phone does not have.

The engine is Java 17, and Android learned parts of Java 17 only in new versions. Such a call
passes every test on a computer and then stops the app on an older phone. Android's own check does
not look into all of our modules, so this one reads the APK itself, after Android's build tools
have replaced what they can replace.

It also looks at the search patterns. Java takes a "}" as it is, Android wants a backslash before it
and stops the app otherwise.

Usage: python3 scripts/check-android-apis.py [apk]      (needs ANDROID_HOME)
"""

import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ElementTree
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OURS = "Lio/github/geeree04/tokas/"
# Our class, and the newer Android class that it uses only after asking for the Android version.
GUARDED = {
    ("AndroidDeviceLock", "android/hardware/biometrics/BiometricPrompt"),
    ("AndroidVoice", "android/speech/SpeechRecognizer"),
    ("AndroidVoiceKt", "android/speech/SpeechRecognizer"),
}


def newest(folder: Path) -> Path:
    def number(path: Path) -> list[int]:
        return [int(part) for part in re.findall(r"\d+", path.name)]

    return max((path for path in folder.iterdir() if path.is_dir()), key=number)


def read_versions(sdk: Path) -> dict[str, ElementTree.Element]:
    file = newest(sdk / "platforms") / "data" / "api-versions.xml"
    return {each.get("name"): each for each in ElementTree.parse(file).getroot().iter("class")}


def since(classes: dict, name: str, member: str) -> int | None:
    """The first Android version with this member, looking in the parents too."""
    found = classes.get(name)
    if found is None:
        return None
    own = int(found.get("since", "1").split(".")[0])
    results = []
    for child in found:
        if child.tag in ("method", "field") and child.get("name") == member:
            results.append(int(child.get("since", str(own)).split(".")[0]))
        elif child.tag in ("extends", "implements"):
            inherited = since(classes, child.get("name"), member)
            if inherited is not None:
                results.append(max(inherited, own, int(child.get("since", "1").split(".")[0])))
    return min(results) if results else None


def bad_pattern(text: str) -> bool:
    """Is this a search pattern with a brace that Android does not take?"""
    if not re.search(r"\\[dDsSwWbpR{]|\(\?|\[\^", text):
        return False
    rest = re.sub(r"\\[pP]\{\w+\}|\\.", "", text)
    rest = re.sub(r"\[[^\]]*\]", "", rest)
    rest = re.sub(r"\{\d+(,\d*)?\}", "", rest)
    return "{" in rest or "}" in rest


def calls(sdk: Path, apk: Path) -> tuple[set[tuple[str, str, str]], set[tuple[str, str]]]:
    """Every (our class, their class, member) and every (our class, text) in the app."""
    dexdump = newest(sdk / "build-tools") / "dexdump"
    found = set()
    texts = set()
    with tempfile.TemporaryDirectory() as folder, zipfile.ZipFile(apk) as archive:
        for name in archive.namelist():
            if not re.fullmatch(r"classes\d*\.dex", name):
                continue
            code = subprocess.run(
                [dexdump, "-d", archive.extract(name, folder)],
                capture_output=True, text=True, errors="replace", check=True,
            ).stdout
            ours = None
            for line in code.splitlines():
                if "Class descriptor" in line:
                    descriptor = line.split("'")[1]
                    ours = descriptor if descriptor.startswith(OURS) else None
                elif ours and "const-string" in line:
                    written = line.partition('"')[2].rpartition('"')[0]
                    texts.add((ours, re.sub(r'\\(["\\])', r"\1", written)))
                elif ours:
                    call = re.search(
                        r"(?:invoke|[si](?:get|put))\S* .*?\bL((?:java|javax|android)/[^;]+);\.([^: ]+):(\S+)",
                        line,
                    )
                    if call:
                        owner, member, shape = call.groups()
                        found.add((ours, owner, member + shape if shape[0] == "(" else member))
    return found, texts


def changed_after(apk: Path) -> list[Path]:
    """Code that is newer than the app. An old app once passed while the new one stopped."""
    built = apk.stat().st_mtime
    return [
        file
        for module in ROOT.iterdir()
        for file in (module / "src").glob("*[mM]ain/**/*")
        if file.suffix in (".java", ".kt") and file.stat().st_mtime > built
    ]


def is_guarded(ours: str, owner: str) -> bool:
    """Classes inside a class have its name, a dollar sign and their own name."""
    outer = ours[len(OURS):-1].split("$")[0]
    return (outer, owner.split("$")[0]) in GUARDED


def main() -> int:
    sdk = Path(os.environ["ANDROID_HOME"])
    default = ROOT / "android/build/outputs/apk/debug/android-debug.apk"
    apk = Path(sys.argv[1]) if len(sys.argv) > 1 else default
    changed = changed_after(apk)
    if changed:
        print(f"{apk.name} is older than {changed[0].relative_to(ROOT)}. Delete it and build it again.")
        return 1
    versions = (ROOT / "gradle/libs.versions.toml").read_text()
    oldest = int(re.search(r'^minSdk = "(\d+)"', versions, re.MULTILINE).group(1))

    classes = read_versions(sdk)
    found, texts = calls(sdk, apk)
    patterns = [text for _, text in texts if re.search(r"\\[ds]|\(\?", text)]
    if len(found) < 100 or len(patterns) < 20:
        print(f"Only {len(found)} calls and {len(patterns)} patterns found, so this check does not work any more.")
        return 1
    problems = [
        (ours, owner, member, version)
        for ours, owner, member in sorted(found)
        if not is_guarded(ours, owner)
        and (version := since(classes, owner, member)) is not None
        and version > oldest
    ]
    for ours, owner, member, version in problems:
        print(f"{ours[1:-1]} uses {owner}.{member}, which needs Android API {version}")
    stops = sorted((ours, text) for ours, text in texts if bad_pattern(text))
    for ours, text in stops:
        print(f"{ours[1:-1]} has a search pattern that stops the app on Android: {text}")
    print(
        f"{len(found)} calls and {len(patterns)} patterns checked for Android API {oldest}, "
        f"{len(problems) + len(stops)} problems."
    )
    return 1 if problems or stops else 0


if __name__ == "__main__":
    sys.exit(main())
