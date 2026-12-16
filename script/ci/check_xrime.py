#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Offline checks for the Android host and the published download pages."""

from pathlib import Path
import re
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]
APP = ROOT / "app/src/main"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def latex_strings(locale):
    strings = {}
    for path in [*sorted((APP / "res" / locale).glob("latex*.xml")), APP / "res" / locale / "updater.xml"]:
        for node in ET.parse(path).findall("string"):
            name = node.attrib["name"]
            text = "".join(node.itertext()).strip()
            require(text and name not in strings, f"{path}: empty or duplicate {name}")
            # Allow translations to reorder indexed arguments, e.g. %2$d before %1$s.
            args = re.findall(r"%(?:(\d+)\$)?[-#+ 0,(]*\d*(?:\.\d+)?([tT]?[a-zA-Z])", text.replace("%%", ""))
            strings[name] = sorted((index or str(i), kind) for i, (index, kind) in enumerate(args, 1))
    require(strings, f"{locale}: no LaTeX strings")
    return strings


def check_strings():
    default = latex_strings("values")
    for locale in ("values-zh-rCN", "values-zh-rTW"):
        translated = latex_strings(locale)
        diff = default.keys() ^ translated.keys()
        require(not diff, f"{locale}: mismatched LaTeX keys {sorted(diff)}")
        for name, args in default.items():
            require(translated[name] == args, f"{locale}: check placeholders for {name}")
    for path in (APP / "java").rglob("*.kt"):
        used = set(re.findall(r"\bR\.string\.((?:latex|updater)_\w+)", path.read_text(encoding="utf-8")))
        require(used <= default.keys(), f"{path}: missing strings {sorted(used - default.keys())}")


def check_privacy():
    notice = (ROOT / "PRIVACY.md").read_bytes()
    require(notice == (APP / "res/raw/privacy_notice.md").read_bytes(), "Bundled privacy notice differs from PRIVACY.md")
    manifest = ET.parse(APP / "AndroidManifest.xml").getroot()
    permissions = {n.get(ANDROID + "name") for n in manifest if n.tag.startswith("uses-permission")}
    plugin = "com.x2m7.xrime.latex"
    require({"android.permission.INTERNET", "android.permission.REQUEST_INSTALL_PACKAGES"} <= permissions,
            "The manual release checker needs HTTPS and install permission")
    require(manifest.find("application").get(ANDROID + "usesCleartextTraffic") == "false", "Disallow HTTP")
    result = manifest.find("application/receiver[@" + ANDROID + "name='.update.InstallResultReceiver']")
    require(result is not None and result.get(ANDROID + "exported") == "false", "Keep the install callback private")
    source = APP / "java/com/osfans/trime"
    network = re.compile(r"\b(?:openConnection|openStream|Socket|HttpClient|OkHttpClient|DownloadManager)\b")
    clients = {str(f.relative_to(source)) for f in source.rglob("*.kt") if network.search(f.read_text(encoding="utf-8"))}
    require(clients == {"update/GithubReleases.kt"}, f"Review host network entry points: {sorted(clients)}")
    require("api.github.com" in notice.decode("utf-8"), "Disclose the release check in the privacy notice")
    require(plugin + ".permission.RENDER" in permissions, "Missing renderer permission")
    require(plugin in {n.get(ANDROID + "name") for n in manifest.findall("queries/package")}, "Missing plugin query")
    image = manifest.find("application/provider[@" + ANDROID + "authorities='${applicationId}.latex-image']")
    require(image is not None and image.get(ANDROID + "exported") == "false"
            and image.get(ANDROID + "grantUriPermissions") == "true", "Check LaTeX image access")


def check_release():
    props = {}
    for line in (ROOT / "release.properties").read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        key, value = line.split("=", 1)
        require(key not in props, f"Duplicate release property {key}")
        props[key] = value
    version = props["versionName"]
    require(re.fullmatch(r"\d+\.\d+\.\d+(?:-[\w.-]+)?", version), "Invalid versionName")
    require(0 < int(props["previousVersionCode"]) < int(props["versionCode"]) <= 2100000000,
            "versionCode must increase")
    require(re.fullmatch("[0-9a-f]{64}", props["certificateSha256"]), "Invalid certificate digest")
    base = f"https://github.com/{props['repository']}/releases/"
    download = f"{base}download/v{version}/"
    apks = {download + f"xrime-{version}-{abi}.apk" for abi in props["abis"].split(",")}
    dictionaries = {download + p.name for p in (ROOT / "site/dictionaries").iterdir() if p.is_file()}
    plugin_tags = set()
    for filename in ("README.md", "README_sc.md", "README_tc.md", "site/index.html"):
        text = (ROOT / filename).read_text(encoding="utf-8")
        urls = set(re.findall(r"""https://github\.com/[^\s"'<>)]+""", text))
        require(f"{base}tag/v{version}" in urls, f"{filename}: missing release v{version}")
        plugin_tags.update(url for url in urls if url.startswith("https://github.com/X2M7/xrime-latex/releases/tag/"))
        links = {url for url in urls if url.startswith(base + "download/")}
        require(apks <= links, f"{filename}: missing downloads {sorted(apks - links)}")
        bad = links - apks - dictionaries
        require(not bad, f"{filename}: check download URLs {sorted(bad)}")
    require(len(plugin_tags) <= 1, f"Inconsistent plugin versions {sorted(plugin_tags)}")


if __name__ == "__main__":
    check_strings()
    check_privacy()
    check_release()
    print("LaTeX strings, privacy and release links passed")
