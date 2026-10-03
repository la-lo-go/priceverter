# Accessibility failures

This list comes before the code. Each item is a way the accessibility of the app can fail. Each item has a guard and a check.

| # | Failure | Guard | Check |
|---|---|---|---|
| 1 | A chip or a button is smaller than 48 dp. The user cannot touch it. | Set a minimum size of 48 dp on each clickable item. | E2E: each clickable node has a width and height of 48 dp or more. |
| 2 | Text contrast is below 4.5:1 on the camera image. | Use a chip background with high alpha. Do not change the alpha of the text. Use theme colors that are made as pairs. | Code review: contrast ratio table in `docs/A11Y.md`. |
| 3 | An item has no `contentDescription` and no text. TalkBack says "button" only. | Give the icon buttons a string resource description. | E2E: each clickable node has a non-empty text or description. |
| 4 | Merged semantics hide a value. TalkBack skips the amount or the confidence. | The chip description holds amount, converted value and confidence level. | E2E: the chip description is not empty and has the word "confidence". |
| 5 | Font scale 2.0 clips the panel or pushes it off the screen. | Panel can scroll. Texts wrap. | E2E: at font scale 2.0, each panel text is inside the screen. |
| 6 | Dark theme gives low contrast. | Use the paired Material colors. Do not use fixed colors for text on a changed background. | E2E: screenshot in dark theme. Code review. |
| 7 | TalkBack reads the items in a bad order. | Put the settings button first and the panel last in the tree. The panel is one live region. | Code review. |
| 8 | A state change is not announced (locked, frozen, offline). | Use `stateDescription` on the chip and on the freeze button. Use a live region on the panel. | E2E: the freeze button has a state description. |
| 9 | The confidence level uses color only. | Show a word (high, medium, low) in the panel. Show `?` on a low chip. | Code review. |
| 10 | A text is in the code and not in `strings.xml`. The text cannot be translated or checked. | Move all UI texts to `strings.xml`. | Search the `ui` folder for string literals. |
| 11 | The first frame uses the wrong theme (flash) because the settings flow has the default value at first. | Read the saved theme before the first frame (one blocking read in `MainActivity`). | E2E: screenshot of a cold start in dark theme. |
| 12 | The decorative icon is read by TalkBack. | Give the decorative text an empty description (the arrow and the check mark). | Code review. |
