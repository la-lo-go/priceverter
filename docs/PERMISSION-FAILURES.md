# Camera permission: failure list

This list comes before the code (project rule). Each item maps to a state of `PermissionGate`.

| # | Failure | Expected behavior |
|---|---|---|
| 1 | The user has not decided yet. | Show the explain text and the `Allow camera` button. |
| 2 | The user denies the request once. | Show the denied text and the `Open settings` button. |
| 3 | The user denies and selects "Do not ask again". | Same as item 2. The system does not show the dialog again. |
| 4 | The user grants the permission in system settings, then returns. | The app checks the permission on resume and shows the scan screen. |
| 5 | The user removes the permission while the app is in the background. | The app checks the permission on resume and shows the permission screen. |
| 6 | The device has no camera. | The manifest does not require the camera feature. The app starts. Milestone 2 adds a no-camera state. |
| 7 | The screen rotates during the request. | State survives. `remember` keeps the denied flag and the launcher is re-registered. |

E2E verification of items 1 to 5 comes in milestone 2.
