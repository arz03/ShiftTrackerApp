"""One-time local setup for the owner of the private Shift Hours 1.5 archive."""
import argparse
import base64
import shutil
import subprocess
import zipfile
from pathlib import Path

REPOSITORY = "github.com/arz03/ShiftTrackerApp"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path, help="Original private source ZIP with signing material")
    args = parser.parse_args()
    cli = shutil.which("gh")
    if not cli:
        parser.error("Install GitHub CLI and run gh auth login first.")
    if not args.archive.is_file():
        parser.error("Supply the path to the private source ZIP.")
    with zipfile.ZipFile(args.archive) as archive:
        keys = [p for p in archive.namelist() if p.endswith(".jks") and "/signing/" in p]
        if len(keys) != 1 or archive.getinfo(keys[0]).file_size > 32000:
            parser.error("Expected one original private signing keystore.")
        key = archive.read(keys[0])
        notes = archive.read("ShiftHours/README.md").decode("utf-8")
        passwords = [line.partition(":")[2].strip().strip("`") for line in notes.splitlines()
                     if line.startswith("- Store/key password: ")]
        if len(passwords) != 1 or not passwords[0]:
            parser.error("Could not find the original keystore password. Use the manual setup guide.")

    subprocess.run([cli, "auth", "status", "--hostname", "github.com"], check=True,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    print(f"This sets or replaces two Actions secrets for {REPOSITORY}.")
    if input("Continue? [y/N] ").strip().lower() != "y":
        return
    for name, data in [("ANDROID_KEYSTORE_BASE64", base64.b64encode(key)),
                       ("ANDROID_KEYSTORE_PASSWORD", passwords[0].encode())]:
        subprocess.run([cli, "secret", "set", name, "--repo", REPOSITORY],
                       input=data, check=True)
    print("Signing secrets configured. Keep your original ZIP private.")


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError:
        raise SystemExit("Check gh auth login and your repository administration access.")
