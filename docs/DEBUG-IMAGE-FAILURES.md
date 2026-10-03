# Debug image source: failure list

This list comes before the code (project rule). The debug build can feed a static image to the frame analyzer. The `MainActivity` intent extra `test_image` gives the file name. The file is `assets/testimages/<name>`. Example: `<name>` is `sample.png`.

The camera permission gate stays active. Only the frame source changes.

| # | Failure | Expected behavior |
|---|---|---|
| 1 | The extra `test_image` is missing or empty. | No injected source. The app uses the normal path. |
| 2 | The asset does not exist. | `next()` throws. The scan screen shows the error text with the file name. |
| 3 | The file is not an image, or the data is damaged. | `next()` throws. The scan screen shows the error text. |
| 4 | The image is very large. | The decoder reads the size first, then reduces the image so the longest side is 2048 pixels or less. |
| 5 | The name has a path part (`..` or `/`). | The name is refused. `next()` throws. No file outside `testimages/` is read. |
| 6 | The release build gets the extra. | The debug class is not in the release build. The app ignores the extra. |
| 7 | The decode runs on the main thread. | The decode runs on `Dispatchers.IO`. |
