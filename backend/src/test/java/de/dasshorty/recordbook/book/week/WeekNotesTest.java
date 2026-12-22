package de.dasshorty.recordbook.book.week;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class WeekNotesTest {

    @Test
    void sanitizeKeepsFormattingAndDropsScriptsAndAttributes() {
        String clean = WeekNotes.sanitize("<p onclick=\"x()\">Hi <strong>you</strong></p><script>alert(1)</script><ul><li>a</li></ul>");

        assertEquals("<p>Hi <strong>you</strong></p><ul><li>a</li></ul>", clean);
        assertNull(WeekNotes.sanitize(null));
    }

    @Test
    void plainTextStaysPlainAndIsEscaped() {
        assertEquals("a &lt; b", WeekNotes.sanitize("a < b"));
        assertEquals(List.of("one", "two"), WeekNotes.toPlainLines("one\ntwo"));
    }

    @Test
    void listsBecomePrefixedLinesForThePdf() {
        List<String> lines = WeekNotes.toPlainLines("<p>Intro<br>more</p><ol><li><p>first</p></li><li><p>second</p></li></ol><ul><li><p>x</p></li></ul>");

        assertEquals(List.of("Intro", "  more", "1. first", "2. second", "- x"), lines);
        assertFalse(WeekNotes.toPlainLines(null).iterator().hasNext());
    }
}
