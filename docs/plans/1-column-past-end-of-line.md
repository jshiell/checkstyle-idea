# Plan 1: anchor a column past the end of its line on that line (#715)

## Problem

`ProcessResultsThread.searchFromEndOfCachedData` stops only on an exact line and column match. A column one past
the end of an LF line never matches, so the walk reaches end of file and the problem is anchored on the file's last
character. Later problems are placed correctly because the failed walk cached every line.

## Verified facts

- Checkstyle 14.5.0 CLI, `SummaryJavadoc`, spike run 2026-12-16: a `    /**` line (7 chars) is reported at
  column 8; a `\t/**` line (4 chars) at column 12 (tab expanded to 8).
- The cached path in `findPosition` returns `lineStart + column - 1` with `afterEndOfLine = false`. For a column one
  past the end that is the line's own line break.
- `ProblemDescriptorBase.isAfterEndOfLine` (2026.1.5, `intellij.platform.analysis.impl.jar`) is what
  `LocalInspectionsPass` turns into `HighlightInfo.Builder.endOfLine()`. The cached path does not set it.
- `ProcessResultsThread` is in `src/main`, so `./gradlew xTest` is not needed.
- Existing tests are all in `src/test/java/.../csapi/ProcessResultsThreadTest.java`; none assert the end-of-file
  anchor. No user-visible strings change.

## Decisions

1. **`afterEndOfLine` for the new case: `false`.** Recommended. It makes a column past the end of its line look the
   same whether or not that line was already cached (column 0 already differs between the two paths, and is left
   alone), and the reporter says the cached placement looks right. The issue's snippet sets `true`,
   which would differ from the cached path.
2. **Tab handling: out of scope, raise a separate issue.** Recommended. The walker adds `tabWidth` per tab rather
   than advancing to the next tab stop, and the cached path ignores tabs altogether. So in tab-indented files a
   cached problem can land on a later line (by the spike's numbers, `\t/**` column 12 is 7 characters past the line
   break). That is a different defect with its own tests. This fix does cover the first, walked, problem in such a
   file.
3. **Cached path: not clamped.** Recommended. A column exactly one past the end is already right there; larger
   overshoots only come from decision 2.
4. **Version: 26.21.1.** Recommended. 26.21.0 is tagged and released, so entries cannot go under it.

## Increments

Each ends with a green `./gradlew test`.

### 1. Red/green: stop the walk at the end of the target line

Test `columnPastEndOfAnUncachedLineIsAnchoredOnThatLinesBreak`: text `"foo\n    /**\nbar\n"`, issue at line 2,
column 8. Mock `findElementAt(11)` (the break after `/**`). Expect one problem on that element with
`afterEndOfLine = false`. Today it fails: the problem lands on the `PsiFile`.

Implementation: in the line-break branch of `searchFromEndOfCachedData`, after recording the new line start,
`break` when `line > event.lineNumber`. `offset - 1` is then the target line's break, and the line cache stays
consistent. A column-0 match is unaffected because it happens when `line == event.lineNumber`.

Commit: `Anchor a column past end of line on its own line (#715)`

### 2. Guards (not red)

None is red at this point. The tab-indented and cache-consistency cases depend on increment 1; the others already
pass today. Add to the same test class:

- Order independence: the same issue gives the same element when a later line was reported first (cached path).
- Tab-indented line, walked path: `"foo\n\t/**\nbar\n"`, tab width 4 (the test helper's), line 2 column 8 (what
  Checkstyle would report at that width) → offset 8.
- Cache after the early stop: `"foo\n    /**\nbar\nbaz"`, report line 2 column 8 then line 4 column 1 → offsets 11
  and 16.
- Last line without a newline: `"foo\n    /**"`, line 2 column 8 → offset 10 (the last `*`), as today.
- CRLF: `"foo\r\n    /**\r\nbar"`, line 2 column 8 → offset 12 (the `\r`), as today.
- Column 0: `"foo\n  bar"`, line 2 column 0 → offset 3, `afterEndOfLine = true`, as today.

Commit: `Cover end-of-line anchoring cases (#715)`

### 3. Release notes and version

`build.gradle.kts` version to `26.21.1`; add to `CHANGELOG.md` and `<change-notes>` in `plugin.xml`:
"Fixed: A problem reported just past the end of a line (e.g. by SummaryJavadoc) is now shown on that line instead of
at the end of the file (#715)." Each file keeps its own format (`* **26.21.1** …` and `<li>26.21.1: …</li>`).

Commit: `Bump version to 26.21.1`

## Final check

`./gradlew build`.
