"""Generates the Battery Manager logo, launcher icons and status-bar icon.

The mark is Material Symbols Outlined "battery_profile" (FILL 0, wght 400, GRAD 0, opsz 24): a
battery with a gear. Phones and tablets share it.

Outputs follow the sibling apps' conventions: #2A7FFF glyph on white, a monochrome variant for
themed icons, a white status-bar icon, assets/logo.svg, and design/ PNGs for the Play Store.

Usage: python scripts/generate_icons.py   (needs resvg-py: pip install resvg-py)
"""

from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
BLUE = "#2A7FFF"

# All glyphs use the Material Symbols viewBox: 0 -960 960 960.
MARK = (
    "M360-160Zm-40 80q-17 0-28.5-11.5T280-120v-640q0-17 11.5-28.5T320-800h80v-80h160v80h80q17 0 28.5"
    " 11.5T680-760v200q-21 0-41 3t-39 9v-172H360v560h68q11 23 25 43t32 37H320Zm320 0-12-60q-12-5-22.5-11"
    "T585-165l-58 20-40-69 45-40q-2-15-2-25.5t2-25.5l-45-40 40-69 58 20q10-8 20.5-14.5T628-420l12-60h80"
    "l12 60q12 5 22.5 11t20.5 14l58-20 40 69-45 40q2 15 2 25.5t-2 25.5l45 40-40 69-58-19q-10 8-20.5 14"
    "T732-140l-12 60h-80Zm40-120q33 0 56.5-23.5T760-280q0-33-23.5-56.5T680-360q-33 0-56.5 23.5T600-280"
    "q0 33 23.5 56.5T680-200Z"
)


def vector(width_dp, viewport, body, height_dp=None, viewport_height=None):
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{width_dp}dp"\n'
        f'    android:height="{height_dp or width_dp}dp"\n'
        f'    android:viewportWidth="{viewport}"\n'
        f'    android:viewportHeight="{viewport_height or viewport}">\n'
        f"{body}"
        "</vector>\n"
    )


def path_xml(color, data, indent):
    return f'{indent}<path\n{indent}    android:fillColor="{color}"\n{indent}    android:pathData="{data}" />\n'


def group(scale, tx, ty, color, data=MARK):
    return (
        "    <group\n"
        f'        android:scaleX="{scale}"\n'
        f'        android:scaleY="{scale}"\n'
        f'        android:translateX="{tx}"\n'
        f'        android:translateY="{ty}">\n'
        f"{path_xml(color, data, '        ')}"
        "    </group>\n"
    )


def glyph_24(data, color):
    """A plain 24dp icon in the Material Symbols coordinate space."""
    return vector(24, 960, '    <group android:translateY="960">\n' + path_xml(color, data, "        ") + "    </group>\n")


def write(rel, text):
    target = RES / rel if not rel.startswith("/") else ROOT / rel[1:]
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(text, encoding="utf-8", newline="\n")


WHITE_1200 = '    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="M0,0h1200v1200h-1200z" />\n'


def main():
    # Adaptive icon: 108dp canvas with the glyph inside the 66dp safe zone (same placement as
    # the sibling apps).
    write("drawable/ic_launcher_foreground.xml", vector(108, 1200, group(0.5625, 330, 870, BLUE)))
    write("drawable/ic_launcher_monochrome.xml", vector(108, 1200, group(0.5625, 330, 870, "#FFFFFFFF")))
    write(
        "drawable/ic_launcher_background.xml",
        vector(108, 108, '    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="M0,0h108v108h-108z" />\n'),
    )
    write("drawable-nodpi/splash_icon.xml", vector(108, 1200, group(0.5625, 330, 870, BLUE)))
    write("drawable-nodpi/ic_app_icon.xml", vector(48, 1200, WHITE_1200 + group(0.8125, 210, 990, BLUE)))
    write("drawable-nodpi/ic_logo_mark.xml", glyph_24(MARK, BLUE).replace('"24dp"', '"48dp"'))

    write("drawable/ic_stat_battery.xml", glyph_24(MARK, "#FFFFFFFF"))

    adaptive = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_launcher_background" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
        "</adaptive-icon>\n"
    )
    write("mipmap-anydpi-v26/ic_launcher.xml", adaptive)
    write("mipmap-anydpi-v26/ic_launcher_round.xml", adaptive)

    svg_glyph = f'<path fill="{BLUE}" d="{MARK}"/>'
    write("/assets/logo.svg", f'<svg xmlns="http://www.w3.org/2000/svg" height="24px" viewBox="0 -960 960 960" width="24px">{svg_glyph}</svg>\n')

    import resvg_py

    def png(svg, out, **kwargs):
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_bytes(bytes(resvg_py.svg_to_bytes(svg_string=svg, **kwargs)))

    # Play Store icon: full-bleed white square, glyph at the same proportion as the launcher icon.
    png(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 1200 1200">'
        f'<rect width="1200" height="1200" fill="#fff"/>'
        f'<g transform="translate(210 990) scale(0.8125)">{svg_glyph}</g></svg>',
        ROOT / "design" / "logo-playstore-512.png",
    )
    png(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="960" height="960" viewBox="0 -960 960 960">{svg_glyph}</svg>',
        ROOT / "design" / "logo-source.png",
    )


if __name__ == "__main__":
    main()
