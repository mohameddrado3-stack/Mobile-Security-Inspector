#!/usr/bin/env python3
from __future__ import annotations

import argparse
import hashlib
import struct
import sys
import xml.etree.ElementTree as ET
import zipfile
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
SOURCE = ROOT / "app/src"
BANNED_MD5 = "79ed9d4cc9bf04a737849985ba2d774d"
LEGACY_PNG_NAMES = {
    "ic_launcher_foreground.png",
    "ic_launcher.png",
    "msi_brand_icon.png",
    "msi_launcher_background.png",
    "msi_launcher_foreground.png",
    "msi_launcher_monochrome.png",
}
SAFE_SHIELD_PATH = (
    "M54 24 C63 29 70 32 77 36 L77 51 C77 65 68 76 54 84 "
    "C40 76 31 65 31 51 L31 36 C38 32 45 29 54 24 Z"
)
SAFE_HANDLE_PATH = "M60 58 L75 73"
errors: list[str] = []

def require(condition: bool, message: str) -> None:
    if not condition:
        errors.append(message)

def scan_source() -> None:
    for png in RES.rglob("*.png"):
        digest = hashlib.md5(png.read_bytes()).hexdigest()
        require(digest != BANNED_MD5, f"legacy emblem PNG hash found: {png.relative_to(ROOT)}")
        require(png.name not in LEGACY_PNG_NAMES, f"legacy raster logo remains: {png.relative_to(ROOT)}")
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
        require(
            len(extensions) == 1,
            f"resource name has conflicting file types: {resource_type}/{name}: {sorted(extensions)}",
        )

    for path in SOURCE.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in {".kt", ".java", ".xml"}:
            continue
        text = path.read_text(encoding="utf-8", errors="replace")
        legacy_references = (
            "R.drawable.msi_brand_icon",
            "R.drawable.msi_launcher_",
            "R.drawable.ic_launcher_foreground",
            "@drawable/msi_brand_icon",
            "@drawable/msi_launcher_",
        )
        for marker in legacy_references:
            require(marker not in text, f"legacy logo reference '{marker}' remains in {path.relative_to(ROOT)}")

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
        require("@drawable/ic_launcher_foreground" in text, "adaptive launcher foreground is not wired")
        require("@drawable/ic_launcher_monochrome" in text, "adaptive launcher monochrome layer is not wired")

    shortcuts = RES / "xml/shortcuts.xml"
    if shortcuts.is_file():
        text = shortcuts.read_text()
        for name in ("ic_shortcut_scan", "ic_shortcut_permissions", "ic_shortcut_report"):
            require(f"@drawable/{name}" in text, f"shortcut is missing dedicated icon: {name}")

    for path in (ROOT / "design/icon-concepts").glob("*.svg"):
        try:
            svg_text = path.read_text()
            svg = ET.fromstring(svg_text)
            require(svg.get("viewBox") == "0 0 108 108", f"unexpected SVG viewBox: {path.name}")
            colors = {svg_text[i:i + 7] for i in range(len(svg_text) - 6) if svg_text[i] == "#"}
            colors = {value for value in colors if len(value) == 7 and all(c in "0123456789abcdefABCDEF" for c in value[1:])}
            require(len(colors) <= 4, f"more than four palette colors in {path.name}")
            for element in svg.iter():
                tag = element.tag.rsplit("}", 1)[-1]
                require(tag not in {"filter", "mask", "text", "image"}, f"forbidden SVG element <{tag}> in {path.name}")
            shield = next((node for node in svg.iter() if node.attrib.get("id") == "shield"), None)
            require(
                shield is not None and shield.attrib.get("d") == SAFE_SHIELD_PATH,
                f"shield path/safe-zone geometry changed in {path.name}",
            )
            if path.name == "lens-shield.svg":
                handle = next((node for node in svg.iter() if node.attrib.get("id") == "handle"), None)
                require(
                    handle is not None and handle.attrib.get("d") == SAFE_HANDLE_PATH,
                    "Lens-Shield handle violates the launcher safe-zone margin",
                )
        except ET.ParseError as exc:
            errors.append(f"invalid SVG {path.name}: {exc}")

    store_png = ROOT / "store-assets/ic_launcher_512.png"
    if store_png.is_file():
        data = store_png.read_bytes()
        signature = b"\x89PNG\r\n\x1a\n"
        require(data[:8] == signature, "Play Store asset is not a PNG")
        if data[:8] == signature and len(data) >= 26:
            width, height = struct.unpack(">II", data[16:24])
            bit_depth, color_type = data[24], data[25]
            require((width, height) == (512, 512), f"Play Store PNG is {width}x{height}, expected 512x512")
            require(bit_depth == 8 and color_type == 6, "Play Store PNG must be 32-bit RGBA")
        require(len(data) < 1024 * 1024, "Play Store PNG must remain under 1 MB")

def scan_apk(apk_path: Path) -> None:
    if not apk_path.is_file():
        errors.append(f"APK does not exist: {apk_path}")
        return
    try:
        with zipfile.ZipFile(apk_path) as apk:
            for name in apk.namelist():
                filename = Path(name).name
                require(filename not in LEGACY_PNG_NAMES, f"legacy logo PNG is packaged: {name}")
                parts = name.split("/")
                if len(parts) >= 2 and parts[0] == "res" and parts[1] in {
                    "mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi"
                }:
                    require(filename != "ic_launcher.png", f"density launcher PNG is packaged: {name}")
                if name.lower().endswith(".png"):
                    try:
                        digest = hashlib.md5(apk.read(name)).hexdigest()
                        require(digest != BANNED_MD5, f"legacy logo MD5 found in APK entry: {name}")
                    except Exception as exc:
                        errors.append(f"could not inspect APK PNG entry {name}: {exc}")
            for name in apk.namelist():
                if name.startswith("res/"):
                    require("msi_brand_icon" not in name, f"old brand_icon path in APK: {name}")
                    require("msi_launcher_" not in name, f"old msi_launcher path in APK: {name}")
    except zipfile.BadZipFile:
        errors.append(f"APK is not a valid ZIP/APK: {apk_path}")

def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", action="append", default=[], help="APK archive to inspect; repeat for Debug and Release")
    args = parser.parse_args()
    scan_source()
    for item in args.apk:
        scan_apk(Path(item))
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1
    print("Icon source and resource checks passed.")
    if args.apk:
        print(f"APK checks passed for {len(args.apk)} artifact(s).")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
