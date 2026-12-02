#!/usr/bin/env python3
"""Copies the Dart UI and Android native code into a fresh Flutter project.

Usage:
  flutter create --org com.internal --project-name appprivacy --platforms android appprivacy
  python3 setup_android.py appprivacy
"""
import pathlib
import shutil
import sys

PKG = "com.internal.appprivacy"

if len(sys.argv) != 2:
    sys.exit(__doc__)

here = pathlib.Path(__file__).resolve().parent
proj = pathlib.Path(sys.argv[1]).resolve()
main = proj / "android/app/src/main"
if not main.exists():
    sys.exit(f"{proj} is not a Flutter project with an android folder.")

# 1) Dart UI + pubspec description stays as generated
shutil.copy(here / "lib/main.dart", proj / "lib/main.dart")

# 2) Kotlin (replaces the generated MainActivity)
kdir = main / "kotlin" / pathlib.Path(*PKG.split("."))
kdir.mkdir(parents=True, exist_ok=True)
for f in (here / "android_native/kotlin").glob("*.kt"):
    shutil.copy(f, kdir / f.name)
for stale in main.glob("java/**/MainActivity.java"):
    stale.unlink()

# 3) Resources
for sub in ("xml", "values"):
    out = main / "res" / sub
    out.mkdir(parents=True, exist_ok=True)
    for f in (here / "android_native/res" / sub).glob("*"):
        shutil.copy(f, out / f.name)

# 4) Manifest
mf = main / "AndroidManifest.xml"
text = mf.read_text()
if "PrivacyService" not in text:
    queries = (
        "<queries>\n"
        "        <intent>\n"
        '            <action android:name="android.intent.action.MAIN"/>\n'
        '            <category android:name="android.intent.category.LAUNCHER"/>\n'
        "        </intent>\n"
        "    </queries>\n\n    "
    )
    service = (
        '\n        <service\n'
        '            android:name=".PrivacyService"\n'
        '            android:exported="true"\n'
        '            android:label="App Privacy"\n'
        '            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">\n'
        "            <intent-filter>\n"
        '                <action android:name="android.accessibilityservice.AccessibilityService"/>\n'
        "            </intent-filter>\n"
        '            <meta-data\n'
        '                android:name="android.accessibilityservice"\n'
        '                android:resource="@xml/accessibility_config"/>\n'
        "        </service>\n    "
    )
    text = text.replace("<application", queries + "<application", 1)
    text = text.replace("</application>", service + "</application>", 1)
    mf.write_text(text)

print("Done. Now run:  cd", proj, " && flutter run")
