#!/usr/bin/env python3
from __future__ import annotations
import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SVG = ROOT / "design/icon-concepts/lens-shield.svg"
DRAWABLE = ROOT / "app/src/main/res/drawable"
ANDROID_NS = "http://schemas.android.com/apk/res/android"
SVG_NS = "http://www.w3.org/2000/svg"
ET.register_namespace("android", ANDROID_NS)

def aa(name: str) -> str:
    return f"{{{ANDROID_NS}}}{name}"

def as_android_path(element: ET.Element) -> ET.Element:
    path = ET.Element("path")
    mapping = {
        "d": "pathData", "fill": "fillColor", "stroke": "strokeColor",
        "stroke-width": "strokeWidth", "stroke-linecap": "strokeLineCap",
        "stroke-linejoin": "strokeLineJoin",
    }
    for source, target in mapping.items():
        value = element.get(source)
        if value is not None:
            if source == "fill" and value == "none":
                value = "#00000000"
            path.set(aa(target), value)
    return path

def vector_xml(children: list[ET.Element], scale: float | None = None) -> str:
    root = ET.Element("vector", {
        aa("width"): "108dp", aa("height"): "108dp",
        aa("viewportWidth"): "108", aa("viewportHeight"): "108",
    })
    target = root
    if scale is not None:
        target = ET.SubElement(root, "group", {
            aa("scaleX"): f"{scale:.2f}", aa("scaleY"): f"{scale:.2f}",
            aa("pivotX"): "54", aa("pivotY"): "54",
        })
    for child in children:
        target.append(child)
    return '<?xml version="1.0" encoding="utf-8"?>\n' + ET.tostring(root, encoding="unicode") + "\n"

def monochrome_xml(body: str, inner: str, lens: str, handle: str, point: str) -> str:
    root = ET.Element("vector", {
        aa("width"): "108dp", aa("height"): "108dp",
        aa("viewportWidth"): "108", aa("viewportHeight"): "108",
    })
    ET.SubElement(root, "path", {
        aa("fillColor"): "#FFFFFFFF", aa("fillType"): "evenOdd",
        aa("pathData"): body + " " + inner,
    })
    ET.SubElement(root, "path", {
        aa("fillColor"): "#00000000", aa("strokeColor"): "#FFFFFFFF",
        aa("strokeWidth"): "4.2", aa("strokeLineCap"): "round",
        aa("strokeLineJoin"): "round", aa("pathData"): lens,
    })
    ET.SubElement(root, "path", {
        aa("fillColor"): "#00000000", aa("strokeColor"): "#FFFFFFFF",
        aa("strokeWidth"): "4.8", aa("strokeLineCap"): "round",
        aa("strokeLineJoin"): "round", aa("pathData"): handle,
    })
    ET.SubElement(root, "path", {
        aa("fillColor"): "#FFFFFFFF", aa("pathData"): point,
    })
    return '<?xml version="1.0" encoding="utf-8"?>\n' + ET.tostring(root, encoding="unicode") + "\n"

def expected_outputs() -> dict[Path, str]:
    root = ET.parse(SVG).getroot()
    mark = root.find(f"{{{SVG_NS}}}g[@id='brand-mark']")
    if mark is None:
        raise SystemExit("SVG source is missing g#brand-mark")
    source_paths = list(mark.findall(f"{{{SVG_NS}}}path"))
    if len(source_paths) != 4:
        raise SystemExit("Lens-Shield source must contain exactly four brand-mark paths")
    paths = {node.get("id"): node.get("d") for node in source_paths}
    body, lens = paths["shield"], paths["lens"]
    handle, point = paths["handle"], paths["scan-point"]
    inner = (
        "M54 27 C45 31 38 34 32 36 L32 50 "
        "C32 63 41 74 54 80 C67 74 76 63 76 50 L76 36 "
        "C70 34 63 31 54 27 Z"
    )
    children = [as_android_path(node) for node in source_paths]
    return {
        DRAWABLE / "ic_launcher_foreground.xml": vector_xml(children),
        DRAWABLE / "ic_msi_brand_mark.xml": vector_xml(
            [as_android_path(node) for node in source_paths], 1.18
        ),
        DRAWABLE / "ic_splash_icon.xml": vector_xml(
            [as_android_path(node) for node in source_paths], 1.24
        ),
        DRAWABLE / "ic_launcher_monochrome.xml": monochrome_xml(
            body, inner, lens, handle, point
        ),
    }

def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    mismatches = []
    for path, expected in expected_outputs().items():
        if args.check:
            if not path.exists() or path.read_text() != expected:
                mismatches.append(str(path.relative_to(ROOT)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(expected)
            print(f"generated {path.relative_to(ROOT)}")
    if mismatches:
        print("Stale icon vectors: " + ", ".join(mismatches), file=sys.stderr)
        return 1
    if args.check:
        print("Icon VectorDrawables match lens-shield.svg")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
