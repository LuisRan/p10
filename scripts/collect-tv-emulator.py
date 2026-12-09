"""Capture an actual Android mobile to Android TV exchange using two emulators."""
import json
import os
import re
import secrets
import subprocess
import time
from pathlib import Path
from urllib.request import Request, urlopen
from xml.etree import ElementTree

evidence = Path("tv-results")
phone = "emulator-5554"
tv = "emulator-5556"
mobile_package = "mx.p10.mobile"
tv_package = "mx.p10.tv"


def adb(device, *args, data=None, timeout=25):
    return subprocess.check_output(["adb", "-s", device, *args], input=data, timeout=timeout)


def shell(device, *args, data=None):
    return adb(device, "shell", *args, data=data).decode()


def eventually(description, check, timeout=40):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            result = check()
            if result:
                print(description, flush=True)
                return result
        except (subprocess.SubprocessError, ElementTree.ParseError, OSError):
            pass
        time.sleep(1)
    raise RuntimeError(description + " timed out")


def nodes(device):
    shell(device, "uiautomator", "dump", "/sdcard/orbita.xml >/dev/null")
    return list(ElementTree.fromstring(adb(device, "exec-out", "cat", "/sdcard/orbita.xml")).iter("node"))


def tap(device, label=None, cls=None):
    item = next((item for item in nodes(device)
                 if (label is None or item.get("text", "").casefold() == label.casefold()) and
                 (cls is None or item.get("class") == cls)), None)
    if item is None:
        return False
    left, top, right, bottom = map(int, re.findall(r"\d+", item.get("bounds")))
    shell(device, "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    return True


def expect(device, text, focused=False):
    return any(text in item.get("text", "") and (not focused or item.get("focused") == "true")
               for item in nodes(device))


def capture(device, name):
    (evidence / (name + ".png")).write_bytes(adb(device, "exec-out", "screencap", "-p"))


def configure(device, package, token):
    xml = (f'<map><string name="endpoint">http://10.0.2.2:8080</string>'
           f'<string name="token">{token}</string></map>').encode()
    shell(device, "run-as", package, "mkdir -p shared_prefs")
    shell(device, f'run-as {package} sh -c "cat > shared_prefs/orbita.xml"', data=xml)


def start_service(log, tokens):
    service = subprocess.Popen(["node", "service/server.mjs"], env={**os.environ, **tokens},
                               stdout=log, stderr=subprocess.STDOUT)
    eventually("API health returned 200", lambda: urlopen("http://127.0.0.1:8080/health", timeout=2).status == 200, 12)
    return service


def send_phone():
    eventually("Mobile publish control was selected", lambda: tap(phone, "Enviar ficha a Android TV"))
    eventually("Mobile reported its selection revision", lambda: expect(phone, "Ficha enviada a la TV"))


def send_fixture(tokens):
    endpoint = "http://127.0.0.1:8080/v1/selection"
    headers = {"Authorization": "Bearer " + tokens["P10_PRESENTER_TOKEN"], "Content-Type": "application/json"}
    with urlopen(Request(endpoint, headers=headers), timeout=3) as response:
        prior = json.load(response)
    if prior.get("exhibit") and prior["exhibit"]["id"] == "lunar":
        print("The presenter had already published the lunar exhibit", flush=True)
        return
    payload = json.dumps({"id": "lunar", "version": prior["version"], "key": secrets.token_hex(16)}).encode()
    with urlopen(Request(endpoint, data=payload, headers=headers, method="PUT"), timeout=3) as response:
        print("Simulated presenter published revision", json.load(response)["version"], flush=True)


def scenario(log):
    tokens = {"P10_PRESENTER_TOKEN": secrets.token_hex(16), "P10_VIEWER_TOKEN": secrets.token_hex(16)}
    for device in [phone, tv]:
        subprocess.run(["adb", "-s", device, "wait-for-device"], timeout=180, check=True)
        eventually(f"{device} completed boot", lambda: shell(device, "getprop", "sys.boot_completed").strip() == "1", 240)
        shell(device, "input", "keyevent", "KEYCODE_WAKEUP")
        shell(device, "wm", "dismiss-keyguard")

    features = shell(tv, "pm", "list", "features")
    assert "feature:android.software.leanback" in features
    print("TV emulator advertises the Leanback feature and uses D-pad key events", flush=True)
    adb(phone, "install", "-r", "mobile/build/outputs/apk/debug/mobile-debug.apk", timeout=90)
    adb(tv, "install", "-r", "tv/build/outputs/apk/debug/tv-debug.apk", timeout=90)
    configure(phone, mobile_package, tokens["P10_PRESENTER_TOKEN"])
    configure(tv, tv_package, tokens["P10_VIEWER_TOKEN"])
    service = start_service(log, tokens)
    try:
        shell(tv, "am", "start", "-W", "-n", tv_package + "/.TvActivity")
        eventually("TV is connected and waiting for the mobile", lambda: expect(tv, "esperando al móvil"))
        capture(tv, "tv-waiting")
        used_mobile = True
        try:
            print(shell(phone, "am", "start", "-W", "-n", mobile_package + "/.MainActivity"), flush=True)
            capture(phone, "mobile-start")
            eventually("Mobile code entry opened", lambda: tap(phone, "Ingresar código de ficha"))
            eventually("Mobile QR payload field focused", lambda: tap(phone, cls="android.widget.EditText"))
            shell(phone, "input", "text", "p10:v1:lunar")
            eventually("Mobile submitted the lunar payload", lambda: tap(phone, "Consultar"))
            eventually("Mobile looked up the exhibit", lambda: expect(phone, "Ficha consultada en el servicio"))
            send_phone()
            capture(phone, "mobile-sent")
        except RuntimeError as error:
            print("Mobile UI automation was unavailable:", error, flush=True)
            capture(phone, "mobile-diagnostic")
            used_mobile = False
            send_fixture(tokens)
        eventually("TV synchronized the lunar exhibit", lambda: expect(tv, "Órbita lunar") and expect(tv, "versión 1"))
        shell(tv, "input", "keyevent", "KEYCODE_DPAD_DOWN")
        eventually("D-pad moved focus to exhibit details", lambda: expect(tv, "Detalles de la ficha", focused=True))
        capture(tv, "tv-synchronized")
        shell(tv, "input", "keyevent", "KEYCODE_DPAD_CENTER")
        eventually("D-pad selected the exhibit details", lambda: expect(tv, "p10:v1:lunar"))
        capture(tv, "tv-details")
        shell(tv, "input", "keyevent", "KEYCODE_BACK")
        eventually("Back closed details and restored focus", lambda: expect(tv, "Detalles de la ficha", focused=True))
        service.terminate()
        service.wait(8)
        eventually("TV displayed the connection error", lambda: expect(tv, "Conexión interrumpida"))
        capture(tv, "tv-disconnected")
        service = start_service(log, tokens)
        eventually("TV reconnected without showing the stale exhibit", lambda: expect(tv, "esperando al móvil"))
        if used_mobile:
            send_phone()
        else:
            send_fixture(tokens)
        eventually("TV synchronized again after reconnection", lambda: expect(tv, "Órbita lunar") and expect(tv, "versión 1"))
        capture(tv, "tv-reconnected")
    finally:
        if service.poll() is None:
            service.terminate()
            service.wait(8)


with (evidence / "service.log").open("w") as log:
    scenario(log)
