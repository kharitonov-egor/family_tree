package com.egakh.familytree.client.screen;

import com.egakh.familytree.client.keybind.FamilyTreeKeybinds;
import com.egakh.familytree.client.settings.FamilyTreeClientSettings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class FamilyTreeSettingsScreen extends FamilyTreeScreen {

    private record Toggle(String key, BooleanSupplier value, Consumer<Boolean> setter, BooleanSupplier usable) {
        Toggle(String key, BooleanSupplier value, Consumer<Boolean> setter) {
            this(key, value, setter, () -> true);
        }

        Component label() {
            return Component.translatable(key, Component.translatable(value.getAsBoolean()
                    ? "familytree.screen.settings.on" : "familytree.screen.settings.off"));
        }

        Component hint() {
            return key.endsWith(".show_relatives")
                    ? Component.translatable(key + ".hint", FamilyTreeHelpScreen.keyName(FamilyTreeKeybinds.SHOW_RELATIVES))
                    : Component.translatable(key + ".hint");
        }
    }

    private record Section(String key, List<Toggle> toggles) {}

    private static final List<Section> SECTIONS = List.of(
            new Section("familytree.screen.settings.section.screens", List.of(
                    new Toggle("familytree.screen.settings.show_age",
                            FamilyTreeClientSettings::showAge, FamilyTreeClientSettings::setShowAge),
                    new Toggle("familytree.screen.settings.show_birth_day",
                            FamilyTreeClientSettings::showBirthDay, FamilyTreeClientSettings::setShowBirthDay),
                    new Toggle("familytree.screen.settings.show_generation",
                            FamilyTreeClientSettings::showGeneration, FamilyTreeClientSettings::setShowGeneration),
                    new Toggle("familytree.screen.settings.show_horse_stats",
                            FamilyTreeClientSettings::showHorseStats, FamilyTreeClientSettings::setShowHorseStats),
                    new Toggle("familytree.screen.settings.show_example",
                            FamilyTreeClientSettings::showExample, FamilyTreeClientSettings::setShowExample))),
            new Section("familytree.screen.settings.section.world", List.of(
                    new Toggle("familytree.screen.settings.mount_appraisal",
                            FamilyTreeClientSettings::mountAppraisal, FamilyTreeClientSettings::setMountAppraisal),
                    new Toggle("familytree.screen.settings.show_relatives",
                            FamilyTreeClientSettings::showRelatives, FamilyTreeClientSettings::setShowRelatives),
                    new Toggle("familytree.screen.settings.relative_lines",
                            FamilyTreeClientSettings::relativeLines, FamilyTreeClientSettings::setRelativeLines,
                            FamilyTreeClientSettings::showRelatives))));

    private static final int ROW = 22, HEADING = 14, GAP = 6, TWO_COLUMNS = 340;

    private record Heading(Component text, int x, int y) {}

    private final Screen parent;
    private final List<Heading> headings = new ArrayList<>();
    private final List<Runnable> refreshers = new ArrayList<>();
    private int top;

    public FamilyTreeSettingsScreen(Screen parent) {
        super(Component.translatable("familytree.screen.settings.title"));
        this.parent = parent;
    }

    /** Two columns when the screen is wide enough, or when one column would push Back below the screen. */
    @Override
    protected void init() {
        headings.clear();
        refreshers.clear();
        int stacked = -GAP;
        for (Section section : SECTIONS) stacked += HEADING + section.toggles().size() * ROW + GAP;
        boolean columns = width >= TWO_COLUMNS || stacked + 2 * 30 > height;
        int totalWidth = Math.min(columns ? 420 : 260, width - 32);
        int columnWidth = columns ? (totalWidth - 8) / 2 : totalWidth;
        int left = width / 2 - totalWidth / 2;
        int contentHeight = 0;
        for (Section section : SECTIONS) {
            int sectionHeight = HEADING + section.toggles().size() * ROW;
            contentHeight = columns ? Math.max(contentHeight, sectionHeight) : contentHeight + sectionHeight + GAP;
        }
        if (!columns) contentHeight -= GAP;
        top = Math.max(30, height / 2 - (contentHeight + 28) / 2);
        int y = top, x = left;
        for (Section section : SECTIONS) {
            headings.add(new Heading(Component.translatable(section.key()), x, y));
            int rowY = y + HEADING;
            for (Toggle toggle : section.toggles()) {
                Button button = addRenderableWidget(Button.builder(toggle.label(), pressed -> {
                            toggle.setter().accept(!toggle.value().getAsBoolean());
                            refreshers.forEach(Runnable::run);
                        })
                        .bounds(x, rowY, columnWidth, 20)
                        .tooltip(Tooltip.create(toggle.hint()))
                        .build());
                refreshers.add(() -> {
                    button.setMessage(toggle.label());
                    button.active = toggle.usable().getAsBoolean();
                });
                rowY += ROW;
            }
            if (columns) x += columnWidth + 8;
            else y = rowY + GAP;
        }
        refreshers.forEach(Runnable::run);

        int rowWidth = Math.min(totalWidth, 304);
        int half = (rowWidth - 4) / 2;
        int rowLeft = width / 2 - rowWidth / 2;
        int backY = top + contentHeight + 8;
        this.addRenderableWidget(Button.builder(Component.translatable("familytree.screen.back"), button -> onClose())
                .bounds(rowLeft, backY, half, 20)
                .build());
        this.addRenderableWidget(Button.builder(Component.translatable("familytree.feedback.button"),
                        button -> this.minecraft.setScreen(new FeedbackScreen(this)))
                .bounds(rowLeft + rowWidth - half, backY, half, 20)
                .build());
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        gfx.fill(0, 0, this.width, this.height, 0xCC0F1115);
        renderWidgets(gfx, mouseX, mouseY, delta);
        gfx.centeredText(this.font, this.title, this.width / 2, top - 20, 0xFFFFFFFF);
        for (Heading heading : headings) gfx.text(this.font, heading.text(), heading.x() + 2, heading.y() + 2, 0xFFFFD24A);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
