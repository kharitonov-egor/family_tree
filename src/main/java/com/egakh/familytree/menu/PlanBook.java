package com.egakh.familytree.menu;

import com.egakh.familytree.breeding.BreedingPlan;
import com.egakh.familytree.breeding.PlanText;
import com.egakh.familytree.text.ServerText;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The planner's text for players without the client mod. Pages fill to their last line. */
final class PlanBook {
    private static final int TITLE_LENGTH = 32;

    private PlanBook() {}

    /** One plan line as the book shows it. Muted explanations follow their line without a blank line between. */
    record Line(Component text, int lines) {}

    static ItemStack build(String language, BreedingPlan plan) {
        List<Component> pages = new ArrayList<>();
        for (List<List<Line>> page : MenuText.bookPages(paragraphs(language, plan), Line::lines)) {
            MutableComponent text = Component.empty();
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
        String title = MenuText.trim(plan.first.name() + " × " + plan.second.name(), TITLE_LENGTH);
        return MenuItems.writtenBook(title, "Family Tree", pages);
    }

    /** Each paragraph is a plan line and the muted explanations after it. */
    static List<List<Line>> paragraphs(String language, BreedingPlan plan) {
        List<List<Line>> paragraphs = new ArrayList<>();
        for (List<PlanText.Line> section : PlanText.sections(plan)) {
            List<Line> paragraph = null;
            for (PlanText.Line line : section) {
                Component shown = line.muted() ? line.text().copy().withStyle(ChatFormatting.DARK_GRAY) : line.text();
                if (paragraph == null || !line.muted()) {
                    paragraph = new ArrayList<>();
                    paragraphs.add(paragraph);
                }
                String plain = ServerText.plain(language, shown);
                int height = MenuText.bookLines(plain, false);
                if (height <= MenuText.BOOK_LINES) {
                    paragraph.add(new Line(ServerText.localize(language, shown), height));
                    continue;
                }
                for (String piece : MenuText.pageSized(plain)) paragraph.add(new Line(Component.literal(piece)
                        .withStyle(line.muted() ? ChatFormatting.DARK_GRAY : ChatFormatting.BLACK), MenuText.bookLines(piece, false)));
            }
        }
        return paragraphs;
    }
}
