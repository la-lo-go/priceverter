# /// script
# requires-python = ">=3.11"
# dependencies = ["google-api-python-client>=2.140", "google-auth>=2.30"]
# ///
"""Uploads the Priceverter release bundle to a Google Play track as a draft release.

Every run validates only and discards its edit, unless it gets --upload.
The app must exist in Play Console with one bundle uploaded by hand. The API cannot create an app.

Usage:
    uv run tools/play/publish.py [--track internal] [--upload]
The service account key path comes from --json-key or LENSFX_PLAY_JSON_KEY.
"""

from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

from google.oauth2 import service_account
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError
from googleapiclient.http import MediaFileUpload

ROOT = Path(__file__).resolve().parents[2]
CHANGELOGS = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "changelogs"
BUNDLE = ROOT / "app" / "build" / "outputs" / "bundle" / "release" / "app-release.aab"
GRADLE_BUILD = ROOT / "app" / "build.gradle.kts"
LANGUAGE = "en-US"
PACKAGE = "dev.lalogo.priceverter"
SCOPE = "https://www.googleapis.com/auth/androidpublisher"
CHANGELOG_LIMIT = 500


def version_code() -> int:
    for line in GRADLE_BUILD.read_text(encoding="utf-8").splitlines():
        if line.strip().startswith("versionCode"):
            return int(line.split("=")[1].strip())
    raise SystemExit("versionCode not found in app/build.gradle.kts")


def changelog(code: int) -> str:
    path = CHANGELOGS / f"{code}.txt"
    if not path.is_file():
        raise SystemExit(f"Missing changelog {path.relative_to(ROOT)}.")
    text = path.read_text(encoding="utf-8").strip()
    if not text or len(text) > CHANGELOG_LIMIT:
        raise SystemExit(f"{path.name} has {len(text)} characters. It must have 1 to {CHANGELOG_LIMIT}.")
    return text


def upload_bundle(edits, edit_id: str, track: str, code: int, notes: str) -> None:
    media = MediaFileUpload(str(BUNDLE), mimetype="application/octet-stream", resumable=True)
    uploaded = edits.bundles().upload(packageName=PACKAGE, editId=edit_id, media_body=media).execute()
    if uploaded["versionCode"] != code:
        raise SystemExit(f"The bundle has versionCode {uploaded['versionCode']}. build.gradle.kts has {code}.")
    release = {"status": "draft", "versionCodes": [str(code)], "releaseNotes": [{"language": LANGUAGE, "text": notes}]}
    edits.tracks().update(packageName=PACKAGE, editId=edit_id, track=track, body={"track": track, "releases": [release]}).execute()
    print(f"  bundle versionCode {code} on track {track} (draft)")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--json-key", default=os.environ.get("LENSFX_PLAY_JSON_KEY"))
    parser.add_argument("--track", default="internal", help="internal, alpha (closed testing), beta, or production")
    parser.add_argument("--upload", action="store_true", help="commit the edit. Without it the edit is discarded.")
    args = parser.parse_args()

    if not args.json_key or not Path(args.json_key).is_file():
        raise SystemExit("Set --json-key or LENSFX_PLAY_JSON_KEY to the service account key file.")
    if not BUNDLE.is_file():
        raise SystemExit(f"Missing {BUNDLE.relative_to(ROOT)}. Run :app:bundleRelease first.")
    code = version_code()
    notes = changelog(code)

    credentials = service_account.Credentials.from_service_account_file(args.json_key, scopes=[SCOPE])
    edits = build("androidpublisher", "v3", credentials=credentials, cache_discovery=False).edits()
    edit_id = edits.insert(packageName=PACKAGE, body={}).execute()["id"]
    print(f"{'UPLOAD' if args.upload else 'VALIDATE ONLY'} {PACKAGE} (edit {edit_id})")
    try:
        upload_bundle(edits, edit_id, args.track, code, notes)
        edits.validate(packageName=PACKAGE, editId=edit_id).execute()
        if args.upload:
            edits.commit(packageName=PACKAGE, editId=edit_id).execute()
            print("Committed.")
        else:
            edits.delete(packageName=PACKAGE, editId=edit_id).execute()
            print("Valid. The edit was discarded. Run again with --upload to publish.")
    except HttpError as error:
        edits.delete(packageName=PACKAGE, editId=edit_id).execute()
        print(f"Google Play rejected the edit: {error.reason}", file=sys.stderr)
        raise SystemExit(1) from error


if __name__ == "__main__":
    main()
