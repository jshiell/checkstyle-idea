package org.infernus.idea.checkstyle.csapi;

import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import org.infernus.idea.checkstyle.checker.Problem;
import org.junit.jupiter.api.Test;

import java.util.*;

import static java.util.Collections.singletonList;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ProcessResultsThreadTest {

    @Test
    public void fileWithMatchingPathIsLinked() {
        PsiFile expectedFile = aPsiFile();
        Map<String, PsiFile> fileNamesToPsiFiles = new HashMap<>();
        fileNamesToPsiFiles.put("aFileName", expectedFile);
        fileNamesToPsiFiles.put("anotherFileName", mock(PsiFile.class));

        ProcessResultsThread underTest = underTest(fileNamesToPsiFiles, singletonList(anIssueFor("aFileName")));
        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(expectedFile, singletonList(aProblemFor(expectedFile))));
    }

    @Test
    public void fileWithMatchingButDenormalisedPathIsLinked() {
        PsiFile expectedFile = aPsiFile();

        Map<String, PsiFile> fileNamesToPsiFiles = new HashMap<>();
        fileNamesToPsiFiles.put("aFileName", expectedFile);
        fileNamesToPsiFiles.put("anotherFileName", mock(PsiFile.class));

        List<Issue> events = singletonList(anIssueFor("foo/bar/../../aFileName"));

        ProcessResultsThread underTest = underTest(fileNamesToPsiFiles, events);

        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(expectedFile, singletonList(aProblemFor(expectedFile))));
    }

    @Test
    public void unknownFileMappingDoesNotAbortProcessingOfSubsequentEvents() {
        PsiFile expectedFile = aPsiFile();
        Map<String, PsiFile> fileNamesToPsiFiles = new HashMap<>();
        fileNamesToPsiFiles.put("knownFile", expectedFile);

        List<Issue> events = Arrays.asList(
                anIssueFor("unknownFile"),
                anIssueFor("knownFile"));

        ProcessResultsThread underTest = underTest(fileNamesToPsiFiles, events);
        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(expectedFile, singletonList(aProblemFor(expectedFile))));
    }

    @Test
    public void multiLineFileUsesCorrectOffsetForUncachedLines() {
        // "foo\nbar" — line 2, column 2 → index 5 (the 'a' in 'bar')
        PsiFile multiLineFile = mock(PsiFile.class);
        when(multiLineFile.textToCharArray()).thenReturn("foo\nbar".toCharArray());
        PsiElement expectedElement = mock(PsiElement.class);
        when(multiLineFile.findElementAt(5)).thenReturn(expectedElement);

        Map<String, PsiFile> fileNamesToPsiFiles = new HashMap<>();
        fileNamesToPsiFiles.put("multiLine", multiLineFile);

        Issue issue = new Issue("multiLine", 2, 2, "aMessage", SeverityLevel.Error, "com.checkstyle.rules.aCheck");
        ProcessResultsThread underTest = underTest(fileNamesToPsiFiles, singletonList(issue));
        underTest.run();

        Problem expectedProblem = new Problem(expectedElement, "aMessage", SeverityLevel.Error, 2, 2,
                "com.checkstyle.rules.aCheck", false, false);
        assertThat(underTest.getProblems(), hasEntry(multiLineFile, singletonList(expectedProblem)));
    }

    @Test
    public void lineZeroIssuePointsToFileStart() {
        PsiFile psiFile = mock(PsiFile.class);
        when(psiFile.textToCharArray()).thenReturn("import boo.*;".toCharArray());
        PsiElement fileElement = mock(PsiElement.class);
        when(psiFile.findElementAt(0)).thenReturn(fileElement);

        Map<String, PsiFile> fileNamesToPsiFiles = new HashMap<>();
        fileNamesToPsiFiles.put("aFileName", psiFile);

        Issue issue = new Issue("aFileName", 0, 3, "aMessage", SeverityLevel.Error, "com.checkstyle.rules.aCheck");
        ProcessResultsThread underTest = underTest(fileNamesToPsiFiles, singletonList(issue));
        underTest.run();

        Problem expectedProblem = new Problem(fileElement, "aMessage", SeverityLevel.Error, 0, 3,
                "com.checkstyle.rules.aCheck", false, false);
        assertThat(underTest.getProblems(), hasEntry(psiFile, singletonList(expectedProblem)));
    }

    @Test
    public void columnPastEndOfAnUncachedLineIsAnchoredOnThatLinesBreak() {
        PsiFile file = aFileContaining("foo\n    /**\nbar\n");
        PsiElement lineBreak = anElementAt(file, 11);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 8)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(lineBreak, 2, 8))));
    }

    @Test
    public void anAlreadyCachedLineGivesTheSameAnchor() {
        PsiFile file = aFileContaining("foo\n    /**\nbar\n");
        PsiElement laterLine = anElementAt(file, 12);
        PsiElement lineBreak = anElementAt(file, 11);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file),
                Arrays.asList(anIssueAt(3, 1), anIssueAt(2, 8)));
        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(file, Arrays.asList(aProblemAt(laterLine, 3, 1), aProblemAt(lineBreak, 2, 8))));
    }

    @Test
    public void columnPastEndOfATabIndentedLineIsAnchoredOnThatLinesBreak() {
        PsiFile file = aFileContaining("foo\n\t/**\nbar\n");
        PsiElement lineBreak = anElementAt(file, 8);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 8)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(lineBreak, 2, 8))));
    }

    @Test
    public void linesCachedBeforeStoppingEarlyRemainCorrect() {
        PsiFile file = aFileContaining("foo\n    /**\nbar\nbaz");
        PsiElement lineBreak = anElementAt(file, 11);
        PsiElement lastLine = anElementAt(file, 16);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file),
                Arrays.asList(anIssueAt(2, 8), anIssueAt(4, 1)));
        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(file, Arrays.asList(aProblemAt(lineBreak, 2, 8), aProblemAt(lastLine, 4, 1))));
    }

    @Test
    public void columnPastEndOfTheLastLineIsAnchoredOnItsLastCharacter() {
        PsiFile file = aFileContaining("foo\n    /**");
        PsiElement lastCharacter = anElementAt(file, 10);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 8)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(lastCharacter, 2, 8))));
    }

    @Test
    public void columnPastEndOfACrLfLineIsAnchoredOnTheCarriageReturn() {
        PsiFile file = aFileContaining("foo\r\n    /**\r\nbar");
        PsiElement carriageReturn = anElementAt(file, 12);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 8)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(carriageReturn, 2, 8))));
    }

    @Test
    public void columnZeroIsAnchoredAfterTheEndOfThePreviousLine() {
        PsiFile file = aFileContaining("foo\n  bar");
        PsiElement previousLineBreak = anElementAt(file, 3);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 0)));
        underTest.run();

        Problem expectedProblem = new Problem(previousLineBreak, "aMessage", SeverityLevel.Error, 2, 0,
                "com.checkstyle.rules.aCheck", true, false);
        assertThat(underTest.getProblems(), hasEntry(file, singletonList(expectedProblem)));
    }

    @Test
    public void aTabAdvancesToTheNextTabStop() {
        PsiFile file = aFileContaining("x\na\tb");
        PsiElement afterTab = anElementAt(file, 4);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 5)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(afterTab, 2, 5))));
    }

    @Test
    public void aColumnInsideATabIsAnchoredOnTheTab() {
        PsiFile file = aFileContaining("x\na\tb");
        PsiElement tab = anElementAt(file, 3);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 2)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(tab, 2, 2))));
    }

    @Test
    public void aLineNumberPastTheLastLineIsAnchoredOnTheLastCharacter() {
        PsiFile file = aFileContaining("foo\nbar");
        PsiElement lastCharacter = anElementAt(file, 6);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(5, 1)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(lastCharacter, 5, 1))));
    }

    @Test
    public void columnZeroOfTheFirstLineIsAProblemOnTheFile() {
        PsiFile file = aFileContaining("foo");

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(1, 0)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(file, 1, 0))));
    }

    @Test
    public void aLoneCarriageReturnEndsALine() {
        PsiFile file = aFileContaining("foo\rbar");
        PsiElement expectedElement = anElementAt(file, 5);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 2)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(expectedElement, 2, 2))));
    }

    @Test
    public void theLineAfterATrailingNewLineIsAnchoredOnThatNewLine() {
        PsiFile file = aFileContaining("foo\n");
        PsiElement newLine = anElementAt(file, 3);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file), singletonList(anIssueAt(2, 1)));
        underTest.run();

        assertThat(underTest.getProblems(), hasEntry(file, singletonList(aProblemAt(newLine, 2, 1))));
    }

    @Test
    public void columnZeroOfAnAlreadyCachedLineIsAnchoredAfterTheEndOfThePreviousLine() {
        PsiFile file = aFileContaining("foo\n  bar");
        PsiElement indentation = anElementAt(file, 4);
        PsiElement previousLineBreak = anElementAt(file, 3);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file),
                Arrays.asList(anIssueAt(2, 1), anIssueAt(2, 0)));
        underTest.run();

        Problem afterEndOfPreviousLine = new Problem(previousLineBreak, "aMessage", SeverityLevel.Error, 2, 0,
                "com.checkstyle.rules.aCheck", true, false);
        assertThat(underTest.getProblems(),
                hasEntry(file, Arrays.asList(aProblemAt(indentation, 2, 1), afterEndOfPreviousLine)));
    }

    @Test
    public void tabsOnAnAlreadyCachedLineAdvanceToTheNextTabStop() {
        PsiFile file = aFileContaining("foo\n\tbar\nx");
        PsiElement laterLine = anElementAt(file, 9);
        PsiElement afterTab = anElementAt(file, 5);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file),
                Arrays.asList(anIssueAt(3, 1), anIssueAt(2, 5)));
        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(file, Arrays.asList(aProblemAt(laterLine, 3, 1), aProblemAt(afterTab, 2, 5))));
    }

    @Test
    public void aColumnFarPastAnAlreadyCachedLineStaysOnThatLine() {
        PsiFile file = aFileContaining("foo\n\tbar\nx");
        PsiElement laterLine = anElementAt(file, 9);
        PsiElement lineBreak = anElementAt(file, 8);

        ProcessResultsThread underTest = underTest(Map.of("aFileName", file),
                Arrays.asList(anIssueAt(3, 1), anIssueAt(2, 20)));
        underTest.run();

        assertThat(underTest.getProblems(),
                hasEntry(file, Arrays.asList(aProblemAt(laterLine, 3, 1), aProblemAt(lineBreak, 2, 20))));
    }

    private PsiFile aFileContaining(final String text) {
        PsiFile file = mock(PsiFile.class);
        when(file.textToCharArray()).thenReturn(text.toCharArray());
        return file;
    }

    private PsiElement anElementAt(final PsiFile file, final int offset) {
        PsiElement element = mock(PsiElement.class);
        when(file.findElementAt(offset)).thenReturn(element);
        return element;
    }

    private Issue anIssueAt(final int line, final int column) {
        return new Issue("aFileName", line, column, "aMessage", SeverityLevel.Error, "com.checkstyle.rules.aCheck");
    }

    private Problem aProblemAt(final PsiElement element, final int line, final int column) {
        return new Problem(element, "aMessage", SeverityLevel.Error, line, column,
                "com.checkstyle.rules.aCheck", false, false);
    }

    private ProcessResultsThread underTest(final Map<String, PsiFile> fileNamesToPsiFiles, final List<Issue> events) {
        return new ProcessResultsThread(
                false, Collections.emptyList(), 4, Optional.empty(), events, fileNamesToPsiFiles);
    }

    private PsiElement psiElement = mock(PsiElement.class);

    private PsiFile aPsiFile() {
        PsiFile expectedFile = mock(PsiFile.class);
        when(expectedFile.textToCharArray()).thenReturn("import boo.*;".toCharArray());
        when(expectedFile.findElementAt(6)).thenReturn(psiElement);
        return expectedFile;
    }

    private Issue anIssueFor(final String aFileName) {
        return new Issue(aFileName, 1, 7, "aMessage", SeverityLevel.Error, "com.checkstyle.rules.aCheck");
    }

    private Problem aProblemFor(final PsiFile expectedFile) {
        return new Problem(psiElement, "aMessage", SeverityLevel.Error, 1, 7, "com.checkstyle.rules.aCheck", false, false);
    }

}
