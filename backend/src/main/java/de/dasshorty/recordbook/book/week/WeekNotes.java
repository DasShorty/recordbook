package de.dasshorty.recordbook.book.week;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Week notes come from the frontend rich text editor as a small HTML subset.
 * Older notes are plain text, so both forms have to be handled.
 */
public final class WeekNotes {

    private static final Safelist ALLOWED = Safelist.none().addTags("p", "br", "strong", "em", "u", "s", "ul", "ol", "li");
    private static final Pattern HTML_TAGS = Pattern.compile("</?(p|br|ul|ol|li|strong|em|u|s)\\b", Pattern.CASE_INSENSITIVE);

    private WeekNotes() {
    }

    /** Strips everything except the allowed formatting tags; stored notes can never carry scripts or attributes. */
    public static String sanitize(String text) {
        if (text == null) {
            return null;
        }

        Document.OutputSettings settings = new Document.OutputSettings().prettyPrint(false);
        return Jsoup.clean(text, "", ALLOWED, settings);
    }

    /** One entry per line for the PDF export: lists become "- item" / "1. item", other formatting is dropped. */
    public static List<String> toPlainLines(String text) {
        List<String> lines = new ArrayList<>();

        if (text == null || text.isBlank()) {
            return lines;
        }

        if (!HTML_TAGS.matcher(text).find()) {
            for (String line : text.split("\\R")) {
                lines.add(line);
            }
            return lines;
        }

        Document document = Jsoup.parseBodyFragment(text);
        document.outputSettings().prettyPrint(false);
        document.select("br").after("\n");

        for (Element block : document.body().children()) {
            switch (block.tagName()) {
                case "ul" -> block.children().forEach(item -> addLines(lines, "- ", item));
                case "ol" -> {
                    int number = 1;
                    for (Element item : block.children()) {
                        addLines(lines, number++ + ". ", item);
                    }
                }
                default -> addLines(lines, "", block);
            }
        }

        return lines;
    }

    private static void addLines(List<String> lines, String prefix, Element element) {
        String[] parts = element.wholeText().split("\\R", -1);

        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].strip();
            if (i == 0 || !part.isEmpty()) {
                lines.add((i == 0 ? prefix : "  ") + part);
            }
        }
    }
}
