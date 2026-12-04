# MSI Icon System

## Selected direction

**Lens-Shield** is the selected mark: a geometric protective shield containing a magnifying lens, with the lens handle crossing the shield edge. The magnifier makes inspection/scanning explicit; the shield supplies the protection cue. It does not depend on text, metallic rendering, gradients, or a lock-only metaphor.

The alternatives and scoring are in `design/icon-concepts/README.md`.

## Source of truth

- `design/icon-concepts/lens-shield.svg` is the selected vector source.
- `scripts/generate_icons.py` generates the launcher foreground, in-app brand mark, splash icon, and monochrome launcher layer.
- `scripts/render_store_icon.py` renders the full-bleed Play Store PNG from that SVG. It requires `cairosvg` and `Pillow`.

## Android resources

| Purpose | Resource |
|---|---|
| Adaptive icon background | `@color/ic_launcher_background` |
| Adaptive foreground | `@drawable/ic_launcher_foreground` |
| Android 13+ themed monochrome | `@drawable/ic_launcher_monochrome` |
| Compose brand mark | `@drawable/ic_msi_brand_mark` |
| Android splash | `@drawable/ic_splash_icon` |
| Scan shortcut | `@drawable/ic_shortcut_scan` |
| Permissions shortcut | `@drawable/ic_shortcut_permissions` |
| Report/history shortcut | `@drawable/ic_shortcut_report` |
| Notification small icon | `@drawable/ic_msi_notification` (separate flat white glyph) |

The adaptive foreground uses a 108×108 viewport. All meaningful foreground geometry remains inside the 66×66 safe circle centered at (54,54), bounded by coordinates 21..87. No shadow, mask, or launcher-specific corner shape is baked into the foreground. Android applies the launcher mask.

The palette is limited to navy `#0A0E17`, panel `#131A2A`, cyan `#00E5FF`, and off-white `#F8FAFC`. The monochrome layer is a single white-alpha silhouette with a simplified lens and handle.

## Regeneration

From the repository root:

```bash
python3 scripts/generate_icons.py
python3 scripts/generate_icons.py --check
python3 -m pip install cairosvg pillow
python3 scripts/render_store_icon.py
python3 scripts/verify_icons.py
```

Run `:app:lintDebug` and both APK builds after changing icon resources. Never add density-specific launcher PNGs: `minSdk` is 26 and the adaptive vector is the launcher source. Keep the in-app mark as a VectorDrawable so Compose can load it with `painterResource`.

## Resource naming and cleanup rules

- The same Android drawable resource name must never exist as both XML and PNG in different drawable qualifiers.
- Do not keep legacy `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` copies.
- Do not use `msi_brand_icon.png` or `msi_launcher_*` in source.
- In-app brand views must use `R.drawable.ic_msi_brand_mark`.
- Keep `ic_msi_notification` as the flat white notification glyph; do not use the adaptive launcher icon as a notification icon.
