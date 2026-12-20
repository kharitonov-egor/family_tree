package com.egakh.familytree.client.screen;

import com.egakh.familytree.client.keybind.FamilyTreeKeybinds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class FamilyTreeHelpScreen extends FamilyTreeScreen {
    private static final int TOP = 34, TEXT = 0xFFB0B7C0, HEADING = 0xFFFFD24A;
    private static final int TRACK = 0xFF2A3038, THUMB = 0xFF6FB3FF, THUMB_HOVER = 0xFF9CCBFF, SCROLLBAR = 6;

    private record Line(String text, int color, int height) {}

    private final Screen parent;
    private final List<Line> lines = new ArrayList<>();
    private int scroll;
    private boolean dragging;
    private double grab;

    public FamilyTreeHelpScreen(Screen parent) { super(Component.translatable("familytree.help.title")); this.parent = parent; }

    private static List<List<Component>> sections() {
        return List.of(
                List.of(Component.translatable("familytree.help.section.tracking"),
                        Component.translatable("familytree.help.discover"), Component.translatable("familytree.help.breed"),
                        Component.translatable("familytree.help.animals"), Component.translatable("familytree.help.linking_stick")),
                List.of(Component.translatable("familytree.help.section.lineage"),
                        Component.translatable("familytree.help.parents"), Component.translatable("familytree.help.compare"),
                        Component.translatable("familytree.help.planner")),
                List.of(Component.translatable("familytree.help.section.world"),
                        Component.translatable("familytree.help.relatives", keyName(FamilyTreeKeybinds.SHOW_RELATIVES)),
                        Component.translatable("familytree.help.appraisal")),
                List.of(Component.translatable("familytree.help.section.export"),
                        Component.translatable("familytree.help.export"), Component.translatable("familytree.help.frame")),
                List.of(Component.translatable("familytree.help.section.feedback"),
                        Component.translatable("familytree.help.feedback")));
    }

    @Override protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("familytree.screen.back"), button -> onClose())
                .bounds(width / 2 - 104, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("familytree.feedback.button"), button -> minecraft.setScreen(new FeedbackScreen(this)))
                .bounds(width / 2 + 4, height - 28, 100, 20).build());
        lines.clear();
        int step = font.lineHeight + 2;
        for (List<Component> section : sections()) {
            if (!lines.isEmpty()) lines.add(new Line("", 0, 8));
            for (String heading : wrap(section.get(0), columnWidth())) lines.add(new Line(heading, HEADING, step + 2));
            for (int i = 1; i < section.size(); i++) {
                if (i > 1) lines.add(new Line("", 0, 5));
                for (String text : wrap(section.get(i), columnWidth())) lines.add(new Line(text, TEXT, step));
            }
        }
        scroll = Math.min(scroll, maxScroll());
    }

    /** The grave key's label is a lone backtick, which reads as a typo in a sentence, so it gets a description. */
    static Component keyName(KeyMapping mapping) {
        Component name = mapping.getTranslatedKeyMessage();
        return "key.keyboard.grave.accent".equals(mapping.saveString()) ? Component.translatable("familytree.key.grave", name) : name;
    }

    private int columnWidth() { return Math.min(520, width - 48); }

    private int bottom() { return height - 36; }

    private int contentHeight() {
        int total = 0;
        for (Line line : lines) total += line.height();
        return total;
    }

    private int maxScroll() { return Math.max(0, contentHeight() - (bottom() - TOP)); }

    private int trackLeft() { return Math.min(width - SCROLLBAR - 6, (width + columnWidth()) / 2 + 10); }

    private int thumbHeight() {
        int track = bottom() - TOP;
        return Math.max(16, track * track / Math.max(track, contentHeight()));
    }

    private int thumbTop() {
        int max = maxScroll();
        return max == 0 ? TOP : TOP + (bottom() - TOP - thumbHeight()) * scroll / max;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        gfx.fill(0, 0, width, height, 0xFF151A21);
        gfx.centeredText(font, title, width / 2, 14, 0xFFFFFFFF);
        int left = (width - columnWidth()) / 2, y = TOP - scroll;
        for (Line line : lines) {
            // Only whole lines are drawn, so no line shows cut in half at the edges of the scrolling area.
            if (!line.text().isEmpty() && y >= TOP && y + font.lineHeight <= bottom()) gfx.text(font, line.text(), left, y, line.color());
            y += line.height();
        }
        if (maxScroll() > 0) {
            int x = trackLeft(), thumbTop = thumbTop();
            boolean hover = dragging || mouseX >= x - 2 && mouseX < x + SCROLLBAR + 2 && mouseY >= TOP && mouseY < bottom();
            gfx.fill(x, TOP, x + SCROLLBAR, bottom(), TRACK);
            gfx.fill(x, thumbTop, x + SCROLLBAR, thumbTop + thumbHeight(), hover ? THUMB_HOVER : THUMB);
        }
        renderWidgets(gfx, mouseX, mouseY, delta);
    }

    @Override protected boolean onMouseClick(double x, double y, int button, boolean doubleClick) {
        int track = trackLeft();
        if (!isLeftButton(button) || maxScroll() == 0 || x < track - 2 || x >= track + SCROLLBAR + 2 || y < TOP || y >= bottom()) return false;
        dragging = true;
        int thumbTop = thumbTop();
        grab = y >= thumbTop && y < thumbTop + thumbHeight() ? y - thumbTop : thumbHeight() / 2.0;
        scrollTo(y);
        return true;
    }

    @Override protected boolean onMouseDrag(double x, double y, int button, double dx, double dy) {
        if (!dragging) return false;
        scrollTo(y);
        return true;
    }

    @Override protected void onMouseRelease(int button) { dragging = false; }

    private void scrollTo(double y) {
        int range = bottom() - TOP - thumbHeight();
        double position = range <= 0 ? 0 : (y - TOP - grab) / range;
        scroll = (int) Math.round(Math.max(0, Math.min(1, position)) * maxScroll());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(verticalAmount * (font.lineHeight + 2) * 3)));
        return true;
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
