# LensFX

Android app. Camera reads price tags, detects currency, converts to home currency. Works offline.
Application ID: `dev.lalogo.priceverter`. Kotlin namespace and test package: `dev.lalogo.lensfx`. Full plan: `docs/PLAN.md`.

## Rules
- Write all docs and plans in ASD-STE100 Simplified Technical English.
- At the end of each big change or new complex feature, pass a cyclomatic complexity lint (Detekt `CyclomaticComplexMethod` and `CognitiveComplexMethod`). Fix the code until the lint passes.
- Follow YAGNI. Prefer one-liner solutions.
- NEVER write unit tests after you write code.
- Use E2E tests as the only test mechanism. Use them to verify complex features. At the end of each E2E run, produce a verifiable and repeatable artifact (screenshots, JSON report, video).
- To test a system in isolation: FIRST list all the ways it can fail. THEN write the code. The failure list comes before the code, in the same change.
- Application ID prefix is `dev.lalogo.`.
- Make atomic English commits as `Lalo`. Do not add co-author trailers or tool references.
