"""Prepare public Firebase client config for the private personal build."""
import base64
import json
import os
from pathlib import Path

config = json.loads(base64.b64decode(os.environ["PLUTUS_FIREBASE_CONFIG_B64"], validate=True))
android, web = config["android"], config["web"]
project = "plutus-finance-2f83f"
if android["projectId"] != project or web["projectId"] != project:
    raise ValueError("Firebase project mismatch")
if not android["appId"].startswith("1:843351709027:android:"):
    raise ValueError("Android app ID mismatch")
if not web["appId"].startswith("1:843351709027:web:"):
    raise ValueError("Web app ID mismatch")
if web["authDomain"] != project + ".firebaseapp.com":
    raise ValueError("Unexpected Auth domain")
if not android["serverClientId"].endswith(".apps.googleusercontent.com"):
    raise ValueError("Missing Web OAuth client")
if not android["apiKey"] or not web["apiKey"]:
    raise ValueError("Missing Firebase client API key")
asset = Path("app/src/plutusCloud/assets/plutus-firebase.json")
asset.parent.mkdir(parents=True, exist_ok=True)
asset.write_text(json.dumps(android), encoding="utf-8")
Path("plutus-cloud-web/public/firebase-config.js").write_text(
    "export const firebaseConfig = " + json.dumps(web) + ";\n", encoding="utf-8"
)
print("Firebase client configuration validated.")
