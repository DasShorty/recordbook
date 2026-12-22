package de.dasshorty.recordbook.pdf;

import de.dasshorty.recordbook.book.week.WeekNotes;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.util.Matrix;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lays out the formatted week notes (paragraphs, lists, bold, italic, underline, strike-through)
 * into lines of a fixed width and draws them. Bold uses the semi-bold font; italic is a sheared regular font
 * because no italic font is bundled.
 */
final class PdfNoteRenderer {

    private static final float LIST_INDENT = 16;
    private static final float ITALIC_SHEAR = 0.2f;
    private static final Pattern TOKEN = Pattern.compile("\\S+|\\s+");

    record Segment(String text, PDType0Font font, boolean italic, boolean underline, boolean strike, float x, float width) {
    }

    /** x values are offsets from the left edge of the note area. */
    record Line(String marker, float markerX, List<Segment> segments) {
    }

    private final PDType0Font regular;
    private final PDType0Font bold;
    private final float fontSize;

    PdfNoteRenderer(PDType0Font regular, PDType0Font bold, float fontSize) {
        this.regular = regular;
        this.bold = bold;
        this.fontSize = fontSize;
    }

    List<Line> layout(List<WeekNotes.Block> blocks, float maxWidth) throws IOException {
        List<Line> lines = new ArrayList<>();

        for (WeekNotes.Block block : blocks) {
            boolean listItem = !block.marker().isEmpty();
            String marker = listItem ? markerText(block.marker()) : "";
            float markerX = block.level() * LIST_INDENT;
            // long numbers ("10.") need more room than the standard indent
            float textX = listItem ? markerX + Math.max(LIST_INDENT, this.regular.getStringWidth(marker) / 1000 * this.fontSize + 5) : 0;
            layoutBlock(lines, block.runs(), marker, markerX, textX, maxWidth - textX);
        }

        return lines;
    }

    private String markerText(String marker) throws IOException {
        if (!marker.equals("-")) {
            return marker;
        }
        return "\u2022";
    }

    private void layoutBlock(List<Line> lines, List<WeekNotes.Run> runs, String marker, float markerX, float textX, float width) throws IOException {
        List<Segment> current = new ArrayList<>();
        float used = 0;
        String lineMarker = marker;
        boolean pendingSpace = false;
        WeekNotes.Run spaceStyle = null;

        for (WeekNotes.Run run : runs) {

            if (run.text().equals("\n")) {
                lines.add(new Line(lineMarker, markerX, current));
                lineMarker = "";
                current = new ArrayList<>();
                used = 0;
                pendingSpace = false;
                continue;
            }

            Matcher matcher = TOKEN.matcher(run.text());
            while (matcher.find()) {
                String token = matcher.group();

                if (Character.isWhitespace(token.charAt(0))) {
                    pendingSpace = !current.isEmpty();
                    spaceStyle = run;
                    continue;
                }

                for (String word : fit(token, run, width)) {
                    float wordWidth = widthOf(word, run);
                    float spaceWidth = pendingSpace ? widthOf(" ", spaceStyle) : 0;

                    if (!current.isEmpty() && used + spaceWidth + wordWidth > width) {
                        lines.add(new Line(lineMarker, markerX, current));
                        lineMarker = "";
                        current = new ArrayList<>();
                        used = 0;
                        spaceWidth = 0;
                    }

                    if (spaceWidth > 0) {
                        current.add(segment(" ", spaceStyle, textX + used, spaceWidth));
                        used += spaceWidth;
                    }

                    current.add(segment(word, run, textX + used, wordWidth));
                    used += wordWidth;
                    pendingSpace = false;
                }
            }
        }

        // an empty paragraph still takes one line, which keeps the blank lines of the note
        lines.add(new Line(lineMarker, markerX, current));
    }

    /** Splits a word that is wider than a whole line into pieces that fit. */
    private List<String> fit(String word, WeekNotes.Run style, float width) throws IOException {
        List<String> pieces = new ArrayList<>();
        StringBuilder piece = new StringBuilder();

        for (int i = 0; i < word.length(); i++) {
            piece.append(word.charAt(i));
            if (piece.length() > 1 && widthOf(piece.toString(), style) > width) {
                piece.setLength(piece.length() - 1);
                pieces.add(piece.toString());
                piece = new StringBuilder().append(word.charAt(i));
            }
        }

        pieces.add(piece.toString());
        return pieces;
    }

    private Segment segment(String text, WeekNotes.Run style, float x, float width) {
        return new Segment(PdfItemManager.printable(fontOf(style), text), fontOf(style), style.italic(), style.underline(), style.strike(), x, width);
    }

    private PDType0Font fontOf(WeekNotes.Run run) {
        return run.bold() ? this.bold : this.regular;
    }

    private float widthOf(String text, WeekNotes.Run style) throws IOException {
        PDType0Font font = fontOf(style);
        return font.getStringWidth(PdfItemManager.printable(font, text)) / 1000 * this.fontSize;
    }

    /** Draws one line with its baseline at y; x is the left edge of the note area. */
    void draw(PDPageContentStream contentStream, Line line, float x, float y) throws IOException {
        if (!line.marker().isEmpty()) {
            PdfItemManager.addText(contentStream, line.marker(), x + line.markerX(), y, this.regular, (int) this.fontSize);
        }

        for (Segment segment : line.segments()) {
            float left = x + segment.x();

            if (!segment.text().isBlank()) {
                contentStream.beginText();
                contentStream.setFont(segment.font(), this.fontSize);
                contentStream.setNonStrokingColor(0, 0, 0);
                contentStream.setTextMatrix(new Matrix(1, 0, segment.italic() ? ITALIC_SHEAR : 0, 1, left, y));
                contentStream.showText(segment.text());
                contentStream.endText();
            }

            if (segment.underline() || segment.strike()) {
                contentStream.setStrokingColor(0, 0, 0);
                contentStream.setLineWidth(0.6f);
                if (segment.underline()) {
                    contentStream.moveTo(left, y - 1.5f);
                    contentStream.lineTo(left + segment.width(), y - 1.5f);
                }
                if (segment.strike()) {
                    contentStream.moveTo(left, y + this.fontSize * 0.3f);
                    contentStream.lineTo(left + segment.width(), y + this.fontSize * 0.3f);
                }
                contentStream.stroke();
            }
        }
    }
}
