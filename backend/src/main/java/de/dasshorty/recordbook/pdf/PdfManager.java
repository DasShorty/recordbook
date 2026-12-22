package de.dasshorty.recordbook.pdf;

import de.dasshorty.recordbook.book.Book;
import de.dasshorty.recordbook.book.week.BookWeek;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Comparator;
import java.util.List;

public class PdfManager {

    public static ByteArrayOutputStream createPdf(Book book) throws IOException {

        List<BookWeek> weeks = book.getWeeks().stream()
                .sorted(Comparator.comparingInt(BookWeek::getYear).thenComparingInt(BookWeek::getCalendarWeek))
                .toList();

        try (PDDocument document = new PDDocument()) {

            PdfSiteConverter pdfSiteConverter = new PdfSiteConverter(document);
            for (BookWeek week : weeks) {
                pdfSiteConverter.addWeekPage(week);
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            document.save(outputStream);
            return outputStream;
        }
    }

}
