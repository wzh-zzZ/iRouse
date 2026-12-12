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
                and url.port in (None, 443), "下载重定向地址异常。")
        return super().redirect_request(request, fp, code, msg, headers, newurl)


def fetch(url):
    return urllib.request.build_opener(Redirect).open(
        urllib.request.Request(url, headers={"User-Agent": "iRouse-Updater"}), timeout=35)


def version(value):
    require(re.fullmatch(r"(?:0|[1-9]\d{0,8})(?:\.(?:0|[1-9]\d{0,8})){2}", value, re.ASCII), "版本号不符合要求。")
    return tuple(map(int, value.split(".")))


def release():
    with fetch(f"https://api.github.com/repos/{REPO}/releases/latest") as response:
        data = json.loads(response.read(512 * 1024 + 1))
    tag = data["tag_name"]
    require(not data["draft"] and not data["prerelease"] and tag.startswith("v"), "仅接收正式版。")
    name = tag[1:]
    version(name)
    items = [a for a in data["assets"] if a["name"] == f"iRouse-{name}.apk" and a["state"] == "uploaded"]
    require(len(items) == 1, "没有唯一匹配的发行包。")
    asset = items[0]
    require(0 < asset["size"] <= 128 * 1024 * 1024 and
            re.fullmatch(r"sha256:[a-f0-9]{64}", asset.get("digest") or ""), "缺少有效的发行校验信息。")
    return name, asset


def download(path, name, asset):
    digest = hashlib.sha256()
    total = 0
    url = f"https://github.com/{REPO}/releases/download/v{name}/iRouse-{name}.apk"
    with fetch(url) as response, path.open("xb") as output:
        for chunk in iter(lambda: response.read(128 * 1024), b""):
            total += len(chunk)
            require(total <= asset["size"], "下载文件过大。")
            output.write(chunk)
            digest.update(chunk)
    require(total == asset["size"] and "sha256:" + digest.hexdigest() == asset["digest"], "文件不完整或摘要不匹配。")


def run(*args):
    result = subprocess.run(args, capture_output=True, text=True, timeout=150)
    require(result.returncode == 0, f"{Path(args[0]).name} 操作失败。{result.stderr[-250:].strip()}")
    return result.stdout.strip()


def setup():
    sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or Path.home() / "Library/Android/sdk")
    jbr = Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home")
    if jbr.is_dir():
        os.environ.setdefault("JAVA_HOME", str(jbr))
    builds = [p for p in (sdk / "build-tools").glob("*") if re.fullmatch(r"\d+\.\d+\.\d+", p.name)
              and all((p / tool).is_file() for tool in ("apksigner", "aapt2"))]
    require(builds, "未找到 Android SDK Build-Tools，请检查 ANDROID_HOME。")
    build = max(builds, key=lambda p: version(p.name))
    return str(sdk / "platform-tools/adb"), str(build / "apksigner"), str(build / "aapt2")


def verify(path, signer, aapt):
    info = run(signer, "verify", "--print-certs", path)
    prints = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]+)$", info, re.M)
    # Newer build-tools may prefix the signer line with the signing scheme.
    if not prints:
        prints = re.findall(r"^V[\d.]+ Signer: certificate SHA-256 digest: ([a-f0-9]+)$", info, re.M)
    require(prints == [SIGNER], "签名不匹配。为保留闹钟和数据，已停止，未卸载应用。")
    line = run(aapt, "dump", "badging", path).splitlines()[0]
    fields = dict(re.findall(r"(\w+)='([^']*)'", line))
    require(fields["name"] == PACKAGE, "安装包名称不符。")
    return fields["versionName"], int(fields["versionCode"])


def guard(adb):
    require("RingService" not in adb("shell", "dumpsys", "activity", "services", PACKAGE), "正在响铃，请稍后更新。")
    now = int(adb("shell", "date", "+%s"))
    alarm_dump = adb("shell", "dumpsys", "alarm")
    require(alarm_dump and "Permission Denial" not in alarm_dump, "无法读取设备闹钟状态。")
    times = re.findall(r"RTC_WAKEUP #.*?(?:origWhen|when) (\d+) .*?app\.irouse\.android\}", alarm_dump)
    require(all(int(t) > (now + 300) * 1000 for t in times), "五分钟内有提醒，请稍后更新。")


def main():
    parser = argparse.ArgumentParser(description="从 GitHub 检查并升级 iRouse，默认只覆盖已有发行版。")
    parser.add_argument("--check", action="store_true", help="只查询线上正式版，不连接设备")
    parser.add_argument("--serial", default=os.getenv("ANDROID_SERIAL"), help="指定 adb 设备序列号")
    parser.add_argument("--install", action="store_true", help="设备未安装时也允许首次安装")
    args = parser.parse_args()
    name, asset = release()
    print(f"GitHub 最新正式版为 iRouse {name}", flush=True)
    if args.check:
        return
    bridge, signer, aapt = setup()
    devices = [line.split()[0] for line in run(bridge, "devices").splitlines()[1:] if line.endswith("\tdevice")]
    require(args.serial in devices if args.serial else len(devices) == 1,
            "请连接并授权一台设备。多台设备请用 --serial 指定。当前可用设备 " + ", ".join(devices))
    serial = args.serial or devices[0]

    def adb(*cmd):
        return run(bridge, "-s", serial, *cmd)

    def current():
        package = adb("shell", "pm", "list", "packages", PACKAGE)
        require("Exception" not in package and "Error" not in package, "无法查询设备。")
        if "package:" + PACKAGE not in package.splitlines():
            return None
        paths = adb("shell", "pm", "path", PACKAGE).splitlines()
        require(len(paths) == 1 and paths[0].startswith("package:/"), "暂不支持拆分包。")
        return paths[0][8:]

    with tempfile.TemporaryDirectory(prefix="irouse-") as tmp:
        old = current()
        require(old or args.install, "此设备未安装 iRouse。首次安装请加 --install。")
        code = 0
        if old:
            base = Path(tmp) / "installed.apk"
            adb("pull", old, base)
            local, code = verify(base, signer, aapt)
            print(f"{serial} 已安装 {local}", flush=True)
            if version(name) <= version(local):
                print("无需更新，已保留当前版本。")
                return
            guard(adb)
        print("正在下载并校验正式版…", flush=True)
        apk = Path(tmp) / asset["name"]
        download(apk, name, asset)
        reported, next_code = verify(apk, signer, aapt)
        require(name == reported and next_code > code, "版本不符或存在降级风险。")
        require(old == current(), "设备上的安装状态已变化，请重新检查。")
        if old:
            guard(adb)
        print("正在安装，请留意设备上的系统提示。", flush=True)
        result = adb("install", *(["-r"] if old else []), apk)
        require("Success" in result, "系统未完成安装。")
        installed = current()
        require(installed, "无法确认安装结果。")
        actual = adb("shell", "sha256sum", installed).split()[0]
        require("sha256:" + actual == asset["digest"], "安装后校验失败，请检查设备。")
        print(f"iRouse {name} 已安装并校验。请打开应用核对闹钟。")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, TypeError, IndexError, OSError, subprocess.SubprocessError) as exc:
        sys.exit(f"更新已停止。{exc}")
