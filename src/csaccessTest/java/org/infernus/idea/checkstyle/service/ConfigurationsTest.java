package org.infernus.idea.checkstyle.service;

import com.puppycrawl.tools.checkstyle.api.Configuration;
import org.infernus.idea.checkstyle.csapi.TabWidthAndBaseDirProvider;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;


public class ConfigurationsTest {
    private static final int CHECKSTYLE_DEFAULT_TAB_WIDTH = 8;

    private TabWidthAndBaseDirProvider createClassUnderTest(final Configuration pConfig) {
        return new Configurations(pConfig);
    }


    @Test
    public void aDefaultTabWidthIsEightIsUsedWhenNoTabWidthPropertyIsPresent() {
        final Configuration config = ConfigurationBuilder.checker().build();
        assertEquals(CHECKSTYLE_DEFAULT_TAB_WIDTH, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void testNoTreeWalkerUseDefault() {
        final Configuration config = ConfigurationBuilder.checker().withChild(
                ConfigurationBuilder.config("FileTabCharacter")).build();
        assertEquals(CHECKSTYLE_DEFAULT_TAB_WIDTH, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void tabWidthPropertyValueIsReturnedWhenPresent() {
        final Configuration config = ConfigurationBuilder.checker().withChild(
                ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", "7")).build();
        assertEquals(7, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void aTabWidthPropertyWithANonIntegerValueReturnsTheDefault() {
        final Configuration config = ConfigurationBuilder.checker().withChild(
                ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", "dd")).build();
        assertEquals(CHECKSTYLE_DEFAULT_TAB_WIDTH, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void aTabWidthPropertyWithNoValueReturnsTheDefault() {
        final Configuration config = ConfigurationBuilder.checker().withChild(
                ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", "")).build();
        assertEquals(CHECKSTYLE_DEFAULT_TAB_WIDTH, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void tabWidthNullAttribute() {
        final Configuration config = ConfigurationBuilder.checker().withChild(
                ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", null)).build();
        assertEquals(CHECKSTYLE_DEFAULT_TAB_WIDTH, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void checkerTabWidthIsUsedWhenTreeWalkerHasNone() {
        final Configuration config = ConfigurationBuilder.checker().withAttribute("tabWidth", "5")
                .withChild(ConfigurationBuilder.config("TreeWalker")).build();
        assertEquals(5, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void treeWalkerTabWidthOverridesCheckerTabWidth() {
        final Configuration config = ConfigurationBuilder.checker().withAttribute("tabWidth", "5")
                .withChild(ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", "7")).build();
        assertEquals(7, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void anUnparseableTreeWalkerTabWidthFallsBackToCheckerTabWidth() {
        final Configuration config = ConfigurationBuilder.checker().withAttribute("tabWidth", "5")
                .withChild(ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", "dd")).build();
        assertEquals(5, createClassUnderTest(config).tabWidth());
    }


    @Test
    public void testBaseDir() {
        final Configuration config = ConfigurationBuilder.checker().withChild(
                ConfigurationBuilder.config("TreeWalker").withAttribute("tabWidth", "7")).build();
        assertEquals(Optional.empty(), createClassUnderTest(config).baseDir());
    }


    @Test
    public void testBaseDirFromAttribute() {
        final Configuration config = ConfigurationBuilder.checker().withAttribute("foo", "bar")
                .withAttribute("basedir", "/some/dir").build();
        assertEquals(Optional.of("/some/dir"), createClassUnderTest(config).baseDir());
    }
}
