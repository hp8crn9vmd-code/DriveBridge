"""Classify framebuffer change without mistaking a local pointer for page progress."""
from PIL import ImageChops


def visual_change(before, after, target):
    if before.size != after.size or before.mode != "RGB" or after.mode != "RGB":
        return "capture_geometry_changed"
    x, y = target
    w, h = before.size
    if type(x) is not int or type(y) is not int or not (0 <= x < w and 0 <= y < h):
        raise ValueError("Invalid reviewed pointer target")
    box = ImageChops.difference(before, after).getbbox()
    if box is None:
        return "unchanged"
    # In native run 14, the only differences at 3 and 10 seconds were
    # within (802,721)-(826,745) around the (813,732) Skip target.
    # A conservative 24px radius classifies local changes as inconclusive,
    # not proof of input delivery or a successful setup transition.
    if (box[0] >= max(0, x-24) and box[1] >= max(0, y-24)
            and box[2] <= min(w, x+25) and box[3] <= min(h, y+25)):
        return "pointer_local_change_only"
    return "content_changed_outside_pointer"


def restore_retry_state(attempt, same_page_matched, change):
    """At 30s, a local cursor change cannot establish a successful departure."""
    if attempt not in (1, 2):
        raise ValueError("Unexpected Restore attempt")
    if same_page_matched or change in ("unchanged", "pointer_local_change_only"):
        return "retry_pending" if attempt == 1 else "reviewed_control_stalled"
    # An unrecognized screen is not proof of successful Android setup.
    return "input_sent_visual_review_required"
