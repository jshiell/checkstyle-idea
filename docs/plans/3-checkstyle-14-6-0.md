# Plan 3: Add Checkstyle 14.6.0

## Problem

Issue #716: Checkstyle 14.6.0 (released 2026-12-28) is not listed in `checkstyle-idea.properties`. No comments change the scope.

It works with the plugin. In a scratch copy with the version added, the `xtest` tasks reported no failures, 14.6.0 included.

`./gradlew test` fails 3 `MavenCheckstyleConfiguratorTest` tests here, with or without the change. `plan-714.md` records 3 failures in this class as intermittent in the nono sandbox. The class passed when run alone.

14.6.0 also stops fetching a `DOCTYPE` DTD over the network unless `checkstyle.enableExternalDtdLoad` is set (checkstyle `6c18c0f0ea`). This covers rules files and suppression files. A DTD named by a known `PUBLIC` id still loads from the jar.

## Decisions

1. **Support and bundle 14.6.0** (not a `versions.map` entry): it changes check behaviour, and the bundled version has been the newest one.
2. **Release as 26.22.0**: 26.21.1 is already tagged at HEAD.
3. **The 3 failing tests**: carry on, accepting exactly these, and diagnose them separately. Alternative: fix them first, which delays a small change by an open-ended amount.
   - `afterImportImportSettingsFromMavenIsEnabledUpdatesConfigLocations`
   - `afterImportConfigLocationContainsCustomMavenPropertyResolvesProperty`
   - `afterImportSuppressionsLocationContainsCustomMavenPropertyResolvesProperty`
4. **DTD change**: no code change, one release note. By reading the code, a scan already shows Checkstyle's message, which names the property (not run).

## Cycles (one commit each, no new failures at any commit)

1. **Bump the version to 26.22.0** (no test). Files: `build.gradle.kts`.
2. **Add Checkstyle 14.6.0.** Red: expect 14.6.0 instead of 14.5.0 in the tests below, changing existing expectations on purpose. `VersionListReaderTest`, `CheckstyleVersionsTest` and the shell test should fail; the other edits are for consistency and may not.
   Green: add `14.6.0` to `checkstyle.versions.supported` and set `bundledVersions = 14.6.0`.
   Add at the top of each list:
   - `CHANGELOG.md`: `* **26.22.0** New: Added Checkstyle 14.6.0.`
   - `plugin.xml`: `<li>26.22.0: New: Added Checkstyle 14.6.0.</li>`
   - both, in their own format: "26.22.0 Changed: Checkstyle 14.6.0 no longer loads a DTD over the network unless `-Dcheckstyle.enableExternalDtdLoad=true` is set."

   Before committing, run:
   - `./gradlew gatherCheckstyleArtifacts`
   - `./gradlew build --continue` (includes `xtest`)
   - `./gradlew -p buildSrc test` (not part of `build`)
   - `./gradlew test --tests '*MavenCheckstyleConfiguratorTest'`
   - `bash .github/scripts/check-checkstyle-version-test.sh`

## Tests touched by user-visible text

No test pins the new release notes. These pin 14.5.0:

- `CheckstyleVersionsTest` (buildSrc)
- `CheckstyleProjectServiceTest`
- `VersionListReaderTest`
- `MavenCheckstyleConfiguratorTest`
- `MavenCheckstyleConfiguratorAfterImportTest`
- `PromptForMissingCheckstyleVersionTest`
- `.github/scripts/check-checkstyle-version-test.sh`

## Review

No critical findings. All seven were accepted and folded in above:

- `./gradlew build` never ran the `buildSrc` test.
- The draft wrongly said users would see "internal error".
- The draft recommended fixing the 3 tests first.
- The DTD change was described too narrowly, with no release note.
- The full checks came after the commit.
- Not every edited test can go red.
- The release note format was unclear.

## Deviations
