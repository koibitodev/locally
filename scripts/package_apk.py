"""Package exactly one verified APK. Signing secrets are never written to logs."""
import base64
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import hashlib

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "output"
APKSIGNER = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.0/apksigner"
VERSION = "1.1.0"
DEBUG = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
RELEASE = ROOT / "app/build/outputs/apk/release/app-release-unsigned.apk"

def read_key(raw):
    key = json.loads(raw)
    required = ("KEYSTORE_PASSWORD", "KEY_PASSWORD", "KEY_ALIAS", "KEYSTORE_TYPE", "KEYSTORE_BASE64")
    if not isinstance(key, dict) or not all(isinstance(key.get(k), str) and key[k] for k in required):
        raise ValueError("Invalid signing fields")
    kind = key["KEYSTORE_TYPE"].upper()
    if kind not in ("PKCS12", "JKS", "JCEKS"):
        raise ValueError("Unsupported keystore type")
    data = base64.b64decode("".join(key["KEYSTORE_BASE64"].split()), validate=True)
    if not data:
        raise ValueError("Empty keystore")
    return key, kind, data

def verify(apk):
    subprocess.run([str(APKSIGNER), "verify", "--verbose", str(apk)], check=True)

def main():
    OUTPUT.mkdir(exist_ok=True)
    for old in OUTPUT.glob("*.apk"):
        old.unlink()
    signed = OUTPUT / f"Locally-{VERSION}-signed.apk"
    raw = os.environ.pop("KEY_JSON", "")
    stage = "KEY_JSON missing"
    chosen = None
    if raw:
        try:
            stage = "invalid KEY_JSON or keystore data"
            key, kind, data = read_key(raw)
            with tempfile.TemporaryDirectory(prefix="locally-sign-") as temp:
                keystore = Path(temp) / "signing.keystore"
                keystore.touch(mode=0o600)
                keystore.write_bytes(data)
                env = os.environ.copy()
                env["LOCALLY_KS_PASS"] = key["KEYSTORE_PASSWORD"]
                env["LOCALLY_KEY_PASS"] = key["KEY_PASSWORD"]
                stage = "release APK signing failed"
                subprocess.run([
                    str(APKSIGNER), "sign", "--ks", str(keystore),
                    "--ks-type", kind, "--ks-key-alias", key["KEY_ALIAS"],
                    "--ks-pass", "env:LOCALLY_KS_PASS", "--key-pass", "env:LOCALLY_KEY_PASS",
                    "--v4-signing-enabled", "false", "--out", str(signed), str(RELEASE)
                ], env=env, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            stage = "release signature verification failed"
            verify(signed)
            chosen = signed
            result = "Release APK signed with KEY_JSON and verified."
        except Exception:
            signed.unlink(missing_ok=True)
    if chosen is None:
        print("Custom signing unavailable: " + stage + ". Using debug fallback.")
        chosen = OUTPUT / f"Locally-{VERSION}-debug.apk"
        shutil.copyfile(DEBUG, chosen)
        verify(chosen)
        result = "Verified debug fallback: " + stage + "."
    (OUTPUT / "signing-result.txt").write_text(result + "\n")
    digest = hashlib.sha256(chosen.read_bytes()).hexdigest()
    (OUTPUT / "SHA256SUMS.txt").write_text(f"{digest}  {chosen.name}\n")
    print(result)

if __name__ == "__main__":
    main()
