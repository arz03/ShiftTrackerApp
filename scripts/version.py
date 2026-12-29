"""Read the Android version once and check the Android Studio project matches."""
import re
import sys
from pathlib import Path
import xml.etree.ElementTree as ET

ns = "{http://schemas.android.com/apk/res/android}"
if sys.argv[1:] == ["--code-from-stdin"]:
    print(int(ET.parse(sys.stdin).getroot().attrib[ns + "versionCode"]))
    sys.exit(0)

manifest = ET.parse("app/src/main/AndroidManifest.xml").getroot()
version = manifest.attrib[ns + "versionName"]
code = manifest.attrib[ns + "versionCode"]
if not re.fullmatch(r"[0-9]+\.[0-9]+(?:\.[0-9]+)?", version) or not re.fullmatch(r"[1-9][0-9]*", code):
    raise SystemExit("Expected a numeric version and positive build number")
gradle = Path("app/build.gradle").read_text()
if not all(re.search(r"(?m)^\s*" + re.escape(line) + r"\s*$", gradle)
           for line in [f"versionCode {code}", f"versionName '{version}'"]):
    raise SystemExit("Match versionCode and versionName in the manifest and app/build.gradle")
print(f"VERSION_NAME={version}")
print(f"VERSION_CODE={code}")
