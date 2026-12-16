package org.infernus.idea.checkstyle.service;

import java.util.Optional;

import com.puppycrawl.tools.checkstyle.api.CheckstyleException;
import com.puppycrawl.tools.checkstyle.api.Configuration;
import org.infernus.idea.checkstyle.csapi.TabWidthAndBaseDirProvider;
import org.jetbrains.annotations.NotNull;
import static java.util.Optional.empty;
import static java.util.Optional.ofNullable;

public class Configurations implements TabWidthAndBaseDirProvider {

    private static final String TREE_WALKER_ELEMENT = "TreeWalker";
    private static final int DEFAULT_CHECKSTYLE_TAB_SIZE = 8;

    private final Configuration rootElement;

    public Configurations(@NotNull final Configuration rootElement) {
        this.rootElement = rootElement;
    }

    // as Checkstyle does: TreeWalker's tabWidth, else Checker's (the root element)
    public int tabWidth() {
        final int checkerTabWidth = intValueOrDefault(getPropertyOrNull(rootElement, "tabWidth"), DEFAULT_CHECKSTYLE_TAB_SIZE);
        for (final Configuration currentChild : rootElement.getChildren()) {
            if (TREE_WALKER_ELEMENT.equals(currentChild.getName())) {
                return intValueOrDefault(getPropertyOrNull(currentChild, "tabWidth"), checkerTabWidth);
            }
        }
        return checkerTabWidth;
    }

    public Optional<String> baseDir() {
        for (final String propertyName : rootElement.getPropertyNames()) {
            if ("basedir".equals(propertyName)) {
                return ofNullable(getPropertyOrNull(rootElement, "basedir"));
            }
        }
        return empty();
    }

    private int intValueOrDefault(final String value, final int defaultValue) {
        if (value != null) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException ignored) {
            }
        }
        return defaultValue;
    }

    private String getPropertyOrNull(final Configuration element, final String attributeName) {
        try {
            return element.getProperty(attributeName);
        } catch (CheckstyleException e) {
            return null;
        }
    }
}
