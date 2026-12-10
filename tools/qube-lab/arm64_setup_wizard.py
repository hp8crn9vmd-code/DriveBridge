"""Identify reviewed controls in a fresh, offline Android setup VM."""

import csv
from io import BytesIO
import re
import subprocess

from PIL import Image, ImageOps


def _read_label(frame, box):
    area = frame.crop(box).convert("L")
    if area.getpixel((0, 0)) < 128:
        area = ImageOps.invert(area)
    area = ImageOps.autocontrast(area).resize(
        (area.width * 3, area.height * 3), Image.Resampling.LANCZOS
    )
    png = BytesIO()
    ImageOps.expand(area, border=20, fill=255).save(png, "PNG")
    result = subprocess.run(
        ["tesseract", "stdin", "stdout", "--psm", "7", "tsv"],
        input=png.getvalue(), capture_output=True, check=True, timeout=10,
    )
    words = []
    bounds = []
    for token in csv.DictReader(result.stdout.decode().splitlines(), delimiter="\t"):
        word = re.sub(r"[^a-zA-Z]", "", token["text"]).lower()
        if word:
            if float(token["conf"]) < 70:
                return "", None
            words.append(word)
            left, top, width, height = (int(token[field]) for field in ("left", "top", "width", "height"))
            bounds.append((left, top, left + width, top + height))
    if not bounds:
        return "", None
    x = (min(b[0] for b in bounds) + max(b[2] for b in bounds)) / 2
    y = (min(b[1] for b in bounds) + max(b[3] for b in bounds)) / 2
    return " ".join(words), (round(box[0] + (x - 20) / 3), round(box[1] + (y - 20) / 3))


def _label(frame, box):
    return _read_label(frame, box)[0]


def _footer(frame, label):
    targets = []
    for y in (frame.height - 68, frame.height - 36):
        if _label(frame, (920, y - 18, 986, y + 18)) == label:
            targets.append((954, y))
    return targets[0] if len(targets) == 1 else None


def reviewed_system_wait_control(frame):
    if frame.size != (1280, 800) or frame.mode != "RGB":
        return None
    titles = {
        "process system isnt responding": "system_process",
        "system ui isnt responding": "systemui",
        # The capital I was read as a lowercase l in artifact 16369938038.
        "system ul isnt responding": "systemui",
    }
    for offset in (-16, 0, 16, 32):
        title = _label(frame, (382, 330 + offset, 730, 369 + offset))
        if title not in titles or _label(frame, (435, 382 + offset, 545, 423 + offset)) != "close app":
            continue
        label, target = _read_label(frame, (435, 427 + offset, 520, 476 + offset))
        if label == "wait":
            return titles[title], *target
    return None


def reviewed_setup_control(frame, step):
    """Supply one control location or a tutorial swipe for the expected page."""
    if frame.size not in ((1280, 720), (1280, 800)) or frame.mode != "RGB":
        return None
    height = frame.height
    if step == "tutorial":
        if _label(frame, (512, height - 85, 757, height - 21)) == "swipe up to go home":
            return (640, height - 10), (640, height // 2)
        return None

    if step == "lock-confirmation":
        # This confirmation is handled only after the normal Not now action in
        # the disposable initial setup. An existing lock is outside this flow.
        for offset in (0, 40):
            if _label(frame, (366, 285 + offset, 650, 349 + offset)) == "skip screen lock":
                label, target = _read_label(frame, (795, 391 + offset, 915, 461 + offset))
                if label == "skip anyway":
                    return target, None
        return None

    title = _label(frame, (32, 103, 590, 170))
    reviewed = {
        "location": ("location services", (681, 116, 950, 153), "use location", "next"),
        "features": ("lineageos features", (681, 116, 985, 152), "contribute diagnostic data", "next"),
        "theme": ("theme", (33, 164, 650, 209),
                  "dark theme uses a black background to help keep battery alive longer on", "next"),
        "navigation": ("navigation", (32, 168, 614, 211), "choose preferred navigation method", "finish"),
    }
    if step == "protect" and title == "protect your device":
        label, target = _read_label(frame, (676, 275, 822, 349))
        if label == "not now":
            return target, None
        return None
    if step not in reviewed or title != reviewed[step][0]:
        return None
    _, detail_box, detail_text, action = reviewed[step]
    if _label(frame, detail_box) != detail_text:
        return None
    result = _footer(frame, action)
    return (result, None) if result else None
