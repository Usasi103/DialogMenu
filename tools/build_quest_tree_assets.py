"""Generate quest-tree circular frames (27x27), modular connector tiles (9x9),
mystery question icon (16x16), and compile fonts/metrics for DialogMenu.
Vanilla item/block icons are referenced directly from the client JAR (never copied)."""
import io
import json
import math
import os
import sys
import zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
DESIGN_DIR = ROOT / "design" / "original-ui" / "quest-tree"
OUT_TEX = ROOT / "resourcepack" / "assets" / "dialogmenu_dialogue" / "textures" / "ui"
OUT_FONT = ROOT / "resourcepack" / "assets" / "dialogmenu_dialogue" / "font"
OUT_PROPS = ROOT / "src" / "main" / "resources" / "quest-tree-skins.properties"


def hex_rgba(h: str, a: int = 255) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def make_node_frame(palette: dict[str, str], size: int = 27) -> Image.Image:
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    cx = (size - 1) / 2.0
    cy = (size - 1) / 2.0

    c_outer = hex_rgba(palette["outer"])
    c_ring_hi = hex_rgba(palette["ring_hi"])
    c_ring_mid = hex_rgba(palette["ring_mid"])
    c_ring_lo = hex_rgba(palette["ring_lo"])
    c_rim_hi = hex_rgba(palette["rim_hi"])
    c_rim_lo = hex_rgba(palette["rim_lo"])
    c_bg_hi = hex_rgba(palette["bg_hi"])
    c_bg_mid = hex_rgba(palette["bg_mid"])
    c_bg_lo = hex_rgba(palette["bg_lo"])

    for y in range(size):
        for x in range(size):
            dx = x - cx
            dy = y - cy
            d = math.hypot(dx, dy)
            light = -(dx + dy) / max(d * 1.414, 1e-6)

            if d > 13.25:
                continue
            elif d > 12.25:
                px[x, y] = c_outer
            elif d > 10.15:
                if light > 0.35:
                    px[x, y] = c_ring_hi
                elif light < -0.35:
                    px[x, y] = c_ring_lo
                else:
                    px[x, y] = c_ring_mid
            elif d >= 8.95:
                px[x, y] = c_rim_hi if light > -0.2 else c_rim_lo
            else:
                if d > 8.1 and light < -0.1:
                    px[x, y] = c_bg_lo
                elif dx + dy < -3.0:
                    px[x, y] = c_bg_hi
                elif dx + dy > 4.0:
                    px[x, y] = c_bg_lo
                else:
                    px[x, y] = c_bg_mid
    return img


def make_connector_tile(dirs: str, lit: bool) -> Image.Image:
    img = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    px = img.load()
    if lit:
        outline = hex_rgba("#1A2622")
        edge = hex_rgba("#469B56")
        core = hex_rgba("#9AE68B")
    else:
        outline = hex_rgba("#171A21")
        edge = hex_rgba("#3E4654")
        core = hex_rgba("#5C6678")

    mask = [[0] * 9 for _ in range(9)]

    def paint_segment(x0: int, y0: int, x1: int, y1: int) -> None:
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for x in range(min(x0, x1), max(x0, x1) + 1):
                for dy in range(-2, 3):
                    for dx in range(-2, 3):
                        nx, ny = x + dx, y + dy
                        if 0 <= nx < 9 and 0 <= ny < 9:
                            dist = max(abs(dx), abs(dy))
                            val = 3 if dist == 0 else (2 if dist == 1 else 1)
                            if val > mask[ny][nx]:
                                mask[ny][nx] = val

    if dirs:
        paint_segment(4, 4, 4, 4)
    if "U" in dirs:
        paint_segment(4, 0, 4, 4)
    if "D" in dirs:
        paint_segment(4, 4, 4, 8)
    if "L" in dirs:
        paint_segment(0, 4, 4, 4)
    if "R" in dirs:
        paint_segment(4, 4, 8, 4)

    for y in range(9):
        for x in range(9):
            m = mask[y][x]
            if m == 1:
                px[x, y] = outline
            elif m == 2:
                px[x, y] = edge
            elif m == 3:
                px[x, y] = core
    return img


def make_question_icon() -> Image.Image:
    """Crisp 16x16 pixel-art mystery question mark icon for locked future quests."""
    pattern = [
        "................",
        ".....oooooo.....",
        "....oHHHHHHo....",
        "...oHHMMMMHHo...",
        "...oHMooooMHo...",
        "...oHo....oHo...",
        "....o....oMHo...",
        "........oMHo....",
        ".......oMHo.....",
        ".......oMo......",
        ".......oMo......",
        "........o.......",
        ".......ooo......",
        "......oHMHo.....",
        ".......ooo......",
        "................",
    ]
    colors = {
        ".": (0, 0, 0, 0),
        "o": hex_rgba("#14171D"),
        "H": hex_rgba("#DCE4EE"),
        "M": hex_rgba("#9BA6B8"),
    }
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(pattern):
        for x, ch in enumerate(row):
            px[x, y] = colors[ch]
    return img


def bitmap_advance(img: Image.Image, x0: int, y0: int, w: int, h: int, target_h: int) -> int:
    ink_right = 0
    for x in range(w):
        for y in range(h):
            if img.getpixel((x0 + x, y0 + y))[3] != 0:
                ink_right = x + 1
    return math.floor(ink_right * target_h / h + 0.5) + 1


PALETTES = {
    "completed": {
        "outer": "#17361E",
        "ring_hi": "#78E874",
        "ring_mid": "#4CC453",
        "ring_lo": "#2F8C3B",
        "rim_hi": "#F4F8F4",
        "rim_lo": "#C8D6CC",
        "bg_hi": "#2E3733",
        "bg_mid": "#222926",
        "bg_lo": "#181D1B",
    },
    "active": {
        "outer": "#3D240B",
        "ring_hi": "#FFD466",
        "ring_mid": "#F2A52C",
        "ring_lo": "#BF7015",
        "rim_hi": "#FFF8EC",
        "rim_lo": "#DFCBB2",
        "bg_hi": "#3A332A",
        "bg_mid": "#2A251F",
        "bg_lo": "#1E1A16",
    },
    "available": {
        "outer": "#132945",
        "ring_hi": "#7CC0FF",
        "ring_mid": "#4A94E8",
        "ring_lo": "#2B62AE",
        "rim_hi": "#F0F6FF",
        "rim_lo": "#C2D2E6",
        "bg_hi": "#2B3442",
        "bg_mid": "#202732",
        "bg_lo": "#161B24",
    },
    "locked": {
        "outer": "#1B1E24",
        "ring_hi": "#8D96A3",
        "ring_mid": "#68707D",
        "ring_lo": "#464C57",
        "rim_hi": "#C8CFD9",
        "rim_lo": "#8C94A1",
        "bg_hi": "#2A2D33",
        "bg_mid": "#1F2227",
        "bg_lo": "#16181C",
    },
}

CONNECTORS = [
    ("v", "UD"),
    ("h", "LR"),
    ("tl", "DR"),
    ("tr", "DL"),
    ("bl", "UR"),
    ("br", "UL"),
    ("td", "DLR"),
    ("tu", "ULR"),
    ("tlr", "UDR"),
    ("trl", "UDL"),
    ("x", "UDLR"),
]

VANILLA_ICONS = [
    ("oak_sapling", "block/oak_sapling"),
    ("oak_log", "block/oak_log"),
    ("cobblestone", "block/cobblestone"),
    ("bricks", "block/bricks"),
    ("wheat", "item/wheat"),
    ("bread", "item/bread"),
    ("coal", "item/coal"),
    ("iron_sword", "item/iron_sword"),
    ("iron_ingot", "item/iron_ingot"),
    ("gold_ingot", "item/gold_ingot"),
    ("compass", "item/compass_16"),
    ("fishing_rod", "item/fishing_rod"),
    ("diamond_chestplate", "item/diamond_chestplate"),
    ("nether_star", "item/nether_star"),
    ("book", "item/book"),
    ("experience_bottle", "item/experience_bottle"),
]


def main() -> None:
    client_jar = Path(
        sys.argv[1]
        if len(sys.argv) > 1
        else Path(os.environ["LOCALAPPDATA"]) / "TorakaSelfdev" / "fullscreen-client-26.4" / "client.jar"
    )
    DESIGN_DIR.mkdir(parents=True, exist_ok=True)
    OUT_TEX.mkdir(parents=True, exist_ok=True)
    OUT_FONT.mkdir(parents=True, exist_ok=True)

    ui_providers = []
    metrics_lines = []
    cp = 0xE000

    # 1. Four 27x27 circular node frames packed into a 4x1 horizontal strip (108x27)
    frame_names = list(PALETTES.keys())
    frame_sheet = Image.new("RGBA", (27 * len(frame_names), 27), (0, 0, 0, 0))
    frame_chars = []
    for i, name in enumerate(frame_names):
        im = make_node_frame(PALETTES[name], 27)
        im.save(DESIGN_DIR / f"quest-tree-{name}.png")
        frame_sheet.paste(im, (i * 27, 0))
        adv = bitmap_advance(im, 0, 0, 27, 27, 27)
        frame_chars.append(chr(cp))
        metrics_lines.append(f"quest-tree-{name}={cp},27,3,1,{adv}\n")
        cp += 1
    frame_sheet.save(OUT_TEX / "quest_tree_nodes.png")
    ui_providers.append(
        {
            "type": "bitmap",
            "file": "dialogmenu_dialogue:ui/quest_tree_nodes.png",
            "height": 27,
            "ascent": 7,
            "chars": ["".join(frame_chars)],
        }
    )

    # 2. Modular 9x9 connector tiles packed into 11x2 sheet (99x18): row 0 = lit, row 1 = dim
    line_sheet = Image.new("RGBA", (9 * len(CONNECTORS), 18), (0, 0, 0, 0))
    lit_chars = []
    dim_chars = []
    for i, (code, dirs) in enumerate(CONNECTORS):
        lit_im = make_connector_tile(dirs, True)
        dim_im = make_connector_tile(dirs, False)
        lit_im.save(DESIGN_DIR / f"quest-tree-line-{code}.png")
        dim_im.save(DESIGN_DIR / f"quest-tree-dim-{code}.png")
        line_sheet.paste(lit_im, (i * 9, 0))
        line_sheet.paste(dim_im, (i * 9, 9))
        lit_adv = bitmap_advance(lit_im, 0, 0, 9, 9, 9)
        lit_chars.append(chr(cp))
        metrics_lines.append(f"quest-tree-line-{code}={cp},9,1,1,{lit_adv}\n")
        cp += 1
    for i, (code, _) in enumerate(CONNECTORS):
        dim_adv = bitmap_advance(line_sheet, i * 9, 9, 9, 9, 9)
        dim_chars.append(chr(cp))
        metrics_lines.append(f"quest-tree-dim-{code}={cp},9,1,1,{dim_adv}\n")
        cp += 1
    line_sheet.save(OUT_TEX / "quest_tree_lines.png")
    ui_providers.append(
        {
            "type": "bitmap",
            "file": "dialogmenu_dialogue:ui/quest_tree_lines.png",
            "height": 9,
            "ascent": 7,
            "chars": ["".join(lit_chars), "".join(dim_chars)],
        }
    )

    (OUT_FONT / "quest_tree_ui.json").write_text(
        json.dumps({"providers": ui_providers}, indent=2) + "\n", encoding="utf-8"
    )

    # 3. 16x16 Quest-tree node icons (height=16, ascent=2 -> centered inside 27x27 frame on same row)
    icon_providers = []
    icp = 0xE000

    # Custom mystery question mark icon
    q_im = make_question_icon()
    q_im.save(DESIGN_DIR / "quest-tree-question.png")
    q_im.save(OUT_TEX / "quest_tree_question.png")
    q_adv = bitmap_advance(q_im, 0, 0, 16, 16, 16)
    icon_providers.append(
        {
            "type": "bitmap",
            "file": "dialogmenu_dialogue:ui/quest_tree_question.png",
            "height": 16,
            "ascent": 2,
            "chars": [chr(icp)],
        }
    )
    metrics_lines.append(f"quest-tree-icon-question={icp},16,2,1,{q_adv}\n")
    icp += 1

    with zipfile.ZipFile(client_jar, "r") as zf:
        for name, tex in VANILLA_ICONS:
            im = Image.open(io.BytesIO(zf.read(f"assets/minecraft/textures/{tex}.png"))).convert("RGBA")
            adv = bitmap_advance(im, 0, 0, im.width, im.height, 16)
            icon_providers.append(
                {
                    "type": "bitmap",
                    "file": f"minecraft:{tex}.png",
                    "height": 16,
                    "ascent": 2,
                    "chars": [chr(icp)],
                }
            )
            metrics_lines.append(f"quest-tree-icon-{name}={icp},16,2,1,{adv}\n")
            icp += 1

    (OUT_FONT / "quest_tree_icons.json").write_text(
        json.dumps({"providers": icon_providers}, indent=2) + "\n", encoding="utf-8"
    )
    OUT_PROPS.write_text("".join(metrics_lines), encoding="utf-8")
    print(f"Compiled quest-tree assets: {len(metrics_lines)} skins -> {OUT_PROPS}")


if __name__ == "__main__":
    main()
