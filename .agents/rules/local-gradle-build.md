---
description: Require local Gradle availability, local build/debug verification, and only push to GitHub after a successful local build.
---

# Local Gradle Build & GitHub Push Policy

- **Local Gradle:** Ensure `gradle` or `./gradlew` is available and working locally in this workspace before attempting builds or tests.
- **Local Build & Debug First:** Perform all building, debugging, and unit/instrumentation test verification locally.
- **Gate GitHub Pushes:** Never push to GitHub unless the local build and relevant tests succeed without errors.
