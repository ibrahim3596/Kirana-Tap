---
description: Publish the latest APK to GitHub Releases and delete previous APK releases, asking first if a previous release looks important to keep.
---

# GitHub APK Release & Cleanup Policy

- **Release Latest APK:** After local verification succeeds (per `AGENTS.md` and `local-gradle-build.md`), publish the new APK to GitHub Releases with `gh release create` and attach the built APK.
- **Delete Previous APK Releases:** Remove older APK releases and their tags (`gh release delete <tag> --yes --cleanup-tag`) so only the latest APK release remains on GitHub.
- **Ask Before Deleting Important Releases:** Before deleting a previous release, check its title, tag, and release type (`gh release list`). If it appears important enough to keep (such as a full/non-prerelease release, a major milestone, or a named stable version), ask the user before deleting it.
