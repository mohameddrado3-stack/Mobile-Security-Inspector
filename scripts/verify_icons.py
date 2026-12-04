#!/usr/bin/env python3
from __future__ import annotations
import hashlib
import re
import struct
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
SOURCE = ROOT / "app/src"
BANNED_MD5 = "79ed9d4cc9bf04a737849985ba2d774d"
LEGACY_NAMES = {
    "ic_launcher_foreground.png", "msi_brand_icon.png",
    "msi_launcher_background.png", "msi_launcher_foreground.png",
    "msi_launcher_monochrome.png",
}
errors: list[str] = []

def require(condition: bool, message: str) -> None:
    if not condition:
        errors.append(message)

for png in RES.rglob("*.png"):
    digest = hashlib.md5(png.read_bytes()).hexdigest()
    require(digest != BANNED_MD5, f"legacy emblem PNG hash found: {png.relative_to(ROOT)}")
    require(png.name not in LEGACY_NAMES, f"legacy raster logo remains: {png.relative_to(ROOT)}")
    if png.name == "ic_launcher.png" and png.parent.name.startswith("mipmap-") and png.parent.name.endswith("dpi"):
        errors.append(f"density-specific launcher PNG is forbidden: {png.relative_to(ROOT)}")

resource_extensions: dict[tuple[str, str], set[str]] = defaultdict(set)
for folder in RES.iterdir():
    if not folder.is_dir():
        continue
    resource_type = folder.name.split("-", 1)[0]
    for file in folder.rglob("*"):
        if file.is_file():
            resource_extensions[(resource_type, file.stem)].add(file.suffix.lower())
for (resource_type, name), extensions in resource_extensions.items():
    require(len(extensions) == 1,
            f"resource name has conflicting file types: {resource_type}/{name}: {sorted(extensions)}")

for path in SOURCE.rglob("*.kt"):
    content = path.read_text(encoding="utf-8")
    for pattern in (
        r"R\.drawable\.msi_brand_icon\b",
        r"R\.drawable\.msi_launcher_[A-Za-z0-9_]*",
        r"R\.drawable\.ic_launcher_foreground\b",
    ):
        require(re.search(pattern, content) is None,
                f"source code uses an adaptive/raster logo instead of ic_msi_brand_mark: {path.relative_to(ROOT)}")

for path in SOURCE.rglob("*.xml"):
    content = path.read_text(encoding="utf-8")
    for pattern in (r"@drawable/msi_brand_icon\b", r"@drawable/msi_launcher_[A-Za-z0-9_]*"):
        require(re.search(pattern, content) is None,
                f"XML still references a legacy brand image: {path.relative_to(ROOT)}")

required = [
    RES / "drawable/ic_launcher_foreground.xml",
    RES / "drawable/ic_launcher_monochrome.xml",
    RES / "drawable/ic_msi_brand_mark.xml",
    RES / "drawable/ic_splash_icon.xml",
    RES / "drawable/ic_shortcut_scan.xml",
    RES / "drawable/ic_shortcut_permissions.xml",
    RES / "drawable/ic_shortcut_report.xml",
    RES / "mipmap-anydpi-v26/ic_launcher.xml",
    ROOT / "design/icon-concepts/lens-shield.svg",
    ROOT / "design/icon-concepts/radar-shield.svg",
    ROOT / "design/icon-concepts/m-shield.svg",
    ROOT / "docs/ICON.md",
    ROOT / "store-assets/ic_launcher_512.png",
]
for file in required:
    require(file.is_file(), f"required icon file is missing: {file.relative_to(ROOT)}")

launcher = RES / "mipmap-anydpi-v26/ic_launcher.xml"
if launcher.is_file():
    text = launcher.read_text()
    require("@color/ic_launcher_background" in text, "adaptive launcher background is not wired")
    require("@drawable/ic_launcher_foreground" in text, "adaptive foreground is not wired")
    require("@drawable/ic_launcher_monochrome" in text, "monochrome layer is not wired")

shortcuts = RES / "xml/shortcuts.xml"
if shortcuts.is_file():
    text = shortcuts.read_text()
    for name in ("ic_shortcut_scan", "ic_shortcut_permissions", "ic_shortcut_report"):
        require(f"@drawable/{name}" in text, f"shortcut is missing dedicated icon: {name}")

for path in (ROOT / "design/icon-concepts").glob("*.svg"):
    try:
        svg = ET.parse(path).getroot()
        require(svg.get("viewBox") == "0 0 108 108", f"unexpected SVG viewBox: {path.name}")
        colors = set(re.findall(r"#[0-9A-Fa-f]{6}", path.read_text()))
        require(len(colors) <= 4, f"more than four palette colors in {path.name}")
        for element in svg.iter():
            tag = element.tag.rsplit("}", 1)[-1]
            require(tag not in {"filter", "mask", "text", "image"},
                    f"forbidden SVG element <{tag}> in {path.name}")
    except ET.ParseError as exc:
        errors.append(f"invalid SVG {path.name}: {exc}")

store_png = ROOT / "store-assets/ic_launcher_512.png"
if store_png.is_file():
    data = store_png.read_bytes()
    signature = b"\x89PNG\r\n\x1a\n"
    require(data[:8] == signature, "Play Store asset is not a PNG")
    if data[:8] == signature and len(data) >= 24:
        width, height = struct.unpack(">II", data[16:24])
        require((width, height) == (512, 512), f"Play Store PNG is {width}x{height}, expected 512x512")
    require(len(data) < 1024 * 1024, "Play Store PNG must remain under 1 MB")

if errors:
    for error in errors:
        print(f"ERROR: {error}", file=sys.stderr)
    raise SystemExit(1)
print("Icon resource checks passed.")
