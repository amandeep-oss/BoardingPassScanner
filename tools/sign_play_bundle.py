#!/usr/bin/env python3
"""Build and sign Boarding Pass Scanner with its existing Google Play upload key."""

import argparse
import getpass
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
# Play Console > App signing > Upload key. This is public certificate metadata.
UPLOAD_SHA256 = "9ce6121626e3c463d5e8b3c08f9a18941b1003403b39987d07aca499931d0000"


def sign(bundle, store, alias, password, key_password):
    credentials = {**os.environ, "BPS_STORE": password, "BPS_KEY": key_password}
    options = ["-keystore", str(store), "-storepass:env", "BPS_STORE"]
    cert = subprocess.check_output(
        ["keytool", "-exportcert", *options, "-alias", alias], env=credentials
    )
    if hashlib.sha256(cert).hexdigest() != UPLOAD_SHA256:
        raise SystemExit("Certificate does not match the Play upload key. Nothing signed.")

    output = bundle.with_name("boarding-pass-play.aab")
    with tempfile.TemporaryDirectory(dir=bundle.parent) as folder:
        signed = Path(folder) / output.name
        subprocess.run(
            ["jarsigner", *options, "-keypass:env", "BPS_KEY", "-signedjar",
             str(signed), str(bundle), alias], env=credentials, check=True
        )
        subprocess.run(
            ["jarsigner", "-verify", "-strict", *options, str(signed), alias],
            env=credentials, check=True
        )
        signed.replace(output)
    return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("keystore", type=Path)
    parser.add_argument("alias")
    args = parser.parse_args()
    store = args.keystore.resolve(strict=True)
    subprocess.run(["./gradlew", ":app:bundleFullRelease"], cwd=ROOT, check=True)
    bundle = ROOT / "app/build/outputs/bundle/fullRelease/app-full-release.aab"
    password = getpass.getpass("Keystore password: ")
    key_password = getpass.getpass("Key password (Return if same): ") or password
    print("Verified signed bundle", sign(bundle, store, args.alias, password, key_password))


if __name__ == "__main__":
    main()
