package com.egakh.familytree.client.screen;

import com.egakh.familytree.client.keybind.FamilyTreeKeybinds;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
//?}

/**
 * Adapts input events while keeping tree navigation identical on each Minecraft version. Escape returns to the screen
 * that opened this one, as vanilla's Statistics and Advancements screens do.
 */
public abstract class FamilyTreeScreen extends Screen {
    protected FamilyTreeScreen(Component title) { super(title); }
    protected boolean onMouseClick(double x, double y, int button, boolean doubleClick) { return false; }
    protected void onMouseRelease(int button) {}
    protected boolean onMouseDrag(double x, double y, int button, double dx, double dy) { return false; }
    protected boolean onKeyPress(int key) { return false; }
    /** Whether Shift was held for the click that {@link #onMouseClick} is handling. */
    protected boolean shiftClick;
    /** Whether the key that {@link #onKeyPress} is handling is bound to opening Family Tree. */
    protected boolean openTreeKey;

    // Minecraft 26.3 numbers mouse buttons from 1 as SDL does; older versions number them from 0.
    protected static boolean isLeftButton(int button) { return button == InputConstants.MOUSE_BUTTON_LEFT; }

    /** A button wide enough for its label with padding on both sides, so longer translations never touch the edges. */
    protected int labelWidth(Component label, int minimum) {
        return Math.max(minimum, this.font.width(label) + 16);
    }

    protected java.util.List<String> wrap(Component text, int width) {
        return LineBreaks.split(text.getString(), width, this.font::width);
    }

    protected String trimToWidth(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) return text;
        return this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - this.font.width("..."))) + "...";
    }

    protected void renderWidgets(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        //? if >26.3 {
        /*super.extractRenderState(gfx);
        *///?} else if >=1.21.6 {
        super.extractRenderState(gfx, mouseX, mouseY, delta);
        //?} else {
        /*// Before 1.21.6, Screen.render also blurs everything already drawn.
        for (var widget : this.children()) {
            if (widget instanceof net.minecraft.client.gui.components.Renderable renderable)
                renderable.render(gfx, mouseX, mouseY, delta);
        }
        *///?}
    }

    /** Draws the widgets as if the pointer were off the screen, so none is hovered or shows a tooltip. */
    protected void renderWidgetsWithoutMouse(GuiGraphicsExtractor gfx, float delta) {
        //? if >26.3 {
        /*// 26.4 widgets read the pointer from the extractor, not from the arguments.
        gfx.extractWithoutMouse(() -> renderWidgets(gfx, -1, -1, delta));
        *///?} else
        renderWidgets(gfx, -1, -1, delta);
    }

    //? if >26.3 {
    /*// 26.4 screens read the mouse and partial tick from the extractor. Screens keep the older signature.
    @Override public final void extractRenderState(GuiGraphicsExtractor gfx) {
        extractRenderState(gfx, gfx.mouseX(), gfx.mouseY(), gfx.partialTicks());
    }
    public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        super.extractRenderState(gfx);
    }
    *///?}

    protected static void setVisible(AbstractWidget widget, boolean visible) {
        //? if >26.3 {
        /*widget.setVisible(visible);
        *///?} else
        widget.visible = visible;
    }

    protected static boolean isVisible(AbstractWidget widget) {
        //? if >26.3 {
        /*return widget.isVisible();
        *///?} else
        return widget.visible;
    }

    //? if >=1.21.9 {
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        shiftClick = event.hasShiftDown();
        return super.mouseClicked(event, doubleClick) || onMouseClick(event.x(), event.y(), event.button(), doubleClick);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        onMouseRelease(event.button());
        return super.mouseReleased(event);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return onMouseDrag(event.x(), event.y(), event.button(), dx, dy) || super.mouseDragged(event, dx, dy);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        openTreeKey = FamilyTreeKeybinds.OPEN_TREE.matches(event);
        return onKeyPress(event.key()) || super.keyPressed(event);
    }
    //?} else {
    /*private long lastClick;
    private double lastClickX, lastClickY;
    @Override public boolean mouseClicked(double x, double y, int button) {
        long now = System.nanoTime();
        boolean doubleClick = isLeftButton(button) && now - lastClick < 250_000_000L
                && Math.abs(x - lastClickX) < 4 && Math.abs(y - lastClickY) < 4;
        lastClick = now;
        lastClickX = x;
        lastClickY = y;
        shiftClick = hasShiftDown();
        return super.mouseClicked(x, y, button) || onMouseClick(x, y, button, doubleClick);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        onMouseRelease(button);
        return super.mouseReleased(x, y, button);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return onMouseDrag(x, y, button, dx, dy) || super.mouseDragged(x, y, button, dx, dy);
    }
    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        openTreeKey = FamilyTreeKeybinds.OPEN_TREE.matches(key, scanCode);
        return onKeyPress(key) || super.keyPressed(key, scanCode, modifiers);
    }
    *///?}
    //? if <1.21 {
    /*// Newer Screen.render draws the dimmed background itself, and scrolling reports both axes.
    @Override public void extractRenderState(GuiGraphicsExtractor gfx, int mouseX, int mouseY, float delta) {
        renderBackground(gfx);
        super.extractRenderState(gfx, mouseX, mouseY, delta);
    }
    @Override public boolean mouseScrolled(double x, double y, double amount) {
        return mouseScrolled(x, y, 0, amount);
    }
    public boolean mouseScrolled(double x, double y, double horizontalAmount, double verticalAmount) {
        return super.mouseScrolled(x, y, verticalAmount);
    }
    *///?}
}
