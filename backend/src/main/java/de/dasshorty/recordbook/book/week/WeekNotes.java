package de.dasshorty.recordbook.book.week;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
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

    /** A formatted piece of text. A run with the text "\n" is a line break. */
    public record Run(String text, boolean bold, boolean italic, boolean underline, boolean strike) {
    }

    /** A paragraph or list item. The marker is "" (paragraph), "-" (bullet) or "1." (numbered). */
    public record Block(int level, String marker, List<Run> runs) {
    }

    /** Structure for the PDF export; plain-text notes become one paragraph per line. */
    public static List<Block> toBlocks(String text) {
        List<Block> blocks = new ArrayList<>();

        if (text == null || text.isBlank()) {
            return blocks;
        }

        if (!HTML_TAGS.matcher(text).find()) {
            for (String line : text.split("\\R")) {
                blocks.add(new Block(0, "", List.of(new Run(line, false, false, false, false))));
            }
            return blocks;
        }

        Document document = Jsoup.parseBodyFragment(text);

        for (Node node : document.body().childNodes()) {
            if (node instanceof Element element && isList(element)) {
                addList(blocks, element, 0);
            } else {
                blocks.add(new Block(0, "", inlineRuns(node)));
            }
        }

        return blocks;
    }

    private static boolean isList(Element element) {
        return element.tagName().equals("ul") || element.tagName().equals("ol");
    }

    private static void addList(List<Block> blocks, Element list, int level) {
        int number = 1;

        for (Element item : list.children()) {
            String marker = list.tagName().equals("ol") ? number++ + "." : "-";
            List<Run> runs = new ArrayList<>();
            List<Element> nested = new ArrayList<>();

            for (Node child : item.childNodes()) {
                if (child instanceof Element element && isList(element)) {
                    nested.add(element);
                } else {
                    if (!runs.isEmpty() && child instanceof Element element && element.tagName().equals("p")) {
                        runs.add(new Run("\n", false, false, false, false));
                    }
                    runs.addAll(inlineRuns(child));
                }
            }

            blocks.add(new Block(level, marker, runs));
            nested.forEach(inner -> addList(blocks, inner, level + 1));
        }
    }

    private static List<Run> inlineRuns(Node node) {
        List<Run> runs = new ArrayList<>();
        collectRuns(node, false, false, false, false, runs);
        return runs;
    }

    private static void collectRuns(Node node, boolean bold, boolean italic, boolean underline, boolean strike, List<Run> runs) {
        if (node instanceof TextNode textNode) {
            runs.add(new Run(textNode.getWholeText(), bold, italic, underline, strike));
            return;
        }

        if (!(node instanceof Element element)) {
            return;
        }

        switch (element.tagName()) {
            case "br" -> runs.add(new Run("\n", bold, italic, underline, strike));
            case "strong" -> element.childNodes().forEach(child -> collectRuns(child, true, italic, underline, strike, runs));
            case "em" -> element.childNodes().forEach(child -> collectRuns(child, bold, true, underline, strike, runs));
            case "u" -> element.childNodes().forEach(child -> collectRuns(child, bold, italic, true, strike, runs));
            case "s" -> element.childNodes().forEach(child -> collectRuns(child, bold, italic, underline, true, runs));
            default -> element.childNodes().forEach(child -> collectRuns(child, bold, italic, underline, strike, runs));
        }
    }
}
