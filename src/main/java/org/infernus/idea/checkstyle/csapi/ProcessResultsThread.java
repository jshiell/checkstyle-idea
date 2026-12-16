package org.infernus.idea.checkstyle.csapi;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiInvalidElementAccessException;
import com.intellij.util.ThrowableRunnable;
import org.infernus.idea.checkstyle.checker.Problem;
import org.infernus.idea.checkstyle.checks.Check;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Paths;
import java.util.*;


public class ProcessResultsThread implements ThrowableRunnable<RuntimeException> {

    private static final Logger LOG = Logger.getInstance(ProcessResultsThread.class);

    private final boolean suppressErrors;
    private final List<Check> checks;
    private final int tabWidth;
    private final Optional<String> baseDir;
    private final List<Issue> errors;
    private final Map<String, PsiFile> fileNamesToPsiFiles;

    private final Map<PsiFile, List<Problem>> problems = new HashMap<>();


    private static final class Position {
        private final boolean afterEndOfLine;
        private final int offset;

        public static Position at(final int offset, final boolean afterEndOfLine) {
            return new Position(offset, afterEndOfLine);
        }

        public static Position at(final int offset) {
            return new Position(offset, false);
        }

        private Position(final int offset, final boolean afterEndOfLine) {
            this.offset = offset;
            this.afterEndOfLine = afterEndOfLine;
        }

        private PsiElement element(final PsiFile psiFile) {
            return psiFile.findElementAt(offset);
        }
    }


    public ProcessResultsThread(final boolean suppressErrors,
                                final List<Check> checks,
                                final int tabWidth,
                                final Optional<String> baseDir,
                                final List<Issue> errors,
                                final Map<String, PsiFile> fileNamesToPsiFiles) {
        this.suppressErrors = suppressErrors;
        this.checks = checks;
        this.tabWidth = tabWidth;
        this.baseDir = baseDir;
        this.errors = errors;
        this.fileNamesToPsiFiles = fileNamesToPsiFiles;
    }


    @Override
    public void run() {
        final Map<PsiFile, List<Integer>> lineStartCachesByFile = new HashMap<>();

        for (final Issue event : errors) {
            final PsiFile psiFile = fileNamesToPsiFiles.get(filenameFrom(event));
            if (psiFile == null) {
                LOG.info("Could not find mapping for file: " + event.fileName + " in " + fileNamesToPsiFiles);
                continue;
            }

            List<Integer> lineStartCache = lineStartCachesByFile.get(psiFile);
            if (lineStartCache == null) {
                // we cache the offset of each line as it is created, so as to
                // avoid retreating ground we've already covered.
                lineStartCache = new ArrayList<>();
                lineStartCache.add(0); // line 1 is offset 0

                lineStartCachesByFile.put(psiFile, lineStartCache);
            }

            processEvent(psiFile, lineStartCache, event);
        }
    }

    private String filenameFrom(final Issue event) {
        return baseDir
                .map(prefix -> withTrailingSeparator(prefix) + event.fileName)
                .map(this::normalisePath)
                .filter(normalisedFileName -> new File(normalisedFileName).exists())
                .orElseGet(() -> normalisePath(event.fileName));
    }

    private String normalisePath(final String prefixedFileName) {
        try {
            return Paths.get(prefixedFileName).normalize().toString();
        } catch (InvalidPathException e) {
            return prefixedFileName;  // cannot normalize
        }
    }

    private String withTrailingSeparator(final String path) {
        if (path != null && !path.endsWith(File.separator)) {
            return path + File.separator;
        }
        return path;
    }

    private void processEvent(final PsiFile psiFile, final List<Integer> lineStartCache, final Issue event) {
        if (additionalChecksFail(psiFile, event)) {
            return;
        }

        final Position position = findPosition(lineStartCache, event, psiFile.textToCharArray());
        final PsiElement victim = position.element(psiFile);

        if (victim != null) {
            addProblemTo(victim, psiFile, event, position.afterEndOfLine);
        } else {
            addProblemTo(psiFile, psiFile, event, false);
            LOG.debug("Couldn't find victim for error: " + event.fileName + "(" + event.lineNumber + ":"
                    + event.columnNumber + ") " + event.message);
        }
    }

    private void addProblemTo(final PsiElement victim,
                              final PsiFile psiFile,
                              @NotNull final Issue event,
                              final boolean afterEndOfLine) {
        try {
            addProblem(psiFile, new Problem(victim, event.message, event.severityLevel, event.lineNumber,
                    event.columnNumber, event.sourceName, afterEndOfLine, suppressErrors));
        } catch (PsiInvalidElementAccessException e) {
            LOG.warn("Element access failed", e);
        }
    }

    private boolean additionalChecksFail(final PsiFile psiFile, final Issue event) {
        for (final Check check : checks) {
            if (!check.process(psiFile, event.sourceName)) {
                return true;
            }
        }
        return false;
    }

    @NotNull
    private Position findPosition(final List<Integer> lineStartCache, final Issue event, final char[] text) {
        if (event.lineNumber == 0) {
            return Position.at(0);
        }

        final OptionalInt lineStart = lineStart(lineStartCache, event.lineNumber, text);
        if (lineStart.isEmpty()) {
            return Position.at(text.length - 1); // no such line: anchor on the end of the file
        }
        return positionInLine(lineStart.getAsInt(), event.columnNumber, text);
    }

    private OptionalInt lineStart(final List<Integer> lineStartCache, final int line, final char[] text) {
        for (int i = lineStartCache.getLast(); lineStartCache.size() < line && i < text.length; ++i) {
            if (isLineBreak(text, i)) {
                lineStartCache.add(i + 1);
            }
        }
        return line <= lineStartCache.size() ? OptionalInt.of(lineStartCache.get(line - 1)) : OptionalInt.empty();
    }

    /**
     * Find a Checkstyle column, which is 1-based with tabs expanded to the next tab stop.
     * Column 0 is the end of the previous line.
     */
    private Position positionInLine(final int lineStart, final int targetColumn, final char[] text) {
        if (targetColumn == 0) {
            final boolean afterEndOfLine = lineStart < text.length && Character.isWhitespace(text[lineStart]);
            return Position.at(lineStart - 1, afterEndOfLine);
        }

        int column = 0;
        int offset = lineStart;
        while (offset < text.length && !isLineBreak(text, offset)) {
            column = text[offset] == '\t' ? (column / tabWidth + 1) * tabWidth : column + 1;
            if (column >= targetColumn) {
                return Position.at(offset);
            }
            ++offset;
        }
        // the column is past the end of its line: anchor on the line's break, or the end of the file
        return Position.at(Math.min(offset, text.length - 1));
    }

    // CR, LF and CRLF all end lines, so only the LF of a CRLF counts
    private boolean isLineBreak(final char[] text, final int i) {
        return text[i] == '\n'
                || text[i] == '\r' && (i + 1 == text.length || text[i + 1] != '\n');
    }


    @NotNull
    public Map<PsiFile, List<Problem>> getProblems() {
        return Collections.unmodifiableMap(problems);
    }

    private void addProblem(final PsiFile psiFile, final Problem problem) {
        problems.computeIfAbsent(psiFile, key -> new ArrayList<>()).add(problem);
    }
}
