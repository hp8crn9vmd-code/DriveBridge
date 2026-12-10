"""Identify reviewed controls in a fresh, offline Android setup VM."""

import csv
from io import BytesIO
import hashlib
import os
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
    # Native run 21 showed a compact System UI dialog over Welcome. Its
    # middle text joined in OCR, so require all three reviewed regions.
    modal = ((385, 331, 665, 367), (433, 385, 534, 417), (432, 430, 513, 463))
    if tuple(_fingerprint(frame, box) for box in modal) == (
        "1e29323d6c281d98679863da85f886f89fba93e90f64313afa007dcc704617c8",
        "c9a4df29041833fc9541b0bb81b2c056a0030c169946850459ed5883a766ae24",
        "08a81aae10fef9a3871ef299dec20f042c4eccc60a95f6fcac3cafb5a1892b97",
    ):
        return "systemui", 464, 449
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


def _fingerprint(frame, box):
    return hashlib.sha256(frame.crop(box).tobytes()).hexdigest()


def _reviewed_full_width_next(frame, pointer_variant):
    # Native runs 16, 18 and 19 exposed two footer placements with the same
    # rendering. Compare the whole button relative to each reviewed center.
    accepted = ("1a0cd2b82d7573daaf08bd8efbc6ec34d92a91f17a85e8e5e105dc13ff210e00", pointer_variant)
    matches = [(954, y) for y in (732, 764)
               if _fingerprint(frame, (676, y - 64, 1232, y + 28)) in accepted]
    return matches[0] if len(matches) == 1 else None


def reviewed_location_target(frame):
    # Native run 16: the single full-width Next button follows Restore Skip.
    # Require the reviewed heading, both service labels and complete button.
    if frame.size != (1280, 800) or frame.mode != "RGB":
        return None
    regions = ((40,103,455,161), (45,168,610,223),
               (681,116,950,153), (681,207,980,244))
    if tuple(_fingerprint(frame, box) for box in regions) != (
        "691e6546a7912361a110a95674e43990b91cb6ddde70f97f93804fd950792ce0",
        "3658ad20f284e2d0d56a13f8f6b0b7afb29e26fd2301c85cd84e80c97d7ae489",
        "bf2ebeba7beab32b05e5062c12fdc3f2f795783fc4b98b783ddb18424c81a541",
        "2d545ef6b33ce359799324d5c690a0da1cf97634466aec397f0c73a4dda342c9",
    ):
        return None
    # Run 16 also captured the same button with the previous Restore pointer
    # visible on its left side. Both captures retain the complete Next label.
    return _reviewed_full_width_next(frame, "da83e86211a7bfce396f6a040bdf6047258b953692f0bbdfc0130717bf045348")


def reviewed_setup_control(frame, step):
    """Supply one control location or a tutorial swipe for the expected page."""
    if frame.size not in ((1280, 720), (1280, 800)) or frame.mode != "RGB":
        return None
    height = frame.height
    if step == "location":
        target = reviewed_location_target(frame)
        return (target, None) if target is not None else None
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
    if step == "features" and height == 800:
        if title != "lineageos features" or _label(frame, (681, 117, 920, 147)) != "contribute diagnostic data":
            return None
        # Run 18 produced the same Next footer with and without the pointer.
        target = _reviewed_full_width_next(frame, "883a19e94cfd04d4d8ab58b32ea9e798c87388ad13b1cda8bf5232596febe7c7")
        return (target, None) if target is not None else None
    reviewed = {
        "features": ("lineageos features", (681, 116, 985, 152), "contribute diagnostic data", "next"),
        "theme": ("theme", (33, 164, 650, 209),
                  "dark theme uses a black background to help keep battery alive longer on", "next"),
        "navigation": ("navigation", (32, 168, 614, 211), "choose preferred navigation method", "finish"),
    }
    if step == "protect":
        if height == 800 and _label(frame, (40, 94, 485, 145)) == "protect your phone":
            # The native phone layout uses an earlier heading and shorter rows.
            rows = ((735, 120, 820, 150), (735, 176, 803, 204), (735, 231, 840, 261))
            if tuple(_label(frame, box) for box in rows) != ("pattern", "pin", "password"):
                return None
            label, target = _read_label(frame, (676, 283, 805, 320))
        elif title == "protect your device":
            label, target = _read_label(frame, (676, 275, 822, 349))
        else:
            return None
        return (target, None) if label == "not now" else None
    if step not in reviewed or title != reviewed[step][0]:
        return None
    _, detail_box, detail_text, action = reviewed[step]
    if _label(frame, detail_box) != detail_text:
        return None
    result = _footer(frame, action)
    return (result, None) if result else None


def reviewed_home_settings_target(frame):
    """Match the reviewed guest desktop and its Settings dock icon."""
    if frame.size not in ((1280, 720), (1280, 800)) or frame.mode != "RGB":
        return None
    height = frame.height
    if _fingerprint(frame, (60, 43, 118, 113)) != "1a4cbd364c0fd423a67bc1bbf834acec1736864c5ff96592d4f590b64da0d2a5":
        return None
    if _fingerprint(frame, (500, height - 57, 900, height - 1)) != "4b7ec66e81e5c6c7893d7932c18c96c3628fc149944f17eca072b69f86df04ba":
        return None
    return (858, height - 28)


def reviewed_settings_screen(frame):
    """Require visible Settings content after the verified guest tap."""
    if frame.size not in ((1280, 720), (1280, 800)) or frame.mode != "RGB":
        return False
    png = BytesIO()
    frame.save(png, "PNG")
    result = subprocess.run(
        ["tesseract", "stdin", "stdout", "--psm", "11"], input=png.getvalue(),
        capture_output=True, check=True, timeout=15,
        env={**os.environ, "OMP_THREAD_LIMIT": "1"},
    )
    text = " ".join(re.findall(r"[a-z]+", result.stdout.decode().lower()))
    return all(label in text for label in ("search settings", "network internet", "connected devices", "notifications"))
