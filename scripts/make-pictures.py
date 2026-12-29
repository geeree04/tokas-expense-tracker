"""Puts the pictures from the screen tests side by side for the README.

Run the tests first:  ./gradlew :screens:jvmTest
Needs Pillow:         pip install pillow
"""

from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
DRAWN = ROOT / "screens/build/look"
GAP = 36
CORNER = 56
PICTURES = {
    "home": ["home-14-00", "home-18-40", "home-19-08", "home-21-00"],
    "add": ["add-14-00", "add-18-40", "add-21-00"],
    "plan": ["plan-14-00", "plan-18-40", "plan-21-00"],
    "receipt": ["add-photo-14-00", "add-photo-21-00"],
    "voice": ["voice-14-00", "voice-21-00"],
    "notices": ["notices-14-00", "notices-21-00"],
    "statement": ["statement-14-00", "statement-21-00"],
    "month-end": ["month-end-14-00", "month-end-21-00"],
    "inbox": ["inbox-14-00", "inbox-18-40", "inbox-21-00"],
    "lock": ["lock-14-00", "lock-18-40", "lock-21-00"],
    "ask": ["ask-answer", "ask-unknown"],
    "wide": ["wide-home-14-00", "wide-home-21-00"],
    "backup": ["backup-home-14-00", "backup-home-21-00"],
    "months": ["months-14-00", "months-21-00"],
}


def side_by_side(names: list[str]) -> Image.Image:
    screens = [Image.open(DRAWN / f"{name}.png").convert("RGB") for name in names]
    width = sum(screen.width for screen in screens) + GAP * (len(screens) - 1)
    page = Image.new("RGBA", (width, max(screen.height for screen in screens)))
    x = 0
    for screen in screens:
        mask = Image.new("L", screen.size)
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, *screen.size), CORNER, fill=255)
        page.paste(screen, (x, 0), mask)
        x += screen.width + GAP
    return page.resize((page.width // 2, page.height // 2), Image.Resampling.LANCZOS)


for name, screens in PICTURES.items():
    (ROOT / "docs").mkdir(exist_ok=True)
    side_by_side(screens).save(ROOT / "docs" / f"{name}.png")
