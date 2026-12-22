package de.dasshorty.recordbook.pdf;

import de.dasshorty.recordbook.book.WeekDateHelper;
import de.dasshorty.recordbook.book.week.BookWeek;
import de.dasshorty.recordbook.book.week.WeekNotes;
import de.dasshorty.recordbook.book.week.day.BookDay;
import de.dasshorty.recordbook.book.week.day.Presence;
import de.dasshorty.recordbook.book.week.day.PresenceLocation;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.*;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class PdfSiteConverter {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Locale GERMAN_LOCALE = Locale.GERMAN;
    private static final float NOTES_X = 120;
    private static final int NOTES_WIDTH = 450;
    private static final float NOTES_LINE_HEIGHT = 15;

    private final PDDocument pdDocument;
    private final PDType0Font font;
    private final PDType0Font semiBold;
    private final PDImageXObject backgroundImage;
    private final PdfNoteRenderer noteRenderer;

    public PdfSiteConverter(PDDocument pdDocument) throws IOException {
        this.pdDocument = pdDocument;
        // loaded once per document, otherwise every page embeds its own copy of the fonts and the image
        this.font = PdfFontManager.getInterNormal(pdDocument);
        this.semiBold = PdfFontManager.getSemiBoldInter(pdDocument);
        this.backgroundImage = PDImageXObject.createFromByteArray(
                pdDocument,
                PdfAssetHandler.loadAssetAsByteArray("jpeg/pdf-export_page-background.jpg"),
                "default_background_svg_image"
        );
        this.noteRenderer = new PdfNoteRenderer(this.font, this.semiBold, 12);
    }

    private PDPage newPage() throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        this.pdDocument.addPage(page);
        return page;
    }

    private void drawBackground(PDPageContentStream contentStream, PDPage page) throws IOException {
        contentStream.drawImage(this.backgroundImage, 0, 0, page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
    }

    public void addWeekPage(BookWeek week) throws IOException {

        List<PdfNoteRenderer.Line> noteLines = this.noteRenderer.layout(WeekNotes.toBlocks(week.getText()), NOTES_WIDTH);
        PDPage page = this.newPage();
        int nextNoteLine;

        try (PDPageContentStream contentStream = new PDPageContentStream(this.pdDocument, page)) {
            this.drawBackground(contentStream, page);
            nextNoteLine = this.drawWeekPage(contentStream, page, week, noteLines);
        }

        // notes that did not fit on the week page continue on extra pages
        while (nextNoteLine < noteLines.size()) {
            nextNoteLine = this.addNotesContinuationPage(week, noteLines, nextNoteLine);
        }
    }

    private int addNotesContinuationPage(BookWeek week, List<PdfNoteRenderer.Line> noteLines, int firstLine) throws IOException {
        PDPage page = this.newPage();
        float centerX = page.getMediaBox().getWidth() / 2;
        int next = firstLine;

        try (PDPageContentStream contentStream = new PDPageContentStream(this.pdDocument, page)) {
            this.drawBackground(contentStream, page);

            PdfItemManager.addCenteredText(contentStream, "WOCHENAKTIVITÄTEN (FORTSETZUNG)", centerX, 740, semiBold, 18);
            PdfItemManager.addCenteredText(contentStream, "Kalenderwoche " + week.getCalendarWeek() + " – Jahr " + week.getYear(), centerX, 715, font, 14);

            float y = 680;
            while (next < noteLines.size() && y >= 100) {
                this.noteRenderer.draw(contentStream, noteLines.get(next++), NOTES_X, y);
                y -= NOTES_LINE_HEIGHT;
            }
        }

        return next;
    }

    /** Draws the week page and returns the index of the first note line that did not fit. */
    private int drawWeekPage(PDPageContentStream contentStream, PDPage page, BookWeek week, List<PdfNoteRenderer.Line> noteLines) throws IOException {

        // Header section
        float pageWidth = page.getMediaBox().getWidth();
        float centerX = pageWidth / 2;

        PdfItemManager.addCenteredText(contentStream, "WOCHENÜBERSICHT", centerX, 740, semiBold, 24);

        var fromDate = WeekDateHelper.getFirstDayOfWeek(week.getYear(), week.getCalendarWeek());
        var toDate = WeekDateHelper.getLastDayOfWeek(week.getYear(), week.getCalendarWeek());

        var fromDateString = fromDate.format(DATE_FORMATTER);
        var toDateString = toDate.format(DATE_FORMATTER);

        PdfItemManager.addCenteredText(contentStream, fromDateString + " - " + toDateString, centerX, 715, font, 14);
        PdfItemManager.addCenteredText(contentStream, "Kalenderwoche " + week.getCalendarWeek() + " – Jahr " + week.getYear(), centerX, 695, font, 14);

        // Purple header rectangle for activities section
        Color purpleHeaderColor = new Color(225, 210, 249, 50);
        PdfItemManager.drawRectangle(contentStream, 0, 545, (int) pageWidth, 130, purpleHeaderColor);

        // Week activities section
        float activitiesY = 640;
        PdfItemManager.addText(contentStream, "Wochenaktivitäten", 120, activitiesY, semiBold, 14);

        // Week text/activities; whatever does not fit above the day section continues on an extra page
        float textY = activitiesY - 20;
        int nextNoteLine = 0;
        while (nextNoteLine < noteLines.size() && textY >= 550) {
            this.noteRenderer.draw(contentStream, noteLines.get(nextNoteLine++), NOTES_X, textY);
            textY -= NOTES_LINE_HEIGHT;
        }

        // Days table section
        float tableStartY = 490;
        float rowHeight = 43;
        float leftMargin = 120;

        // Table headers
        PdfItemManager.addText(contentStream, "Tag", leftMargin, tableStartY + 5, semiBold, 14);
        PdfItemManager.addText(contentStream, "Anwesenheit", 215, tableStartY + 5, semiBold, 14);
        PdfItemManager.addText(contentStream, "Ort", 330, tableStartY + 5, semiBold, 14);
        PdfItemManager.addText(contentStream, "Zeit", 425, tableStartY + 5, semiBold, 14);

        // Sort days by date
        List<BookDay> sortedDays = week.getDays().stream()
                .sorted(Comparator.comparing(BookDay::getDate))
                .toList();

        // Draw each day
        float currentY = tableStartY - rowHeight;
        for (BookDay day : sortedDays) {
            drawDayRow(contentStream, day, leftMargin, currentY, font);
            currentY -= rowHeight;
        }

        // Trainer signature section; the week has no accept date, so none is printed
        float signatureY = 100;
        String signatureText;
        if (week.getSignedFromTrainer() != null) {
            var trainer = week.getSignedFromTrainer();
            signatureText = String.format(
                    "Ausbilder %s %s hat die Woche %d angenommen",
                    trainer.getForename(),
                    trainer.getSurname(),
                    week.getCalendarWeek()
            );
        } else {
            signatureText = week.isLocked()
                    ? "Eingereicht, noch nicht vom Ausbilder bestätigt"
                    : "Entwurf, noch nicht eingereicht";
        }
        PdfItemManager.addCenteredText(contentStream, signatureText, centerX, signatureY, font, 10);

        return nextNoteLine;
    }

    private void drawDayRow(PDPageContentStream contentStream, BookDay day, float x, float y,
                            PDType0Font font) throws IOException {
        LocalDate date = day.getDate();

        // Day name and date
        String dayName = date.getDayOfWeek().getDisplayName(TextStyle.FULL, GERMAN_LOCALE);
        dayName = dayName.substring(0, 1).toUpperCase() + dayName.substring(1);

        PdfItemManager.addText(contentStream, dayName, x, y + 17, font, 14);
        PdfItemManager.addText(contentStream, date.format(DATE_FORMATTER), x, y + 3, font, 9);

        // Presence status
        String presenceText = formatPresence(day.getPresence());
        PdfItemManager.addText(contentStream, presenceText, x + 95, y + 10, font, 14);

        // Location
        String locationText = formatLocation(day.getPresenceLocation());
        PdfItemManager.addText(contentStream, locationText, x + 210, y + 10, font, 14);

        // Hours
        String hoursText = String.format("%02dh:%02dm", day.getHours(), day.getMinutes());
        PdfItemManager.addText(contentStream, hoursText, x + 305, y + 10, font, 14);
    }

    private String formatPresence(Presence presence) {
        if (presence == null) return "-";
        return switch (presence) {
            case PRESENT -> "anwesend";
            case VACATION -> "Urlaub";
            case COMPENSATORY_TIME -> "Ausgleichszeit";
            case ABSENCE -> "abwesend";
        };
    }

    private String formatLocation(PresenceLocation location) {
        if (location == null) return "-";
        return switch (location) {
            case WORK -> "Betrieb";
            case SCHOOL -> "Schule";
            case GUIDANCE -> "Anleitung";
            case SICKNESS -> "Krankheit";
            default -> "-";
        };
    }
}
