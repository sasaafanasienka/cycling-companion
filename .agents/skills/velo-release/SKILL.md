---
name: velo-release
description: 'Cut a Velocompanion release: merge everything into main, bump versionCode and version, tag vX.Y.Z and publish a GitHub Release with both APKs so Obtainium offers the update. Use when the user says "release", "выпусти релиз", "зарелизь", "publish a build", "выложи в obtainium", or after any change that the rider should get on their phones. Not for planning, code review or architecture work.'
---

# Velocompanion release

A release in this repository is exactly four things, and all four happen, every time:

1. every change is merged into `main` (branch + PR, never a direct push);
2. `versionCode` and `VERSION_NAME` are bumped in `build-logic/src/main/kotlin/com/velocompanion/buildlogic/VeloBuild.kt`;
3. a tag `vX.Y.Z` points at `main`;
4. a GitHub Release for that tag carries both debug APKs and is the newest release.

Obtainium reads GitHub Releases, so step 4 is what delivers the build. Riders are never asked to build anything, and APKs are never handed around in chat or committed to the repository.

## Do it with one command

From a clean `main`:

```powershell
.\scripts\release.ps1 0.3.4 -Notes "what the rider will notice"
```

The script bumps the version, builds, commits on `release/0.3.4`, opens and merges the PR, tags `v0.3.4` and creates the release with `velocompanion-companion-0.3.4-debug.apk` and `velocompanion-primary-0.3.4-debug.apk`.

Dry run, changes nothing: `.\scripts\release.ps1 0.3.4 -DryRun`.

## If the script stops halfway

It fails loudly on purpose. Fix and finish by hand, in this order:

```powershell
git status                                   # a dirty tree blocks the release
git push -u origin release/<version>         # if the push did not land
gh pr create --base main --head release/<version> --title "release: <version>"
gh pr merge <pr> --merge
gh release create v<version> <apk> <apk> --target main --title "Velocompanion <version>" --notes "<notes>"
```

Then check `gh release list --limit 1` — the new release must be `Latest`, otherwise Obtainium will not offer it.

## Rules that are not negotiable

- **Never** reuse a version: Obtainium compares versions and ignores a duplicate.
- **Never** publish a release without both APKs attached, or one of the two apps silently stops updating.
- **Never** tell the rider to build, install by hand or configure Obtainium; they already have it. The answer to "release it" is a published release.
- APKs are signed with the debug keystore of the machine that built them. If the build moves to another machine, obtainium updates fail with `INSTALL_FAILED_UPDATE_INCOMPATIBLE` — that needs a dedicated release key, not a different version number.

## Verify

```powershell
gh release list --limit 3
gh release view v<version> --json assets --jq '.assets[].name'
```

Both APK names must be present, and the release must be `Latest`.
