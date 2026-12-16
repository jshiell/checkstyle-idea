# Plan 2: Place problems correctly in tab-indented files

## Problem

In files containing tabs, problems can be highlighted on the wrong element or line, and clicking a result can put the
caret in the wrong place.

A Checkstyle column is 1-based with tabs expanded to the next tab stop: `lengthExpandedTabs` computes
`(column / tabWidth + 1) * tabWidth` per tab (decompiled `CommonUtil`, 14.5.0). Four defects follow:

1. `ProcessResultsThread.java:161` (line already cached): `lineStart + column - 1` ignores tabs, so the offset lands
   too far right, possibly on a later line.
2. `ProcessResultsThread.java:193` (line not yet cached): adds `tabWidth` per tab instead of advancing to the next
   stop, which is wrong for any tab not already on a stop.
3. `Configurations.java:30-37` reads `tabWidth` from `TreeWalker` only, else the IDE's Java tab size. Checkstyle uses
   `TreeWalker`'s, else `Checker`'s, else 8 (`Checker()` initialises 8; `TreeWalker.finishLocalSetup` passes its own
   value to its checks). Spiked on 14.5.0 with the line `\tint a = 1; int\tBad_Name = 2;`: column 25 with no
   property, 21 with `Checker` `tabWidth=4`, 19 with `TreeWalker` `tabWidth=2`.
4. `ResultTreeNavigator.java:105-110` passes the Checkstyle column (1-based, Checkstyle's tab width) as a
   `LogicalPosition` column (0-based, editor's tab width; platform semantics unverified, not relied on by the fix).

## Decisions

1. **Tab width matches Checkstyle** (user): `TreeWalker`, else `Checker`, else 8. The IDE code-style fallback goes.
2. **Tree click goes to the highlighted element** (user), not an exact column: inside a long token such as a comment the
   caret goes to the token start.
3. **The caret never goes above the problem's line**: offset is `max(element start, line start)`. Indentation is one
   whitespace element starting on the previous line, so the element start alone would jump up a line. This also keeps
   line-only problems (column 0) at the start of their line. So a multi-line token (a Javadoc block) starting above the
   problem gives the line start, not the token start. An invalid element falls back to the line start. After lines are
   deleted above a problem, the stale line start can leave the caret below the element: accepted.
4. **One column walk for cached and uncached lines**: find the line start (from the cache, extending it as needed), then
   walk that line. Two code paths are why they disagree today.
5. **Column 0 behaves the same on cached lines**: `afterEndOfLine` is set when the line starts with whitespace, as the
   uncached path already does. Line 1 column 0 still falls back to the file.
6. **Past-end columns are unchanged from plan 1**: anchor on the line break, or the last character of the file.
7. **One tab width per scan** (user, for the per-check case): known limitation. File-set checks use `Checker`'s width
   even when `TreeWalker` overrides it, and a check's own `tabWidth` property overrides both (spiked: `MemberName` with
   `tabWidth=2` reports column 19). Only that check's problems on lines with tabs are affected.
8. **No guard for a tab width of 0 or less** (user): Checkstyle 14.5.0 itself fails on `tabWidth=0` with `/ by zero`
   (spiked).
9. **Surrogate pairs are out of scope**: not investigated.

## Cycles (one commit each, suite green at every commit)

`ProcessResultsThreadTest` uses tab width 4.

1. **Advance to the next tab stop.** Red: `"x\na\tb"`, line 2 column 5 is anchored on `b` (offset 4; today 3). Change
   only the tab branch of `searchFromEndOfCachedData` to `(column / tabWidth + 1) * tabWidth`.
   Files: `ProcessResultsThread.java`, `ProcessResultsThreadTest.java`.
2. **A column inside a tab is anchored on the tab.** Red: `"x\na\tb"`, line 2 column 2 gives offset 3 (today and after
   cycle 1: 4). For a non-zero target column stop on `column >= event.columnNumber`; column 0 still needs `==`.
   Files: same.
3. **Pin what the refactor must keep** (guards only, all pass today): line past the last line anchors on the last
   character (`"foo\nbar"`, (5,1) gives 6); line 1 column 0 gives a file-level problem; lone `\r` breaks a line
   (`"foo\rbar"`, (2,2) gives 5); trailing newline (`"foo\n"`, (2,1) gives 3).
   Files: `ProcessResultsThreadTest.java`.
4. **Column 0 on a cached line sets `afterEndOfLine`** (Decision 5). Red: `"foo\n  bar"`, issues (2,1) then (2,0); the
   second is at offset 3 with `afterEndOfLine` true. Set it in the cached branch when the line starts with whitespace.
   Files: `ProcessResultsThread.java`, `ProcessResultsThreadTest.java`.
5. **Cached lines expand tabs too.** Red, both on `"foo\n\tbar\nx"` after issue (3,1): (2,5) is anchored on `b`
   (offset 5; today 8); (2,20) is anchored on the `\n` (offset 8; today 23). Replace the two paths with
   `lineStart(cache, line, text)` plus one walk from it. Only `lineStart` appends to the cache; the walk of the target
   line never does. Both share one `isLineBreak(text, i)` helper.
   On a CRLF line a column one past the end stays on the `\r`, further past lands on the `\n`, as today.
   Files: same.
6. **Honour `Checker`'s `tabWidth`.** Red in `ConfigurationsTest`: `Checker` `tabWidth=5` with no `TreeWalker` value
   gives 5; guard: `TreeWalker` 7 beats `Checker` 5. An unparseable `TreeWalker` value falls through to `Checker`'s.
   Files: `Configurations.java`, `ConfigurationsTest.java`.
7. **Default to 8, not the IDE code style.** Red: the five tests expecting `CODE_STYLE_TAB_SIZE` now expect 8. This
   changes existing expectations on purpose (Decision 1). Delete `defaultTabSize`, `currentCodeStyleSettings`, the
   `module` field and constructor argument, and the test's code-style, `Module` and `ConfigurationLocation` stubs.
   Find constructor callers with `grep -rn "new Configurations" src/csaccess src/csaccessTest`.
   Files: `Configurations.java`, `OpCreateChecker.java`, `ConfigurationsTest.java`.
   Run `./gradlew xTest` for cycles 6 and 7 (csaccess changed).
8. **Tree click goes to the element.** Red: new `ResultTreeNavigatorTest` (mocked `PsiElement` and `Document`, no
   application; stub `getTextRange()`) for a static `caretOffset(target, line, document)`:
   - element starting on the problem line gives its start;
   - element starting on an earlier line gives the line start;
   - invalid element gives the line start, checking `isValid()` before `getTextRange()`;
   - line 0 (file-level) and lines past the document are clamped to a real line;
   - the result never exceeds `getTextLength()`; an empty document (`getLineCount()` 0) gives 0.

   `scrollToError` calls it inside its `invokeLater` and uses `moveToOffset`.
   Files: `ResultTreeNavigator.java`, `ResultTreeNavigatorTest.java`.
9. **Release notes** (no test). One "Fixed" entry under 26.21.1.
   Files: `CHANGELOG.md`, `plugin.xml`.

Final check: `./gradlew build`, `./gradlew xTest`. Not covered by tests: the caret move in a running IDE.

## Tests touched by user-visible text

None. Only the changelog and change notes are new text; the result tree still shows Checkstyle's column.

## Deviations

- Cycle 7 (`e57e0f09`): the red was a compile failure (the test dropped the constructor's `module` argument at the same
  time), not the five assertions failing on 8.
