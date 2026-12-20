package com.egakh.familytree.menu;

import com.egakh.familytree.breeding.BreedingPlan;
import com.egakh.familytree.breeding.BreedingRules;
import com.egakh.familytree.breeding.PlanText;
import com.egakh.familytree.breeding.VariantOdds;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.text.ServerText;
import com.egakh.familytree.util.Kinship;
import com.egakh.familytree.util.VariantText;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MenuBookTest {
    @Test
    void trimsTitlesWithoutSplittingAnEmoji() {
        String title = "Clover the Brave Pony 🐴 × Daisy 🐴";
        assertTrue(Character.isHighSurrogate(title.charAt(22)));
        String cut = MenuText.trim(title, 24);
        assertEquals("Clover the Brave Pony …", cut);
        assertTrue(cut.chars().noneMatch(c -> Character.isSurrogate((char) c)), cut);
        assertEquals("Daisy", MenuText.trim("Daisy", 32));
        assertEquals(32, MenuText.trim("a".repeat(40), 32).length());
    }

    @Test
    void countsBookLinesLikeTheClientDid() {
        // Line counts read from a vanilla 26.3 client's book screen in the 1.4.0 play test.
        assertEquals(2, MenuText.bookLines("Planning Pepper and Ziggy", false));
        assertEquals(1, MenuText.bookLines("Foal: Wolf", false));
        assertEquals(3, MenuText.bookLines("Pepper and Ziggy are not related as far as Family Tree knows.", false));
        assertEquals(2, MenuText.bookLines("Foal's inbreeding coefficient: 0%", false));
        assertEquals(4, MenuText.bookLines("Vanilla Minecraft ignores inbreeding, so this is information, not a penalty.", false));
        assertEquals(3, MenuText.bookLines("The foal takes either parent's coat, each half the time.", false));
        assertEquals(2, MenuText.bookLines("one\ntwo", false));
        assertEquals(2, MenuText.bookLines("x".repeat(20), false), "a word wider than the page breaks inside it");
    }

    @Test
    void countsWiderCyrillicAndLatinLetters() {
        assertEquals(1, MenuText.bookLines("Ю".repeat(14), false));
        assertEquals(2, MenuText.bookLines("Ю".repeat(15), false));
        assertEquals(2, MenuText.bookLines("Щ".repeat(13), false));
        assertEquals(2, MenuText.bookLines("Æ".repeat(12), false));
        assertEquals(1, MenuText.bookLines("Привет мир", false));
    }

    @Test
    void cyrillicChildNamesContinueOnNewPages() {
        List<AnimalRecord> children = new java.util.ArrayList<>();
        for (int i = 0; i < 13; i++) children.add(wolf(30 + i, "Ю".repeat(18), null));
        List<Component> pages = FamilyBook.children("ru_ru", children, 0);
        assertTrue(pages.size() >= 2, pages.size() + " pages for 13 two-line names");
        for (Component page : pages) {
            int lines = 0;
            for (String line : ServerText.plain("ru_ru", page).split("\n", -1)) lines += MenuText.bookLines(line, false);
            assertTrue(lines <= MenuText.BOOK_LINES, lines + " lines on one page");
        }
    }

    @Test
    void vanillaClientsGetTranslatedCoatNames() {
        Component pale = PlanText.label("minecraft:wolf", VariantOdds.Kind.VARIANT, "minecraft:pale");
        assertEquals("Blass", ServerText.localize("de_de", pale).getString());
        Component tuxedo = PlanText.label("minecraft:cat", VariantOdds.Kind.VARIANT, "minecraft:black");
        assertEquals("Tuxedo", ServerText.localize("en_us", tuxedo).getString());
        Component modded = PlanText.label("minecraft:wolf", VariantOdds.Kind.VARIANT, "otherpack:moon_grey");
        assertEquals("Moon grey", ServerText.localize("de_de", modded).getString());
    }

    @Test
    void pagesFillToTheirLastLine() {
        List<List<Integer>> paragraphs = List.of(List.of(2), List.of(1), List.of(4), List.of(2, 4), List.of(3, 1));
        assertEquals(List.of(List.of(List.of(2), List.of(1), List.of(4), List.of(2)), List.of(List.of(4), List.of(3, 1))),
                MenuText.bookPages(paragraphs, Integer::intValue));
        assertEquals(List.of(List.of(List.of(7), List.of(6))), MenuText.bookPages(List.of(List.of(7), List.of(6)), Integer::intValue));
    }

    @Test
    void textTallerThanAPageSplitsAtSpaces() {
        String odds = String.join(", ", java.util.Collections.nCopies(60, "Worried brown 2%"));
        List<String> pieces = MenuText.pageSized(odds);
        assertTrue(pieces.size() >= 2, pieces.size() + " pieces");
        for (String piece : pieces) assertTrue(MenuText.bookLines(piece, false) <= MenuText.BOOK_LINES, piece);
        assertEquals(odds.replace(" ", ""), String.join("", pieces).replace(" ", ""));
        assertEquals(List.of("Foal: Wolf"), MenuText.pageSized("Foal: Wolf"));
        for (String piece : MenuText.pageSized("x".repeat(400))) assertTrue(MenuText.bookLines(piece, false) <= MenuText.BOOK_LINES);
    }

    @Test
    void pandaGeneOddsNeverOverflowAPage() {
        AnimalRecord a = new AnimalRecord(new UUID(0, 301), "minecraft:panda", "Bao", false, null, null, 1, 2, false, null, null,
                new UUID(9, 1), "Alex", "lazy/worried", null, null);
        AnimalRecord b = new AnimalRecord(new UUID(0, 302), "minecraft:panda", "Mei", false, null, null, 1, 2, false, null, null,
                new UUID(9, 1), "Alex", "playful/aggressive", null, null);
        BreedingPlan plan = new BreedingPlan(a, b, new Kinship(Map.of(a.id(), a, b.id(), b)), BreedingRules.server());
        for (String language : List.of("en_us", "de_de", "ru_ru", "ja_jp")) {
            List<List<List<PlanBook.Line>>> pages = MenuText.bookPages(PlanBook.paragraphs(language, plan), PlanBook.Line::lines);
            for (int i = 0; i < pages.size(); i++)
                assertTrue(used(pages.get(i)) <= MenuText.BOOK_LINES, language + " page " + (i + 1) + " has " + used(pages.get(i)) + " lines");
        }
    }

    @Test
    void aMulePlanLeavesNoHalfEmptyPage() {
        AnimalRecord ember = new AnimalRecord(new UUID(0, 201), "minecraft:horse", "Ember", false, null, null, 1, 2, false, null, null,
                new UUID(9, 1), "Alex", null, null, null);
        AnimalRecord bramble = new AnimalRecord(new UUID(0, 202), "minecraft:donkey", "Bramble", false, null, null, 1, 2, false, null, null,
                new UUID(9, 1), "Alex", null, null, null);
        BreedingPlan plan = new BreedingPlan(ember, bramble, new Kinship(Map.of(ember.id(), ember, bramble.id(), bramble)), BreedingRules.server());
        for (String language : List.of("en_us", "de_de", "ru_ru", "ja_jp")) {
            List<List<List<PlanBook.Line>>> pages = MenuText.bookPages(PlanBook.paragraphs(language, plan), PlanBook.Line::lines);
            for (int i = 0; i < pages.size(); i++) {
                int used = used(pages.get(i));
                assertTrue(used <= MenuText.BOOK_LINES, language + " page " + (i + 1) + " has " + used + " lines");
                if (i + 1 < pages.size()) {
                    List<List<PlanBook.Line>> next = pages.get(i + 1);
                    assertTrue(used + 1 + next.get(0).get(0).lines() > MenuText.BOOK_LINES,
                            language + " page " + (i + 1) + " ends after " + used + " lines");
                }
            }
        }
    }

    private static int used(List<List<PlanBook.Line>> page) {
        int used = -1;
        for (List<PlanBook.Line> paragraph : page) {
            used++;
            for (PlanBook.Line line : paragraph) used += line.lines();
        }
        return used;
    }

    @Test
    void onlyThePetsNameIsBoldOnTheFirstPage() {
        AnimalRecord ember = new AnimalRecord(new UUID(0, 201), "minecraft:horse", "Ember", false, null, null, 1, 2, false, null, null,
                new UUID(9, 1), "Alex", null, null, null);
        Component page = FamilyBook.overview(ember, 5);
        assertFalse(page.getStyle().isBold());
        List<Component> siblings = page.getSiblings();
        assertEquals("Ember", siblings.get(0).getString());
        assertTrue(siblings.get(0).getStyle().isBold());
        for (Component line : siblings.subList(1, siblings.size())) assertFalse(line.getStyle().isBold(), line.getString());
    }

    private static AnimalRecord wolf(long id, String name, String coat) {
        return new AnimalRecord(new UUID(0, id), "minecraft:wolf", name, false, null, null, 1, 2, false, null, null,
                new UUID(9, 1), "Kai", coat, null, null);
    }

    @Test
    void aWolfPlanFitsTwoPagesAndNamesTheCoats() {
        AnimalRecord pepper = wolf(1, "Pepper", "minecraft:pale"), ziggy = wolf(2, "Ziggy", "minecraft:woods");
        BreedingPlan plan = new BreedingPlan(pepper, ziggy, new Kinship(Map.of(pepper.id(), pepper, ziggy.id(), ziggy)), BreedingRules.server());
        for (String language : List.of("en_us", "de_de", "ja_jp")) {
            List<List<List<PlanBook.Line>>> pages = MenuText.bookPages(PlanBook.paragraphs(language, plan), PlanBook.Line::lines);
            assertTrue(pages.size() <= 2, language + ": " + pages.size() + " pages");
        }
        String text = String.join("\n", PlanBook.paragraphs("en_us", plan).stream().flatMap(List::stream)
                .map(line -> ServerText.plain("en_us", line.text())).toList());
        assertTrue(text.contains("Variant: Pale 50%, Woods 50%"), text);
        assertFalse(text.contains("either parent"), text);
        String german = String.join("\n", PlanBook.paragraphs("de_de", plan).stream().flatMap(List::stream)
                .map(line -> ServerText.plain("de_de", line.text())).toList());
        assertTrue(german.contains("Blass") && german.contains("Wald"), german);
    }

    @Test
    void numberedVariantsSkipTheRepeatedVariantPrefix() {
        AnimalRecord first = new AnimalRecord(new UUID(0, 101), "crittersandcompanions:ferret", "Boba", false,
                null, null, 1, 2, false, null, null, null, null, "0", null, null);
        AnimalRecord second = new AnimalRecord(new UUID(0, 102), "crittersandcompanions:ferret", "Brie", false,
                null, null, 1, 2, false, null, null, null, null, "1", null, null);
        AnimalRecord tiger = new AnimalRecord(new UUID(0, 103), "naturalist:tiger", "Snow", false,
                null, null, 1, 2, false, null, null, null, null, "naturalist:white_tiger", null, null);
        assertEquals("Variant 1", ServerText.plain("en_us", VariantText.line(first)));
        assertEquals("  Variant 1", ServerText.plain("en_us", VariantText.infoLine(first)));
        assertEquals("Variant: White tiger", ServerText.plain("en_us", VariantText.line(tiger)));
        assertEquals("  variant: White tiger", ServerText.plain("en_us", VariantText.infoLine(tiger)));
        BreedingPlan plan = new BreedingPlan(first, second, new Kinship(Map.of(first.id(), first, second.id(), second)), BreedingRules.server());
        String text = String.join("\n", PlanText.lines(plan).stream().map(line -> ServerText.plain("en_us", line)).toList());
        assertTrue(text.contains("Variant 1 50%, Variant 2 50%"), text);
        assertFalse(text.contains("Variant: Variant"), text);
    }

    @Test
    void theBookCountsChildrenThePlayerCannotView() {
        List<Component> pages = FamilyBook.children("en_us", List.of(), 1);
        assertEquals(1, pages.size());
        String page = ServerText.plain("en_us", pages.get(0));
        assertTrue(page.contains("Children (1)") && page.contains("Children you can't view: 1"), page);
        assertFalse(page.contains("None recorded"), page);
        assertTrue(ServerText.plain("en_us", FamilyBook.children("en_us", List.of(), 0).get(0)).contains("None recorded"));
    }

    @Test
    void longChildListsContinueOnNewPages() {
        List<AnimalRecord> children = new java.util.ArrayList<>();
        for (int i = 0; i < 12; i++) children.add(wolf(10 + i, "Wolfgang Amadeus Mozart " + i, null));
        List<Component> pages = FamilyBook.children("en_us", children, 0);
        assertTrue(pages.size() >= 2, "12 names of two lines each need two pages");
        for (Component page : pages) {
            int lines = 0;
            for (String line : ServerText.plain("en_us", page).split("\n", -1)) lines += MenuText.bookLines(line, false);
            assertTrue(lines <= MenuText.BOOK_LINES, lines + " lines on one page");
        }
    }
}
