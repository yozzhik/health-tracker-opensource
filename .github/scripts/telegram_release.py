"""One Telegram delivery per protected stable release. No bot credentials during builds."""
import hashlib
import http.client
import json
import os
from pathlib import Path
import re
import secrets
import sys
import urllib.parse

REPO = "yozzhik/health-tracker-opensource"
APK = "headache-diary.apk"
ZIP = "HeadacheDiary-OpenSource-Windows-x64.zip"
SUMS = "SHA256SUMS.txt"


def verify(release, tag, sha, directory):
    if (not re.fullmatch(r"v0\.3\.[1-9][0-9]{0,4}", tag)
            or not re.fullmatch(r"[a-f0-9]{40}", sha)
            or release["draft"] or release["prerelease"]
            or release["tag_name"] != tag or release["target_commitish"] != sha
            or not release["published_at"]):
        raise ValueError("Not the published build")
    assets = {asset["name"]: asset for asset in release["assets"]}
    if set(assets) != {APK, ZIP, SUMS} or len(release["assets"]) != 3:
        raise ValueError("Unexpected release assets")
    for name in (APK, SUMS):
        content = (directory / name).read_bytes()
        if (not content or len(content) != assets[name]["size"]
                or "sha256:" + hashlib.sha256(content).hexdigest() != assets[name]["digest"]):
            raise ValueError("Asset mismatch")
    checksums = (directory / SUMS).read_text(encoding="ascii").splitlines()
    expected = []
    for name in (APK, ZIP):
        digest = assets[name]["digest"]
        if not re.fullmatch("sha256:[0-9a-f]{64}", digest):
            raise ValueError("Invalid asset digest")
        expected.append(f"{digest[7:]}  {name}")
    if sorted(checksums) != sorted(expected):
        raise ValueError("Checksum manifest mismatch")


def caption(tag, notes):
    base = f"https://github.com/{REPO}/releases"
    lines = [line[2:].strip() for line in notes.splitlines() if line.startswith("- ")]
    # Only include whole changes. Long notes are available at the release URL.
    bullets = []
    for line in lines[:4]:
        candidate = "\n".join([*bullets, "• " + line])
        if len(candidate.encode("utf-16-le")) <= 2 * 560:
            bullets.append("• " + line)
    summary = "\n".join(bullets) or "Полное описание изменений на странице выпуска."
    return (f"Дневник головной боли · Open Source {tag}\n\n{summary}\n\n"
            "Android — APK в этом сообщении. Обновляется поверх версии Open Source. "
            "Для перехода с прежней редакции сначала экспортируйте дневник в JSON.\n\n"
            f"Windows x64\n{base}/download/{tag}/{ZIP}\n\n"
            f"Описание и SHA-256\n{base}/tag/{tag}")


def request(token, method, content_type, body):
    # No redirects or retries. Never print an exception containing the request path.
    connection = http.client.HTTPSConnection("api.telegram.org", timeout=100)
    try:
        connection.request("POST", f"/bot{token}/{method}", body, {"Content-Type": content_type})
        response = connection.getresponse()
        if response.status != 200:
            raise RuntimeError("Telegram rejected request")
        reply = json.loads(response.read())
        if reply.get("ok") is not True:
            raise RuntimeError("Telegram rejected request")
        return reply["result"]
    finally:
        connection.close()


def recipient(token, destination, post):
    form = "application/x-www-form-urlencoded"
    direct = re.fullmatch(r"@([a-zA-Z0-9_]{5,32}):([1-9][0-9]{0,15})", destination)
    if direct:
        bot_name, chat_id = direct.groups()
        bot = post(token, "getMe", form, b"")
        if (bot.get("is_bot") is not True or str(bot.get("id")) != token.split(":")[0]
                or bot.get("username", "").lower() != bot_name.lower()):
            raise ValueError("Unexpected delivery bot")
    elif re.fullmatch(r"-100[0-9]+|@[a-zA-Z0-9_]{5,32}", destination):
        chat_id = destination
    else:
        raise ValueError("Invalid destination")
    target = post(token, "getChat", form, urllib.parse.urlencode({"chat_id": chat_id}).encode())
    actual = str(target["id"])
    if direct:
        if target.get("type") != "private" or actual != chat_id:
            raise ValueError("Unexpected private chat")
    elif (target.get("type") != "channel" or not re.fullmatch("-100[0-9]+", actual)
          or (chat_id != actual and chat_id.lower() != "@" + target.get("username", "").lower())):
        raise ValueError("Unexpected channel")
    return actual


def send(token, destination, text, apk, post=request):
    if (not re.fullmatch(r"[0-9]+:[A-Za-z0-9_-]+", token)
            or not 0 < len(apk) <= 50_000_000 or len(text.encode("utf-16-le")) > 2048):
        raise ValueError("Invalid bot configuration or payload")
    chat_id = recipient(token, destination, post)
    boundary = secrets.token_hex(24)
    parts = []
    for key, value in (("chat_id", chat_id), ("caption", text)):
        parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode())
    parts.append((f'--{boundary}\r\nContent-Disposition: form-data; name="document"; filename="{APK}"\r\n'
                  'Content-Type: application/vnd.android.package-archive\r\n\r\n').encode())
    parts += [apk, f"\r\n--{boundary}--\r\n".encode()]
    response = post(token, "sendDocument", f"multipart/form-data; boundary={boundary}", b"".join(parts))
    if (str(response["chat"]["id"]) != chat_id or not response["message_id"]
            or response["document"]["file_size"] != len(apk)):
        raise RuntimeError("Delivery is uncertain")


def main():
    env = os.environ
    if (env["GITHUB_REPOSITORY"] != REPO or env["GITHUB_REF"] != "refs/heads/main"
            or env["GITHUB_EVENT_NAME"] != "workflow_dispatch"
            or env["GITHUB_WORKFLOW_REF"] != f"{REPO}/.github/workflows/release.yml@refs/heads/main"):
        raise ValueError("Wrong workflow")
    path = Path(env["RUNNER_TEMP"]) / "telegram-release"
    tag = "v0.3." + env["VERSION_CODE"]
    verify(json.loads((path / "latest.json").read_text(encoding="utf-8")), tag, env["RELEASE_SHA"], path)
    message = caption(tag, (path / "RELEASE_NOTES.md").read_text(encoding="utf-8"))
    send(env["TG_BOT_TOKEN"], env["TG_UPDATES_CHAT"], message, (path / APK).read_bytes())
    print(f"Telegram confirmed receipt of the verified APK for {tag}.")


if __name__ == "__main__":
    try:
        main()
    except Exception:
        sys.exit("Telegram delivery not confirmed. Check the chat before retrying this job.")
