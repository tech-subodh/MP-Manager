package io.github.techsubodh.ui.common.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class FloatingMenuPrefsTest {

    @Test
    public void defaultCatalogMatchesExpectedSections() {
        FloatingMenuPrefs.Config cfg = FloatingMenuPrefs.defaultConfig(FloatingMenuPrefs.STYLE_ICON_AND_TEXT);
        assertEquals(FloatingMenuPrefs.STYLE_ICON_AND_TEXT, cfg.style);
        assertEquals(Arrays.asList(
                FloatingMenuPrefs.ID_SEARCH,
                FloatingMenuPrefs.ID_OPEN,
                FloatingMenuPrefs.ID_SELECT,
                FloatingMenuPrefs.ID_SELECT_ALL,
                FloatingMenuPrefs.ID_CUT,
                FloatingMenuPrefs.ID_COPY,
                FloatingMenuPrefs.ID_PASTE,
                FloatingMenuPrefs.ID_FUNCTION_MENUS,
                FloatingMenuPrefs.ID_RANGE_SEARCH,
                FloatingMenuPrefs.ID_TRANSLATE
        ), cfg.firstLevel);
        assertEquals(Arrays.asList(
                FloatingMenuPrefs.ID_TEXT_TRANSFER,
                FloatingMenuPrefs.ID_CUSTOMIZE
        ), cfg.secondLevel);
        assertEquals(Arrays.asList(
                FloatingMenuPrefs.ID_TOGGLE_COMMENT,
                FloatingMenuPrefs.ID_SHARE,
                FloatingMenuPrefs.ID_DELETE
        ), cfg.hidden);
        assertEquals(15, FloatingMenuPrefs.catalog().size());
    }

    @Test
    public void reconcileDeduplicatesDropsUnknownAndRestoresMissing() {
        FloatingMenuPrefs.Config cfg = FloatingMenuPrefs.reconcile(
                "bogus_style",
                Arrays.asList("paste", "unknown_id", "paste", "share"),
                Arrays.asList("cut", "share"),
                Collections.singletonList("customize")
        );
        assertEquals(FloatingMenuPrefs.STYLE_ICON_AND_TEXT, cfg.style);
        assertEquals(FloatingMenuPrefs.ID_PASTE, cfg.firstLevel.get(0));
        assertEquals(FloatingMenuPrefs.ID_SHARE, cfg.firstLevel.get(1));
        assertFalse(cfg.firstLevel.contains("unknown_id"));
        assertTrue(cfg.secondLevel.contains(FloatingMenuPrefs.ID_CUT));
        assertFalse(cfg.secondLevel.contains(FloatingMenuPrefs.ID_SHARE));
        assertTrue(cfg.hidden.contains(FloatingMenuPrefs.ID_CUSTOMIZE));
        assertEquals(15, cfg.firstLevel.size() + cfg.secondLevel.size() + cfg.hidden.size());
    }

    @Test
    public void styleNormalizationHandlesAllModes() {
        assertEquals(FloatingMenuPrefs.STYLE_ICON_ONLY, FloatingMenuPrefs.normalizeStyle("icon_only"));
        assertEquals(FloatingMenuPrefs.STYLE_TEXT_ONLY, FloatingMenuPrefs.normalizeStyle("text_only"));
        assertEquals(FloatingMenuPrefs.STYLE_ICON_AND_TEXT, FloatingMenuPrefs.normalizeStyle("icon_and_text"));
        assertEquals(FloatingMenuPrefs.STYLE_ICON_AND_TEXT, FloatingMenuPrefs.normalizeStyle(null));
    }

    @Test
    public void csvRoundTripAndKnownIds() {
        assertNull(FloatingMenuPrefs.parseCsv(null));
        assertTrue(FloatingMenuPrefs.parseCsv("").isEmpty());
        List<String> input = Arrays.asList(FloatingMenuPrefs.ID_PASTE, FloatingMenuPrefs.ID_COPY);
        assertEquals(input, FloatingMenuPrefs.parseCsv(FloatingMenuPrefs.joinCsv(input)));
        assertTrue(FloatingMenuPrefs.isKnownId(FloatingMenuPrefs.ID_CUSTOMIZE));
        assertFalse(FloatingMenuPrefs.isKnownId("missing_action"));
    }
}
