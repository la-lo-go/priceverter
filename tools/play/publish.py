# /// script
# requires-python = ">=3.11"
# dependencies = ["google-api-python-client>=2.140", "google-auth>=2.30"]
# ///
"""Publishes the Priceverter store listing and the release bundle (as a draft release) to Google Play.

Every run validates only and discards its edit, unless it gets --upload.
The app must exist in Play Console with one bundle uploaded by hand. The API cannot create an app.

Usage:
    uv run tools/play/publish.py [--track internal] [--skip-bundle] [--skip-listing] [--upload]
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
METADATA = ROOT / "fastlane" / "metadata" / "android" / "en-US"
BUNDLE = ROOT / "app" / "build" / "outputs" / "bundle" / "release" / "app-release.aab"
GRADLE_BUILD = ROOT / "app" / "build.gradle.kts"
LANGUAGE = "en-US"
PACKAGE = "dev.lalogo.priceverter"
SCOPE = "https://www.googleapis.com/auth/androidpublisher"
CHANGELOG_LIMIT = 500
# Play listing limits. The API field of each text is the value.
TEXTS = {"title.txt": ("title", 30), "short_description.txt": ("shortDescription", 80), "full_description.txt": ("fullDescription", 4000)}
MIN_SCREENSHOTS = 2


def version_code() -> int:
    for line in GRADLE_BUILD.read_text(encoding="utf-8").splitlines():
        if line.strip().startswith("versionCode"):
            return int(line.split("=")[1].strip())
    raise SystemExit("versionCode not found in app/build.gradle.kts")


def read_text(path: Path, limit: int) -> str:
    if not path.is_file():
        raise SystemExit(f"Missing {path.relative_to(ROOT)}.")
    text = path.read_text(encoding="utf-8").strip()
    if not text or len(text) > limit:
        raise SystemExit(f"{path.name} has {len(text)} characters. It must have 1 to {limit}.")
    return text


def changelog(code: int) -> str:
    return read_text(METADATA / "changelogs" / f"{code}.txt", CHANGELOG_LIMIT)


def listing_texts() -> dict[str, str]:
    return {field: read_text(METADATA / name, limit) for name, (field, limit) in TEXTS.items()}


def listing_images() -> dict[str, list[Path]]:
    images = METADATA / "images"
    found = {
        "icon": [images / "icon.png"],
        "featureGraphic": [images / "featureGraphic.png"],
        "phoneScreenshots": sorted((images / "phoneScreenshots").glob("*.png"), key=lambda path: int(path.stem)),
    }
    missing = [str(file.relative_to(ROOT)) for files in found.values() for file in files if not file.is_file()]
    if missing or len(found["phoneScreenshots"]) < MIN_SCREENSHOTS:
        raise SystemExit(f"The listing needs an icon, a feature graphic and {MIN_SCREENSHOTS} screenshots. Missing: {', '.join(missing) or 'screenshots'}.")
    return found


def sync_listing(edits, edit_id: str, texts: dict[str, str], images: dict[str, list[Path]]) -> None:
    target = {"packageName": PACKAGE, "editId": edit_id, "language": LANGUAGE}
    edits.listings().update(**target, body=texts).execute()
    for image_type, files in images.items():
        edits.images().deleteall(**target, imageType=image_type).execute()
        for file in files:
            edits.images().upload(**target, imageType=image_type, media_body=MediaFileUpload(str(file), mimetype="image/png")).execute()
    print(f"  listing {LANGUAGE}: texts and {sum(map(len, images.values()))} images")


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
    parser.add_argument("--skip-bundle", action="store_true", help="publish the listing only")
    parser.add_argument("--skip-listing", action="store_true", help="publish the bundle only")
    parser.add_argument("--upload", action="store_true", help="commit the edit. Without it the edit is discarded.")
    args = parser.parse_args()

    if not args.json_key or not Path(args.json_key).is_file():
        raise SystemExit("Set --json-key or LENSFX_PLAY_JSON_KEY to the service account key file.")
    if args.skip_bundle and args.skip_listing:
        raise SystemExit("Nothing to do.")
    if not args.skip_bundle and not BUNDLE.is_file():
        raise SystemExit(f"Missing {BUNDLE.relative_to(ROOT)}. Run :app:bundleRelease first.")
    code = version_code()
    notes = None if args.skip_bundle else changelog(code)
    listing = None if args.skip_listing else (listing_texts(), listing_images())

    credentials = service_account.Credentials.from_service_account_file(args.json_key, scopes=[SCOPE])
    edits = build("androidpublisher", "v3", credentials=credentials, cache_discovery=False).edits()
    edit_id = edits.insert(packageName=PACKAGE, body={}).execute()["id"]
    print(f"{'UPLOAD' if args.upload else 'VALIDATE ONLY'} {PACKAGE} (edit {edit_id})")
    try:
        if listing:
            sync_listing(edits, edit_id, *listing)
        if notes:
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
