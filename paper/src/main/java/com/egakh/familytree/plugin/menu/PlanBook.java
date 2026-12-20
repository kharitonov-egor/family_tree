package com.egakh.familytree.plugin.menu;

import com.egakh.familytree.breeding.BreedingPlan;
import com.egakh.familytree.menu.MenuText;
import com.egakh.familytree.plugin.text.PlanLines;
import com.egakh.familytree.plugin.text.Text;
import com.egakh.familytree.plugin.text.VanillaLang;

import java.util.ArrayList;
import java.util.List;

/** The planner's text as book pages, laid out like the mod's. Pages fill to their last line. */
final class PlanBook {
    private PlanBook() {}

    /** One plan line as the book shows it. Muted explanations follow their line without a blank line between. */
    record Line(Text text, int lines) {}

    static List<Text> pages(String language, BreedingPlan plan) {
        List<Text> pages = new ArrayList<>();
        for (List<List<Line>> page : MenuText.bookPages(paragraphs(language, plan), Line::lines)) {
            Text text = Text.empty();
            boolean firstParagraph = true;
            for (List<Line> paragraph : page) {
                if (!firstParagraph) text.append("\n\n");
                firstParagraph = false;
                boolean firstLine = true;
                for (Line line : paragraph) {
                    if (!firstLine) text.append("\n");
                    firstLine = false;
                    text.append(line.text());
                }
            }
            pages.add(text);
        }
        return pages;
    }

    /** Each paragraph is a plan line and the muted explanations after it. */
    static List<List<Line>> paragraphs(String language, BreedingPlan plan) {
        List<List<Line>> paragraphs = new ArrayList<>();
        for (List<PlanLines.Line> section : PlanLines.sections(language, plan)) {
            List<Line> paragraph = null;
            for (PlanLines.Line line : section) {
                Text shown = line.muted() ? line.text().copy().color(Text.Color.DARK_GRAY) : line.text();
                if (paragraph == null || !line.muted()) {
                    paragraph = new ArrayList<>();
                    paragraphs.add(paragraph);
                }
                paragraph.add(new Line(shown, MenuText.bookLines(shown.plain(VanillaLang::english), false)));
            }
        }
        return paragraphs;
    }
}
