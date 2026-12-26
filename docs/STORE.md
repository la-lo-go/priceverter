# Google Play publication

The process is the PassTick process: the listing is in `fastlane/`, and `tools/play/publish.py` publishes it. See `docs/RELEASE.md` for the build and the upload.

## Listing files
Folder: `fastlane/metadata/android/en-US/`.
- `title.txt` (30 characters), `short_description.txt` (80), `full_description.txt` (4000), `changelogs/<versionCode>.txt` (500).
- `images/icon.png`, `images/featureGraphic.png`, `images/phoneScreenshots/<n>.png`.

The repository is the source. Each release replaces the listing in Play Console.

## Make the images
1. Run `scripts/e2e.ps1`. The E2E tests save the screenshots.
2. Run `uv run tools/store-assets/generate.py --run e2e-artifacts/<timestamp>`.

Change the order or the headlines in the `CAPTIONS` table of `generate.py`.

## Forms in Play Console (App content)
The Play API cannot fill in these forms. These are the proposed answers.

| Form | Answer |
|---|---|
| Privacy policy | https://github.com/la-lo-go/priceverter/blob/main/app/src/main/res/raw/privacy_policy.txt (the repository must be public). |
| App access | All features are available without special access. |
| Ads | No ads. |
| Content rating | Category: utility. All answers: no. |
| Target audience | 18 and over, or 13 and over. Do not select an age under 13. |
| Data safety | See the next section. |
| Government apps, health | No. |
| Financial features | "My app doesn't provide any financial features". Priceverter shows reference rates only. It moves no money. |
| Category | Tools, or Travel & Local. |

## Data safety
Priceverter sends no data to the developer. The ML Kit library sends diagnostic data to Google, so the answer to "Does your app collect data" is yes.
Source: https://developers.google.com/ml-kit/android-data-disclosure

| Question | Answer |
|---|---|
| Data types | App info and performance: Diagnostics. Device or other IDs (ML Kit uses an identifier of the installation). |
| Collected or shared | Collected. Not shared. |
| Purpose | Analytics. |
| Optional | No. The user cannot turn it off. |
| Encrypted in transit | Yes (HTTPS). |
| The user can ask to delete the data | No. |
| Photos, location, financial data | Not collected. The images stay on the device. |

## Path to production
1. Internal testing: the workflow uploads a draft. Roll it out in Play Console.
2. Complete the listing and the forms above.
3. Closed testing: promote the release to the closed track. A personal developer account made after 2023-11-13 needs 12 testers that stay for 14 days in sequence. Source: https://support.google.com/googleplay/android-developer/answer/14151465
4. Ask for production access, then promote the release to production.

The testers need Android 15 or later (`minSdk 35`).
