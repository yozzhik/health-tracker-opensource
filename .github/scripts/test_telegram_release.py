"""Synthetic fixtures only. No live calls, credentials, signing files or real diary."""
import hashlib
from pathlib import Path
import tempfile
import unittest

import telegram_release as tg


class TelegramRelease(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.directory = Path(folder.name)
        self.sha = "a" * 40
        self.tag = "v0.3.5"
        payload = {tg.APK: b"test APK", tg.ZIP: b"test ZIP"}
        payload[tg.SUMS] = "".join(
            f"{hashlib.sha256(data).hexdigest()}  {name}\n" for name, data in payload.items()).encode()
        assets = []
        for name, data in payload.items():
            (self.directory / name).write_bytes(data)
            assets.append(dict(name=name, digest="sha256:" + hashlib.sha256(data).hexdigest(), size=len(data)))
        self.release = dict(tag_name=self.tag, target_commitish=self.sha, assets=assets, draft=False,
                            prerelease=False, published_at="2026-01-01")
        self.sent = []

    def post(self, token, method, content_type, payload):
        self.sent.append((method, payload))
        if method == "getChat":
            return dict(type="channel", id=-10012345, username="test_example")
        return dict(chat=dict(id=-10012345), message_id=1, document=dict(file_size=8))

    def test_release(self):
        tg.verify(self.release, self.tag, self.sha, self.directory)
        msg = tg.caption(self.tag, "- Изменения\n- " + "a" * 1100)
        tg.send("1:fixture", "@test_example", msg, b"test APK", self.post)
        self.assertIn("Изменения", msg)
        self.assertIn("/download/v0.3.5/" + tg.ZIP, msg)
        self.assertEqual(["getChat", "sendDocument"], [x[0] for x in self.sent])
        self.assertIn(b"test APK", self.sent[-1][1])
        self.assertNotIn(b"fixture", self.sent[-1][1])

    def test_caption_keeps_short_changes_after_long_notes(self):
        message = tg.caption(self.tag, "- Изменения\n- " + "x" * 800 + "\n- Для Windows")
        self.assertIn("• Для Windows", message)
        self.assertNotIn("xxx", message)
        self.assertLessEqual(len(message.encode("utf-16-le")), 2048)

    def test_incomplete_or_stale(self):
        for delta in [dict(draft=True), dict(prerelease=True), dict(target_commitish="b" * 40),
                      dict(tag_name="v0.3.4"), dict(assets=[]), dict(published_at=None)]:
            with self.assertRaises(ValueError):
                tg.verify({**self.release, **delta}, self.tag, self.sha, self.directory)

    def test_tamper(self):
        (self.directory / tg.APK).write_bytes(b"test APX")
        with self.assertRaises(ValueError):
            tg.verify(self.release, self.tag, self.sha, self.directory)

    def test_wrong_recipient(self):
        for who in ["1234", "@wrong_room", "-10023456"]:
            with self.assertRaises(ValueError):
                tg.send("1:fixture", who, "text", b"test APK", self.post)
        self.assertFalse(any(x[0] == "sendDocument" for x in self.sent))

    def test_no_blind_retry(self):
        def timeout(*args):
            reply = self.post(*args)
            if args[1] == "sendDocument":
                raise TimeoutError()
            return reply
        with self.assertRaises(TimeoutError):
            tg.send("1:fixture", "-10012345", "text", b"test APK", timeout)
        self.assertEqual(len(self.sent), 2)


if __name__ == "__main__":
    unittest.main()
