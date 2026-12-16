package org.infernus.idea.checkstyle.toolwindow;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.util.TextRange;
import com.intellij.psi.PsiElement;
import org.junit.jupiter.api.Test;

import static org.infernus.idea.checkstyle.toolwindow.ResultTreeNavigator.caretOffset;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ResultTreeNavigatorTest {

    // three lines, starting at offsets 0, 10 and 20
    private final Document document = aDocument();

    @Test
    public void theCaretGoesToAnElementStartingOnTheProblemLine() {
        assertEquals(14, caretOffset(anElementStartingAt(14), 2, document));
    }

    @Test
    public void theCaretStaysOnTheProblemLineWhenTheElementStartsAboveIt() {
        assertEquals(10, caretOffset(anElementStartingAt(9), 2, document));
    }

    @Test
    public void anInvalidElementPutsTheCaretAtTheStartOfTheLine() {
        PsiElement invalidElement = mock(PsiElement.class);
        when(invalidElement.getTextRange()).thenThrow(new IllegalStateException("invalid element"));

        assertEquals(10, caretOffset(invalidElement, 2, document));
    }

    @Test
    public void aFileLevelProblemUsesTheFirstLine() {
        assertEquals(0, caretOffset(anElementStartingAt(0), 0, document));
    }

    @Test
    public void aLinePastTheDocumentUsesTheLastLine() {
        assertEquals(20, caretOffset(anElementStartingAt(4), 9, document));
    }

    @Test
    public void theCaretNeverGoesPastTheEndOfTheDocument() {
        assertEquals(30, caretOffset(anElementStartingAt(45), 3, document));
    }

    @Test
    public void anEmptyDocumentPutsTheCaretAtTheStart() {
        assertEquals(0, caretOffset(anElementStartingAt(4), 2, mock(Document.class)));
    }

    private Document aDocument() {
        Document mockDocument = mock(Document.class);
        when(mockDocument.getLineCount()).thenReturn(3);
        when(mockDocument.getTextLength()).thenReturn(30);
        when(mockDocument.getLineStartOffset(0)).thenReturn(0);
        when(mockDocument.getLineStartOffset(1)).thenReturn(10);
        when(mockDocument.getLineStartOffset(2)).thenReturn(20);
        return mockDocument;
    }

    private PsiElement anElementStartingAt(final int offset) {
        PsiElement element = mock(PsiElement.class);
        when(element.isValid()).thenReturn(true);
        when(element.getTextRange()).thenReturn(TextRange.from(offset, 1));
        return element;
    }
}
