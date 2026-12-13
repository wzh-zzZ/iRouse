#!/usr/bin/env python3
"""© 2026 王子涵. Check public iRouse releases and upgrade one Android device."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import urllib.parse
import urllib.request

REPO = "wzh-zzZ/iRouse"
PACKAGE = "app.irouse.android"
SIGNER = "ee0560dd49ce61fefdc3f47e51a2739990aad709dd4601b2cbc8e4a8ed4d79e7"
HOSTS = {"api.github.com", "github.com", "release-assets.githubusercontent.com",
         "objects.githubusercontent.com", "github-releases.githubusercontent.com"}


def require(ok, message):
    if not ok:
        raise ValueError(message)


class Redirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, request, fp, code, msg, headers, newurl):
        url = urllib.parse.urlsplit(newurl)
        require(url.scheme == "https" and url.hostname in HOSTS and not url.username
                and url.port in (None, 443), "下载跳转到了未认可的地址。")
        return super().redirect_request(request, fp, code, msg, headers, newurl)


def fetch(url):
    return urllib.request.build_opener(Redirect).open(
        urllib.request.Request(url, headers={"User-Agent": "iRouse-Updater"}), timeout=35)


def version(value):
    require(re.fullmatch(r"(?:0|[1-9]\d{0,8})(?:\.(?:0|[1-9]\d{0,8})){2}", value, re.ASCII), "版本号格式无效。")
    return tuple(map(int, value.split(".")))


def release():
    with fetch(f"https://api.github.com/repos/{REPO}/releases/latest") as response:
        data = json.loads(response.read(512 * 1024 + 1))
    tag = data["tag_name"]
    require(not data["draft"] and not data["prerelease"] and tag.startswith("v"), "请使用 GitHub 标为 Latest 的版本。")
    name = tag[1:]
    version(name)
    items = [a for a in data["assets"] if a["name"] == f"iRouse-{name}.apk" and a["state"] == "uploaded"]
    require(len(items) == 1, "找不到对应的 APK，或有多个同名文件。")
    asset = items[0]
    require(0 < asset["size"] <= 128 * 1024 * 1024 and
            re.fullmatch(r"sha256:[a-f0-9]{64}", asset.get("digest") or ""), "GitHub 没有提供有效的文件大小或 SHA-256。")
    return name, asset


def download(path, name, asset):
    digest = hashlib.sha256()
    total = 0
    url = f"https://github.com/{REPO}/releases/download/v{name}/iRouse-{name}.apk"
    with fetch(url) as response, path.open("xb") as output:
        for chunk in iter(lambda: response.read(128 * 1024), b""):
            total += len(chunk)
            require(total <= asset["size"], "文件超出 GitHub 标明的大小。")
            output.write(chunk)
            digest.update(chunk)
    require(total == asset["size"] and "sha256:" + digest.hexdigest() == asset["digest"], "文件下载不完整或 SHA-256 校验失败。")


def run(*args):
    result = subprocess.run(args, capture_output=True, text=True, timeout=150)
    require(result.returncode == 0, f"{Path(args[0]).name} 运行失败。{result.stderr[-250:].strip()}")
    return result.stdout.strip()


def setup():
    sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or Path.home() / "Library/Android/sdk")
    jbr = Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home")
    if jbr.is_dir():
        os.environ.setdefault("JAVA_HOME", str(jbr))
    builds = [p for p in (sdk / "build-tools").glob("*") if re.fullmatch(r"\d+\.\d+\.\d+", p.name)
              and all((p / tool).is_file() for tool in ("apksigner", "aapt2"))]
    require(builds, "找不到 Android SDK Build-Tools。请检查 ANDROID_HOME 指向的目录。")
    build = max(builds, key=lambda p: version(p.name))
    return str(sdk / "platform-tools/adb"), str(build / "apksigner"), str(build / "aapt2")


def verify(path, signer, aapt):
    info = run(signer, "verify", "--print-certs", path)
    prints = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]+)$", info, re.M)
    # Newer build-tools may prefix the signer line with the signing scheme.
    if not prints:
        prints = re.findall(r"^V[\d.]+ Signer: certificate SHA-256 digest: ([a-f0-9]+)$", info, re.M)
    require(prints == [SIGNER], "签名不同，无法覆盖安装。请保留原应用，卸载会清空闹钟和记录。")
    line = run(aapt, "dump", "badging", path).splitlines()[0]
    fields = dict(re.findall(r"(\w+)='([^']*)'", line))
    require(fields["name"] == PACKAGE, "安装包名称与 iRouse 不匹配。")
    return fields["versionName"], int(fields["versionCode"])


def guard(adb):
    require("RingService" not in adb("shell", "dumpsys", "activity", "services", PACKAGE), "闹钟正在响铃，请在响铃结束后更新。")
    now = int(adb("shell", "date", "+%s"))
    alarm_dump = adb("shell", "dumpsys", "alarm")
    require(alarm_dump and "Permission Denial" not in alarm_dump, "无法读取设备闹钟计划，请检查调试连接。")
    times = re.findall(r"RTC_WAKEUP #.*?(?:origWhen|when) (\d+) .*?app\.irouse\.android\}", alarm_dump)
    require(all(int(t) > (now + 300) * 1000 for t in times), "5 分钟内有闹钟提醒，请在响铃结束后重试。")


def main():
    parser = argparse.ArgumentParser(description="从 GitHub 更新手机上的 iRouse。默认只更新已安装的签名版。")
    parser.add_argument("--check", action="store_true", help="仅检查 GitHub 最新版本，无需连接设备")
    parser.add_argument("--serial", default=os.getenv("ANDROID_SERIAL"), help="使用 adb devices 列出的序列号指定设备")
    parser.add_argument("--install", action="store_true", help="允许在未安装 iRouse 的设备上首次安装")
    args = parser.parse_args()
    name, asset = release()
    print(f"GitHub 最新版本为 iRouse {name}", flush=True)
    if args.check:
        return
    bridge, signer, aapt = setup()
    devices = [line.split()[0] for line in run(bridge, "devices").splitlines()[1:] if line.endswith("\tdevice")]
    require(args.serial in devices if args.serial else len(devices) == 1,
            "请连接设备并允许 USB 调试。连接多台时，用 --serial 选择其中一台。已连接的设备有 " + (", ".join(devices) or "0 台"))
    serial = args.serial or devices[0]

    def adb(*cmd):
        return run(bridge, "-s", serial, *cmd)

    def current():
        package = adb("shell", "pm", "list", "packages", PACKAGE)
        require("Exception" not in package and "Error" not in package, "无法读取设备上的应用信息。")
        if "package:" + PACKAGE not in package.splitlines():
            return None
        paths = adb("shell", "pm", "path", PACKAGE).splitlines()
        require(len(paths) == 1 and paths[0].startswith("package:/"), "暂不支持更新包含多个 APK 的版本。")
        return paths[0][8:]

    api_level = adb("shell", "getprop", "ro.build.version.sdk").strip()
    require(api_level.isdigit() and int(api_level) >= 27, "当前版本需要 Android 8.1 或更高版本。")
    with tempfile.TemporaryDirectory(prefix="irouse-") as tmp:
        old = current()
        require(old or args.install, "设备未安装 iRouse。首次安装请使用 --install。")
        code = 0
        if old:
            base = Path(tmp) / "installed.apk"
            adb("pull", old, base)
            local, code = verify(base, signer, aapt)
            print(f"{serial} 已安装 iRouse {local}", flush=True)
            if version(name) <= version(local):
                print("已经是最新版本。")
                return
            guard(adb)
        print("正在下载并核对安装包…", flush=True)
        apk = Path(tmp) / asset["name"]
        download(apk, name, asset)
        reported, next_code = verify(apk, signer, aapt)
        require(name == reported and next_code > code, "下载的版本与发行说明不符，或版本号没有递增。")
        require(old == current(), "设备上的应用有变化。请重新检查更新。")
        if old:
            guard(adb)
        print("正在安装。请留意设备上的确认提示。", flush=True)
        result = adb("install", *(["-r"] if old else []), apk)
        require("Success" in result, "Android 没有完成安装。")
        installed = current()
        require(installed, "无法读取安装结果，请在设备上核对版本。")
        actual = adb("shell", "sha256sum", installed).split()[0]
        require("sha256:" + actual == asset["digest"], "设备上的 APK 与下载文件不一致，请检查安装来源。")
        print(f"iRouse {name} 安装完成，文件校验通过。请打开 iRouse 核对下次响铃时间。")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, TypeError, IndexError, OSError, subprocess.SubprocessError) as exc:
        sys.exit(f"更新已停止。{exc}")
