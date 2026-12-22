package de.dasshorty.recordbook.book.week;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

        List<WeekNotes.Block> blocks = WeekNotes.toBlocks("one\ntwo");
        assertEquals(2, blocks.size());
        assertEquals("two", blocks.get(1).runs().get(0).text());
    }

    @Test
    void htmlBecomesBlocksWithMarkersAndStyles() {
        List<WeekNotes.Block> blocks = WeekNotes.toBlocks(
                "<p>Intro <strong>bold</strong><br>more</p><ol><li><p>first</p></li><li><p>second</p><ul><li><p>nested</p></li></ul></li></ol><ul><li><p>x</p></li></ul>");

        assertEquals(List.of("", "1.", "2.", "-", "-"), blocks.stream().map(WeekNotes.Block::marker).toList());
        assertEquals(List.of(0, 0, 0, 1, 0), blocks.stream().map(WeekNotes.Block::level).toList());
        assertTrue(blocks.get(0).runs().stream().anyMatch(run -> run.bold() && run.text().equals("bold")));
        assertTrue(blocks.get(0).runs().stream().anyMatch(run -> run.text().equals("\n")));
        assertTrue(WeekNotes.toBlocks(null).isEmpty());
    }
}
