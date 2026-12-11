"""Unit tests for field_compare.py using synthetic logs only (no personal or field data)."""
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import field_compare as fc  # noqa: E402

EN = """\
10:00:00.000 session: start
10:00:00.001 session: transport=usb-aoa (manufacturer="Baidu" model="CarLife" description="x" serial="SECRET123")
10:00:00.050 RX CMD 0x00018007 VIDEO_ENCODER_INIT len=10 {{width=1280 height=688 frameRate=30}}
10:00:00.051 TX CMD 0x00010008 VIDEO_ENCODER_INIT_DONE len=8 {{width=1280 height=688 frameRate=30}}
10:00:00.{fv:03d} TX VIDEO 0x00020001 VIDEO_DATA len=2752
10:00:01.000 video: sent frames=10 (keyframes=1) bytes=10000 heartbeat=0 dropped=0 queue=0 (+10 over 1s)
10:00:01.100 DESKTOP AV: videoWriteMs=0 videoPendingBytes=0 expiredAudio=0 overflowAudio=0 captureToWireMs=40 receiverTrimMs=0
10:00:02.000 RX TOUCH 0x00030001 TOUCH_ACTION len=8 {{action=0 x=1 y=1}}
10:00:03.000 video: sent frames=70 (keyframes=2) bytes=260000 heartbeat=0 dropped=1 queue=0 (+60 over 2s)
10:00:03.100 DESKTOP INPUT delegated: generation=1 count=5 errors=0 queueMs=1.50/max3.00 injectMs=0.10/max0.20 observedDepthMax=1
"""

RU = """\
23:59:59.000 сессия: старт
23:59:59.001 сессия: транспорт=usb-aoa (manufacturer="Baidu" model="CarLife" description="x")
23:59:59.050 RX CMD 0x00018007 VIDEO_ENCODER_INIT len=10 {width=1280 height=688 frameRate=30}
23:59:59.051 TX CMD 0x00010008 VIDEO_ENCODER_INIT_DONE len=8 {width=1280 height=688 frameRate=30}
23:59:59.900 TX VIDEO 0x00020001 VIDEO_DATA len=900
00:00:00.000 видео: отправлено кадров=5 (ключевых=1) байт=6458 heartbeat=0 сброшено=0 очередь=0
00:00:02.000 видео: отправлено кадров=45 (ключевых=2) байт=90000 heartbeat=0 сброшено=0 очередь=0
"""


def write(text):
    f = tempfile.NamedTemporaryFile("w", suffix=".log", delete=False, encoding="utf-8")
    f.write(text)
    f.close()
    return f.name


class FieldCompareTest(unittest.TestCase):
    def test_english_session_metrics(self):
        (s,) = fc.parse(write(EN.format(fv=500)))
        out = s.summary()
        self.assertEqual(out["first_video_ms"], 500)
        self.assertEqual(out["context"], {"transport": "usb-aoa", "receiver": "Baidu/CarLife",
                                          "requested": "1280x688@30", "applied": "1280x688@30"})
        self.assertEqual(out["fps_windows"], [30.0])
        self.assertEqual(out["dropped_frames"], 1)
        self.assertEqual(out["capture_to_wire_ms"], [40])
        self.assertEqual(out["input_queue_ms"], [1.5])
        self.assertEqual(out["touch_actions"], 1)

    def test_russian_log_and_midnight_rollover(self):
        (s,) = fc.parse(write(RU))
        self.assertEqual(s.first_video_ms, 900)
        self.assertEqual(s.fps_windows(), [20.0])

    def test_output_never_contains_serial(self):
        (s,) = fc.parse(write(EN.format(fv=500)))
        self.assertNotIn("SECRET123", json.dumps(s.summary()))

    def test_compare_requires_runs_and_matching_context(self):
        a = ",".join(write(EN.format(fv=400 + i)) for i in range(10))
        b = ",".join(write(EN.format(fv=600 + i)) for i in range(10))
        ok = fc.compare("DB=" + a, "HSD=" + b)
        self.assertTrue(ok["comparable"], ok["reasons"])
        self.assertEqual(ok["arms"]["DB"]["first_video_ms"]["p50"], 404)
        self.assertIsNone(ok["arms"]["DB"]["first_video_ms"]["p95"])  # fewer than 20 observations
        few = fc.compare("DB=" + a, "HSD=" + write(EN.format(fv=600)))
        self.assertFalse(few["comparable"])
        other = write(EN.format(fv=600).replace("1280 height=688", "1024 height=768"))
        mixed = fc.compare("DB=" + a, "HSD=" + ",".join([other] * 10))
        self.assertFalse(mixed["comparable"])

    def test_nearest_rank_quantile(self):
        self.assertEqual(fc.quantile(list(range(1, 21)), .95), 19)
        self.assertIsNone(fc.quantile([], .5))


if __name__ == "__main__":
    unittest.main()
