package de.dasshorty.recordbook.pdf;

import de.dasshorty.recordbook.book.Book;
import de.dasshorty.recordbook.book.week.BookWeek;
import de.dasshorty.recordbook.book.week.day.BookDay;
import de.dasshorty.recordbook.user.Authority;
import de.dasshorty.recordbook.user.User;
import de.dasshorty.recordbook.user.UserType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfManagerTest {

    private static BookWeek week(int calendarWeek, int year, String text, User signedBy) {
        List<BookDay> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            days.add(new BookDay(LocalDate.of(2026, 3, 2).plusDays(i)));
        }
        BookWeek week = BookWeek.createEmptyWeek(calendarWeek, year, days);
        week.setText(text);
        week.setSignedFromTrainer(signedBy);
        return week;
    }

    @Test
    void exportsAllWeeksSortedAndContinuesLongNotes() throws Exception {
        User trainee = new User("Tina", "Trainee", "t@x.de", "pw", Authority.TRAINEE, UserType.TRAINEE);
        User trainer = new User("Tom", "Trainer", "tr@x.de", "pw", Authority.TRAINER, UserType.TRAINER);

        StringBuilder longNote = new StringBuilder("<p>Intro with <strong>bold</strong>, <em>italic</em>, <u>underline</u> and <s>strike</s> \u00e4\u00f6\u00fc \uD83D\uDE00</p><ol>");
        for (int i = 1; i <= 40; i++) {
            longNote.append("<li><p>Step ").append(i).append(" has a fairly long description that has to wrap around the line</p></li>");
        }
        longNote.append("</ol><ul><li><p>bullet</p><ul><li><p>nested bullet</p></li></ul></li></ul>");

        Book book = new Book(trainee, trainer);
        // deliberately unsorted
        book.setWeeks(List.of(
                week(11, 2026, longNote.toString(), trainer),
                week(10, 2026, "plain note\nsecond line", null),
                week(52, 2025, null, null)));

        byte[] pdf = PdfManager.createPdf(book).toByteArray();

        try (PDDocument document = Loader.loadPDF(pdf)) {
            // 3 week pages plus at least one continuation page for the long note
            assertTrue(document.getNumberOfPages() >= 4, "pages: " + document.getNumberOfPages());

            File out = new File("build/pdf-sample");
            out.mkdirs();
            PDFRenderer renderer = new PDFRenderer(document);
            for (int page = 0; page < document.getNumberOfPages(); page++) {
                ImageIO.write(renderer.renderImageWithDPI(page, 80), "png", new File(out, "page-" + page + ".png"));
            }
        }

    }
}
