#!/usr/bin/env python3
"""Render gitignored KnoxQuest brand previews and assemble motion_demo.gif.

Outputs strictly under build/motion_lab/ (gitignored):
  - build/motion_lab/brand/github_banner.png          (1280x360 raster check of assets/github_banner.svg)
  - build/motion_lab/brand/github_social_1280x640.png (1280x640 asymmetric editorial social preview card)
  - build/motion_lab/brand/workshop_poster_512.png    (512x512 header-first Steam Workshop cover)
  - build/motion_lab/brand/workshop_thumb_268.png     (268x268 Steam Workshop grid legibility check)
  - build/motion_lab/motion_demo.gif                  (30 fps animation from build/motion_lab/frames/*.png)

Pass --screenshot <path> to composite any fresh English in-game KnoxQuest capture.
Uses headless Chrome/Edge for vector & image compositing and Pillow (when installed)
or pure-Python stdlib GIF89a for animated GIF assembly.
"""

from __future__ import annotations

import argparse
import base64
import html
import shutil
import struct
import subprocess
import tempfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS_DIR = ROOT / "assets"
MOTION_LAB_DIR = ROOT / "build" / "motion_lab"
BRAND_OUT_DIR = MOTION_LAB_DIR / "brand"
FRAMES_DIR = MOTION_LAB_DIR / "frames"


def find_headless_browser() -> Path | None:
    """Locate a local Chromium-based browser without hardcoded user paths."""
    candidates = [
        shutil.which("chrome"),
        shutil.which("google-chrome"),
        shutil.which("msedge"),
        shutil.which("chromium"),
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        r"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
    ]
    for item in candidates:
        if not item:
            continue
        p = Path(item)
        if p.is_file():
            return p
    return None


def find_font_css() -> str:
    """Optional @font-face rules for locally installed OFL Instrument Sans (never committed to git)."""
    font_dirs = [
        ROOT / "mod" / "42" / "media" / "fonts",
        Path.home() / ".agents" / "skills" / "canvas-design" / "canvas-fonts",
    ]
    rules: list[str] = []
    specs = [
        ("Instrument Sans", "InstrumentSans-Regular.ttf", 400),
        ("Instrument Sans", "InstrumentSans-Bold.ttf", 700),
    ]
    seen: set[tuple[str, int]] = set()
    for d in font_dirs:
        if not d.is_dir():
            continue
        for family, filename, weight in specs:
            key = (family, weight)
            if key in seen:
                continue
            fp = d / filename
            if fp.is_file():
                rules.append(
                    f"@font-face{{font-family:'{family}';font-weight:{weight};"
                    f"src:url('{fp.as_uri()}') format('truetype');}}"
                )
                seen.add(key)
    return "\n".join(rules)


def resolve_screenshot(explicit: str | None) -> Path | None:
    """Find an active English-language KnoxQuest capture (read-only) without hardcoded user paths."""
    if explicit:
        p = Path(explicit).expanduser().resolve()
        if not p.is_file():
            raise FileNotFoundError(f"Screenshot not found: {p}")
        return p

    bases = [ROOT, ROOT.parent / "KnoxQuest"]
    rel_candidates = [
        Path("build/phase53/captures/EN-completion.png"),
        Path("build/phase51/1920x1080/sidebar-EN.png"),
    ]
    for rel in rel_candidates:
        for base in bases:
            candidate = base / rel
            if candidate.is_file():
                return candidate
    return None


def read_png_dimensions(path: Path) -> tuple[int, int]:
    header = path.read_bytes()[:24]
    if len(header) < 24 or header[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"Not a PNG file: {path}")
    return struct.unpack(">II", header[16:24])


def data_uri_png(path: Path) -> str:
    encoded = base64.b64encode(path.read_bytes()).decode("ascii")
    return f"data:image/png;base64,{encoded}"


def compute_graph_placement(
    img_w: int, img_h: int, box_w: int, box_h: int, fill_ratio: float
) -> tuple[float, float, float, float]:
    """Compute (scaled_w, scaled_h, left, top) to center the unobstructed EN quest graph in a frame."""
    if img_w == 1366 and img_h == 768:
        # Calibrated against phase53/captures/EN-completion.png (graph bbox x=502..1094, y=139..651;
        # toast bottom y=85; sidebar right x=256; right rail x=1326; zoom bar top y=722).
        graph_w, graph_h = 592.0, 512.0
        cx, cy = 798.0, 395.0
    else:
        # Generic 16:9 FieldAtlas capture with pinned 254px sidebar and 38px right rail.
        graph_w, graph_h = img_w * 0.45, img_h * 0.64
        cx, cy = img_w * 0.58, img_h * 0.51

    scale = min((box_w * fill_ratio) / graph_w, (box_h * fill_ratio) / graph_h)
    sw = img_w * scale
    sh = img_h * scale
    left = (box_w * 0.5) - (cx * scale)
    top = (box_h * 0.5) - (cy * scale)
    return sw, sh, left, top


def build_github_social_html(
    wordmark_svg: str,
    shot_uri: str | None,
    shot_dims: tuple[int, int] | None,
    font_css: str,
) -> str:
    """1280x640 asymmetric editorial card: left active EN quest graph showcase, right brand masthead."""
    frame_w, frame_h = 716, 560
    if shot_uri and shot_dims:
        sw, sh, left, top = compute_graph_placement(
            shot_dims[0], shot_dims[1], frame_w, frame_h, fill_ratio=0.90
        )
        shot_tag = (
            f'<img class="shot" src="{shot_uri}" alt="Active English KnoxQuest quest graph" '
            f'width="{shot_dims[0]}" height="{shot_dims[1]}" '
            f'style="width:{sw:.1f}px;height:{sh:.1f}px;left:{left:.1f}px;top:{top:.1f}px;"/>'
        )
    else:
        shot_tag = '<div class="shot-fallback"></div>'

    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<style>
{font_css}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{
  width: 1280px;
  height: 640px;
  overflow: hidden;
  background: #0E1012;
  color: #ECEAE4;
  font-family: 'Instrument Sans', 'Segoe UI', Arial, sans-serif;
  -webkit-font-smoothing: antialiased;
}}
.card {{
  position: relative;
  width: 1280px;
  height: 640px;
  padding: 40px 48px 40px 44px;
  display: grid;
  grid-template-columns: {frame_w}px 1fr;
  gap: 44px;
  background: #0E1012;
}}
.stage {{
  position: relative;
  width: {frame_w}px;
  height: {frame_h}px;
  background: #0E1012;
  border: 1px solid #262B33;
  overflow: hidden;
}}
.shot {{
  position: absolute;
  display: block;
}}
.shot-fallback {{
  width: 100%;
  height: 100%;
  background: #15171A;
}}
.editorial {{
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 36px 0 28px 0;
}}
.top-group {{
  display: flex;
  flex-direction: column;
  gap: 24px;
}}
.wordmark {{
  width: 428px;
  margin-left: -14.2px;
}}
.wordmark svg {{
  display: block;
  width: 100%;
  height: auto;
}}
.desc {{
  color: #C6C9D0;
  font-size: 20px;
  font-weight: 400;
  line-height: 1.5;
  max-width: 410px;
}}
.bottom-group {{
  display: flex;
  flex-direction: column;
  gap: 8px;
}}
.meta-primary {{
  color: #ECEAE4;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.1px;
}}
.meta-secondary {{
  color: #9CA2AD;
  font-size: 14px;
  font-weight: 400;
  letter-spacing: 0.2px;
}}
</style>
</head>
<body>
  <div class="card">
    <div class="stage">{shot_tag}</div>
    <div class="editorial">
      <div class="top-group">
        <div class="wordmark">{wordmark_svg.strip()}</div>
        <div class="desc">Visual quest trees, co-op progression, and an in-game editor for Project&nbsp;Zomboid&nbsp;Build&nbsp;42.</div>
      </div>
      <div class="bottom-group">
        <div class="meta-primary">Project Zomboid Build 42</div>
        <div class="meta-secondary">Singleplayer &amp; Multiplayer &#160;·&#160; MIT</div>
      </div>
    </div>
  </div>
</body>
</html>"""


def build_workshop_poster_html(
    wordmark_svg: str,
    shot_uri: str | None,
    shot_dims: tuple[int, int] | None,
    font_css: str,
) -> str:
    """512x512 header-first Steam Workshop cover: bold lockup at top, crisp EN quest graph below."""
    frame_w, frame_h = 464, 348
    if shot_uri and shot_dims:
        sw, sh, left, top = compute_graph_placement(
            shot_dims[0], shot_dims[1], frame_w, frame_h, fill_ratio=0.94
        )
        hero_img = (
            f'<img class="hero-shot" src="{shot_uri}" alt="Active English KnoxQuest quest graph" '
            f'width="{shot_dims[0]}" height="{shot_dims[1]}" '
            f'style="width:{sw:.1f}px;height:{sh:.1f}px;left:{left:.1f}px;top:{top:.1f}px;"/>'
        )
    else:
        hero_img = '<div class="hero-fallback"></div>'

    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<style>
{font_css}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{
  width: 512px;
  height: 512px;
  overflow: hidden;
  background: #0E1012;
  color: #ECEAE4;
  font-family: 'Instrument Sans', 'Segoe UI', Arial, sans-serif;
  -webkit-font-smoothing: antialiased;
}}
.poster {{
  width: 512px;
  height: 512px;
  background: #0E1012;
  padding: 20px 24px 24px 24px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}}
.masthead {{
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}}
.wordmark {{
  width: 444px;
  margin-top: -12px;
  margin-bottom: -10px;
}}
.wordmark svg {{
  display: block;
  width: 100%;
  height: auto;
}}
.subtitle {{
  color: #C6C9D0;
  font-size: 16px;
  font-weight: 400;
  letter-spacing: 0.2px;
}}
.ui-frame {{
  position: relative;
  width: {frame_w}px;
  height: {frame_h}px;
  background: #0E1012;
  border: 1px solid #2A3038;
  overflow: hidden;
}}
.hero-shot {{
  position: absolute;
  display: block;
  image-rendering: -webkit-optimize-contrast;
}}
.hero-fallback {{
  width: 100%;
  height: 100%;
  background: #15171A;
}}
</style>
</head>
<body>
  <div class="poster">
    <div class="masthead">
      <div class="wordmark">{wordmark_svg.strip()}</div>
      <div class="subtitle">Visual Quest Trees &#160;·&#160; Build 42</div>
    </div>
    <div class="ui-frame">{hero_img}</div>
  </div>
</body>
</html>"""


def build_svg_wrapper_html(svg_markup: str, width: int, height: int, font_css: str) -> str:
    return (
        "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
        f"<style>{font_css}html,body{{margin:0;padding:0;width:{width}px;height:{height}px;"
        "overflow:hidden;background:#0E1012;}"
        f"svg{{display:block;width:{width}px;height:{height}px;}}</style>"
        f"</head><body>{svg_markup}</body></html>"
    )


def render_html_via_browser(
    browser: Path, html_markup: str, width: int, height: int, out_png: Path, scale: float = 1.0
) -> None:
    out_png.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="kq_brand_") as tmpdir:
        html_path = Path(tmpdir) / "render.html"
        profile_dir = Path(tmpdir) / "profile"
        html_path.write_text(html_markup, encoding="utf-8")
        cmd = [
            str(browser),
            "--headless=new",
            "--disable-gpu",
            "--hide-scrollbars",
            f"--force-device-scale-factor={scale}",
            "--no-first-run",
            "--no-default-browser-check",
            f"--user-data-dir={profile_dir}",
            f"--window-size={width},{height}",
            f"--screenshot={out_png}",
            html_path.as_uri(),
        ]
        proc = subprocess.run(cmd, capture_output=True, text=True, timeout=30, check=False)
        if proc.returncode != 0 or not out_png.is_file():
            raise RuntimeError(f"Browser render failed ({proc.returncode}): {proc.stderr.strip()}")


def render_scaled_thumb(browser: Path, poster_png: Path, size: int, out_png: Path) -> None:
    """Render an exact downsampled Steam Workshop grid thumbnail check (e.g. 268x268)."""
    uri = data_uri_png(poster_png)
    thumb_html = (
        "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
        f"<style>html,body{{margin:0;padding:0;width:{size}px;height:{size}px;overflow:hidden;background:#0E1012;}}"
        f"img{{display:block;width:{size}px;height:{size}px;}}</style></head>"
        f"<body><img src='{html.escape(uri, quote=True)}' width='{size}' height='{size}' alt='Workshop thumbnail'/></body></html>"
    )
    render_html_via_browser(browser, thumb_html, size, size, out_png)


def render_brand_previews(screenshot_arg: str | None, dump_html_dir: str | None = None) -> None:
    wordmark_svg = (ASSETS_DIR / "wordmark.svg").read_text(encoding="utf-8")
    banner_svg = (ASSETS_DIR / "github_banner.svg").read_text(encoding="utf-8")
    font_css = find_font_css()

    shot_path = resolve_screenshot(screenshot_arg)
    shot_uri = data_uri_png(shot_path) if shot_path is not None else None
    shot_dims = read_png_dimensions(shot_path) if shot_path is not None else None
    if shot_path is not None and shot_dims is not None:
        print(f"[Brand] Using active EN UI screenshot: {shot_path.name} ({shot_dims[0]}x{shot_dims[1]})")
    else:
        print("[Brand] Note: no local English screenshot found; rendering dark matte fallback frame.")

    banner_png = BRAND_OUT_DIR / "github_banner.png"
    social_png = BRAND_OUT_DIR / "github_social_1280x640.png"
    workshop_png = BRAND_OUT_DIR / "workshop_poster_512.png"
    thumb_png = BRAND_OUT_DIR / "workshop_thumb_268.png"

    pages = [
        ("github_banner.html", build_svg_wrapper_html(banner_svg, 1280, 360, font_css), 1280, 360, banner_png),
        ("github_social_1280x640.html", build_github_social_html(wordmark_svg, shot_uri, shot_dims, font_css), 1280, 640, social_png),
        ("workshop_poster_512.html", build_workshop_poster_html(wordmark_svg, shot_uri, shot_dims, font_css), 512, 512, workshop_png),
    ]

    if dump_html_dir:
        dpath = Path(dump_html_dir)
        dpath.mkdir(parents=True, exist_ok=True)
        for fname, markup, _, _, _ in pages:
            (dpath / fname).write_text(markup, encoding="utf-8")

    browser = find_headless_browser()
    if browser is None:
        raise RuntimeError(
            "No headless Chromium/Chrome/Edge browser found for rendering brand previews."
        )

    for _, markup, width, height, out_png in pages:
        render_html_via_browser(browser, markup, width, height, out_png)
    render_scaled_thumb(browser, workshop_png, 268, thumb_png)

    print(f"[Brand] Rendered via {browser.name}:")
    print(f"  - {banner_png} (1280x360)")
    print(f"  - {social_png} (1280x640)")
    print(f"  - {workshop_png} (512x512)")
    print(f"  - {thumb_png} (268x268)")


# ---------------------------------------------------------------------------
# Animated GIF89a Assembly (Pillow primary, pure-Python stdlib fallback)
# ---------------------------------------------------------------------------

def decode_rgb_png_stdlib(path: Path) -> tuple[int, int, bytes]:
    """Decode an 8-bit non-interlaced RGB/RGBA PNG using Python stdlib only."""
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"Not a PNG file: {path}")
    pos = 8
    width = height = bit_depth = color_type = 0
    idat = bytearray()
    while pos < len(data):
        length = struct.unpack(">I", data[pos : pos + 4])[0]
        ctype = data[pos + 4 : pos + 8]
        chunk_data = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk_data)
            if bit_depth != 8 or interlace != 0 or color_type not in (2, 6):
                raise ValueError(f"Unsupported PNG format ({bit_depth}-bit type {color_type}) in {path}")
        elif ctype == b"IDAT":
            idat.extend(chunk_data)
        elif ctype == b"IEND":
            break

    bpp = 3 if color_type == 2 else 4
    stride = width * bpp
    raw = zlib.decompress(bytes(idat))
    out = bytearray(height * stride)
    prev = bytearray(stride)
    idx = 0
    for y in range(height):
        filt = raw[idx]
        idx += 1
        row = bytearray(raw[idx : idx + stride])
        idx += stride
        if filt == 1:
            for i in range(bpp, stride):
                row[i] = (row[i] + row[i - bpp]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                row[i] = (row[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(bpp):
                row[i] = (row[i] + (prev[i] >> 1)) & 0xFF
            for i in range(bpp, stride):
                row[i] = (row[i] + ((row[i - bpp] + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa = abs(p - a)
                pb = abs(p - b)
                pc = abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[i] = (row[i] + pr) & 0xFF
        elif filt != 0:
            raise ValueError(f"Unknown PNG filter {filt}")
        out[y * stride : (y + 1) * stride] = row
        prev = row

    if bpp == 4:
        rgb = bytearray(width * height * 3)
        rgb[0::3] = out[0::4]
        rgb[1::3] = out[1::4]
        rgb[2::3] = out[2::4]
        return width, height, bytes(rgb)
    return width, height, bytes(out)


def build_tactical_palette_and_lut() -> tuple[bytes, bytes]:
    """256-color palette tailored to knox_native + uniform 6x6x6 cube with 12-bit LUT."""
    signature = [
        (0x0E, 0x10, 0x12), (0x15, 0x17, 0x1A), (0x16, 0x19, 0x1D), (0x29, 0x2C, 0x30),
        (0x0A, 0x0C, 0x0E), (0x3A, 0x3D, 0x42), (0x80, 0x83, 0x87), (0xF1, 0xF0, 0xEB),
        (0xD0, 0xCF, 0xCA), (0xAF, 0xB2, 0xB6), (0xDF, 0xCA, 0x82), (0xE5, 0xB8, 0x75),
        (0xA1, 0xC7, 0xA1), (0xF1, 0xBC, 0x76), (0x81, 0xC9, 0xEA), (0x78, 0x7D, 0x82),
        (0x69, 0xB8, 0x86), (0x20, 0x23, 0x28), (0x4D, 0x51, 0x57), (0x9C, 0x8E, 0x5F),
        (0x6C, 0x64, 0x46), (0x46, 0x42, 0x30), (0x57, 0x73, 0x58), (0x4A, 0x72, 0x87),
        (0xB8, 0x91, 0x5E), (0x7D, 0x62, 0x40), (0x1B, 0x1E, 0x23), (0x32, 0x36, 0x3B),
        (0x5B, 0x60, 0x66), (0x96, 0x99, 0x9D), (0xC0, 0xC2, 0xC4), (0x04, 0x05, 0x07),
        (0x23, 0x28, 0x2E), (0x34, 0x49, 0x56), (0x5B, 0x8D, 0xA6), (0x70, 0x99, 0x73),
        (0x88, 0xB0, 0x8A), (0xCE, 0xA3, 0x67), (0xE0, 0xC3, 0x86), (0x12, 0x14, 0x17),
    ]
    colors: list[tuple[int, int, int]] = list(signature)
    levels = (0, 51, 102, 153, 204, 255)
    for r in levels:
        for g in levels:
            for b in levels:
                colors.append((r, g, b))
    colors = colors[:256]
    palette = bytearray()
    for r, g, b in colors:
        palette.extend((r, g, b))

    lut = bytearray(4096)
    for r4 in range(16):
        r = (r4 << 4) | r4
        for g4 in range(16):
            g = (g4 << 4) | g4
            for b4 in range(16):
                b = (b4 << 4) | b4
                best_i = 0
                best_d = 1 << 30
                for i, (pr, pg, pb) in enumerate(colors):
                    dr = r - pr
                    dg = g - pg
                    db = b - pb
                    d = dr * dr + dg * dg + db * db
                    if d < best_d:
                        best_d = d
                        best_i = i
                        if d == 0:
                            break
                lut[(r4 << 8) | (g4 << 4) | b4] = best_i
    return bytes(palette), bytes(lut)


def lzw_encode_gif(indices: bytes, min_code_size: int = 8) -> bytes:
    """Standard GIF89a variable-width LZW encoder returning length-prefixed sub-blocks."""
    clear_code = 1 << min_code_size
    eoi_code = clear_code + 1
    next_code = eoi_code + 1
    code_size = min_code_size + 1
    max_code = (1 << code_size) - 1

    out_bytes = bytearray()
    bit_buf = 0
    bit_count = 0

    def emit(code: int) -> None:
        nonlocal bit_buf, bit_count
        bit_buf |= code << bit_count
        bit_count += code_size
        while bit_count >= 8:
            out_bytes.append(bit_buf & 0xFF)
            bit_buf >>= 8
            bit_count -= 8

    emit(clear_code)
    table: dict[int, int] = {}
    prefix = indices[0]
    for sym in indices[1:]:
        key = (prefix << 8) | sym
        found = table.get(key)
        if found is not None:
            prefix = found
        else:
            emit(prefix)
            if next_code < 4096:
                table[key] = next_code
                next_code += 1
                if next_code - 1 > max_code and code_size < 12:
                    code_size += 1
                    max_code = (1 << code_size) - 1
            else:
                emit(clear_code)
                table.clear()
                code_size = min_code_size + 1
                max_code = (1 << code_size) - 1
                next_code = eoi_code + 1
            prefix = sym

    emit(prefix)
    emit(eoi_code)
    if bit_count > 0:
        out_bytes.append(bit_buf & 0xFF)

    blocks = bytearray()
    blocks.append(min_code_size)
    pos = 0
    total = len(out_bytes)
    while pos < total:
        n = min(255, total - pos)
        blocks.append(n)
        blocks.extend(out_bytes[pos : pos + n])
        pos += n
    blocks.append(0)
    return bytes(blocks)


def assemble_motion_gif(frames_dir: Path, out_gif: Path, fps: int = 30) -> bool:
    frame_paths = sorted(frames_dir.glob("frame_*.png"))
    if not frame_paths:
        print(f"[GIF] No frames found in {frames_dir}; skipping motion_demo.gif.")
        return False

    out_gif.parent.mkdir(parents=True, exist_ok=True)
    delay_ms = max(20, round(1000 / fps))

    try:
        from PIL import Image  # type: ignore

        imgs = [Image.open(p).convert("RGB").quantize(colors=256, method=Image.Quantize.MEDIANCUT) for p in frame_paths]
        imgs[0].save(
            out_gif,
            save_all=True,
            append_images=imgs[1:],
            duration=delay_ms,
            loop=0,
            optimize=True,
        )
        print(f"[GIF] Assembled via Pillow: {out_gif} ({len(frame_paths)} frames @ {fps} fps)")
        return True
    except ImportError:
        pass

    palette, lut = build_tactical_palette_and_lut()
    delay_cs = max(2, round(100 / fps))
    first_w, first_h, first_rgb = decode_rgb_png_stdlib(frame_paths[0])

    def map_frame(rgb: bytes) -> bytes:
        n = len(rgb) // 3
        out = bytearray(n)
        mv = memoryview(rgb)
        r_slice = mv[0::3]
        g_slice = mv[1::3]
        b_slice = mv[2::3]
        for i in range(n):
            out[i] = lut[((r_slice[i] & 0xF0) << 4) | (g_slice[i] & 0xF0) | (b_slice[i] >> 4)]
        return bytes(out)

    gif = bytearray()
    gif.extend(b"GIF89a")
    gif.extend(struct.pack("<HHBBB", first_w, first_h, 0xF7, 0, 0))
    gif.extend(palette)
    gif.extend(b"\x21\xFF\x0BNETSCAPE2.0\x03\x01\x00\x00\x00")

    prev_idx: bytes | None = None
    for idx_num, fpath in enumerate(frame_paths):
        w, h, rgb = (first_w, first_h, first_rgb) if idx_num == 0 else decode_rgb_png_stdlib(fpath)
        cur_idx = map_frame(rgb)
        if prev_idx is None:
            x0, y0, x1, y1 = 0, 0, w, h
            patch = cur_idx
        else:
            y0 = h
            y1 = 0
            for y in range(h):
                row_s = y * w
                row_e = row_s + w
                if cur_idx[row_s:row_e] != prev_idx[row_s:row_e]:
                    if y < y0:
                        y0 = y
                    y1 = y + 1
            if y1 <= y0:
                x0, y0, x1, y1 = 0, 0, 1, 1
                patch = cur_idx[0:1]
            else:
                x0, x1 = 0, w
                patch = cur_idx[y0 * w : y1 * w]

        gif.extend(struct.pack("<BBBBHB", 0x21, 0xF9, 4, 0x04, delay_cs, 0))
        gif.append(0x00)
        gif.extend(struct.pack("<BHHHHB", 0x2C, x0, y0, x1 - x0, y1 - y0, 0x00))
        gif.extend(lzw_encode_gif(patch, 8))
        prev_idx = cur_idx

    gif.append(0x3B)
    out_gif.write_bytes(bytes(gif))
    print(f"[GIF] Assembled via pure-Python stdlib GIF89a: {out_gif} ({len(frame_paths)} frames @ ~{fps} fps, {len(gif):,} bytes)")
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description="Render KnoxQuest brand previews and motion_demo.gif.")
    parser.add_argument("--screenshot", default=None, help="Path to an English KnoxQuest PNG screenshot for cover compositing.")
    parser.add_argument("--dump-html", default=None, help="Optional directory to write intermediate HTML for slop_lint inspection.")
    parser.add_argument("--skip-brand", action="store_true", help="Skip banner, Workshop poster, and GitHub social PNGs.")
    parser.add_argument("--skip-gif", action="store_true", help="Skip motion_demo.gif assembly.")
    parser.add_argument("--fps", type=int, default=30, help="Target FPS for motion_demo.gif (default: 30).")
    args = parser.parse_args()

    if not args.skip_brand:
        render_brand_previews(args.screenshot, dump_html_dir=args.dump_html)
    if not args.skip_gif:
        assemble_motion_gif(FRAMES_DIR, MOTION_LAB_DIR / "motion_demo.gif", fps=args.fps)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
