package com.egakh.familytree.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Holds the browser buttons that don't fit when the GUI scale leaves little room for the pet list. */
public final class BrowserMoreScreen extends FamilyTreeScreen {
    private final FamilyTreeBrowserScreen browser;
    private final List<String> moved;

    public BrowserMoreScreen(FamilyTreeBrowserScreen browser, List<String> moved) {
        super(Component.translatable("familytree.screen.browser.title"));
        this.browser = browser;
        this.moved = List.copyOf(moved);
    }

    private record Entry(Component label, boolean active, Button.OnPress action) {}

    @Override
    protected void init() {
        List<Entry> entries = new ArrayList<>();
        if (moved.contains("discover")) entries.add(new Entry(Component.translatable("familytree.discover.button"),
                browser.discoveryAvailable(), b -> {
                    browser.discover();
                    onClose();
                }));
        if (moved.contains("sort") && browser.sortAvailable()) entries.add(new Entry(browser.sortLabel(), true, b -> {
            browser.cycleSort();
            b.setMessage(browser.sortLabel());
        }));
        if (moved.contains("scope") && browser.scopeAvailable()) entries.add(new Entry(browser.scopeLabel(), true, b -> {
            browser.toggleScope();
            onClose();
        }));
        if (moved.contains("help")) entries.add(new Entry(Component.translatable("familytree.help.button"), true,
                b -> minecraft.setScreen(new FamilyTreeHelpScreen(this))));
        if (moved.contains("settings")) entries.add(new Entry(Component.translatable("familytree.screen.settings"), true,
                b -> minecraft.setScreen(new FamilyTreeSettingsScreen(this))));
        if (moved.contains("refresh")) entries.add(new Entry(Component.translatable("familytree.refresh"), true, b -> {
            browser.refresh();
            onClose();
        }));

        int width = Math.min(200, this.width - 32), x = (this.width - width) / 2;
        int y = Math.max(32, this.height / 2 - (entries.size() * 24 + 32) / 2);
        for (Entry entry : entries) {
            addRenderableWidget(Button.builder(entry.label(), entry.action()).bounds(x, y, width, 20).build()).active = entry.active();
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("familytree.screen.back"), b -> onClose())
                .bounds(x, y + 8, width, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        gfx.fill(0, 0, this.width, this.height, 0xFF151A21);
        gfx.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);
        renderWidgets(gfx, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(browser);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
