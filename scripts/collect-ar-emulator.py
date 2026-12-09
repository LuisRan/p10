"""Exercise ARCore's virtual scene on a local, test-only Android emulator."""
import re
import subprocess
import time
from pathlib import Path
from xml.etree import ElementTree

import grpc
from emulator_controller_pb2 import RotationRadian, Velocity
from emulator_controller_pb2_grpc import EmulatorControllerStub

evidence = Path("ar-results")


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=20)


def shell(*args):
    return adb("shell", *args).decode()


def nodes():
    shell("uiautomator", "dump", "/sdcard/orbita.xml")
    return list(ElementTree.fromstring(adb("exec-out", "cat", "/sdcard/orbita.xml")).iter("node"))


def tap(x, y):
    shell("input", "tap", str(x), str(y))


def tap_label(label):
    for item in nodes():
        if label.casefold() in item.get("text", "").casefold():
            left, top, right, bottom = map(int, re.findall(r"\d+", item.get("bounds")))
            tap((left + right) // 2, (top + bottom) // 2)
            return True
    return False


def capture(name):
    (evidence / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


def labels():
    text = [n.get("text") for n in nodes() if n.get("text")]
    print(" | ".join(text), flush=True)
    return " | ".join(text)


def main():
    shell("am", "start", "-W", "-n", "mx.p10.mobile/.MainActivity")
    assert tap_label("Abrir realidad aumentada"), "AR entry point did not render"
    assert tap_label("Iniciar RA"), "AR start control did not render"
    time.sleep(2)
    if tap_label("Don’t allow") or tap_label("Don't allow") or tap_label("Deny"):
        time.sleep(1)
        capture("permission-denied")
        labels()
        assert tap_label("Iniciar RA")
        time.sleep(1)
        if not tap_label("While using the app"):
            shell("pm", "grant", "mx.p10.mobile", "android.permission.CAMERA")
            shell("input", "keyevent", "KEYCODE_BACK")
            shell("am", "start", "-W", "-n", "mx.p10.mobile/.MainActivity")
            assert tap_label("Abrir realidad aumentada")
            assert tap_label("Iniciar RA")
    else:
        tap_label("While using the app")
    time.sleep(3)
    first_state = labels()
    if "No se pudo iniciar" in first_state:
        assert tap_label("Iniciar RA")
        time.sleep(4)
        first_state = labels()
    capture("scanning")
    if "No se pudo iniciar" in first_state:
        return False

    controller = EmulatorControllerStub(grpc.insecure_channel("127.0.0.1:8554"))
    found = False
    for tilt, yaw, direction in [(-.45, 0, .5), (.14, .45, -.5), (-.25, -.8, .5), (.34, .40, -.5),
                                 (-.35, .55, .5), (.28, -.9, -.5), (-.3, .6, .5)]:
        try:
            controller.rotateVirtualSceneCamera(RotationRadian(x=tilt, y=yaw), timeout=2)
            controller.setVirtualSceneCameraVelocity(Velocity(x=direction, z=-.2), timeout=2)
            time.sleep(1.5)
            controller.setVirtualSceneCameraVelocity(Velocity(), timeout=2)
        except grpc.RpcError as error:
            print(error, flush=True)
        if "Superficie detectada" in labels():
            found = True
            capture("plane")
            break
    if not found:
        return False

    size = re.findall(r"(\d+)x(\d+)", shell("wm", "size"))[-1]
    width, height = map(int, size)
    for x, y in [(0.5, 0.55), (0.5, 0.64), (0.5, 0.43), (0.37, 0.58), (0.65, 0.58)]:
        tap(int(x * width), int(y * height))
        if "Satélite anclado" in labels():
            capture("anchor")
            assert tap_label("Girar satélite")
            time.sleep(0.5)
            capture("rotated")
            shell("input", "keyevent", "4")
            return True
    return False


try:
    success = main()
finally:
    (evidence / "ar-device.log").write_bytes(adb("logcat", "-d", "OrbitaAR:V", "ARCore:V", "native:V", "AndroidRuntime:E", "*:S"))
    (evidence / "device.log").write_bytes(adb("logcat", "-d", "-t", "2600"))
    capture("last-screen")

if not success:
    raise SystemExit("The virtual scene did not complete plane detection and placement.")
