# OCR failure list

This list comes before the code, as the project rules require. Each item has a handling rule.

| # | Failure | Handling |
|---|---|---|
| 1 | The model is not available offline. | Use the bundled models only (not the Play services models). No download is needed. The E2E runs with no network. |
| 2 | The image has no text. | The recognizer returns an empty list. The parser returns no price. This is not an error. |
| 3 | The image is rotated. | Pass rotation 0 for a bitmap. The recognizer finds text with a small tilt. Large rotation is a known limit. The camera layer must pass the correct rotation. |
| 4 | The bitmap is very large. | The caller must scale the bitmap before OCR. The test image loader keeps the longest side at 2048 pixels or less. |
| 5 | The Chinese or Japanese script is not recognized by the Latin model. | Run the Latin, Chinese and Japanese recognizers. Merge the lines and remove the duplicates. |
| 6 | One recognizer takes too long or hangs. | The caller uses a coroutine timeout. The wrapper supports cancellation. |
| 7 | The recognizer is not closed. | The wrapper owns one instance of each recognizer. The wrapper closes them with `close()`. The E2E closes the wrapper in a `finally` block. |
| 8 | One recognizer fails and the others work. | The failure goes to the caller. The E2E records the error for the image and goes on. |
