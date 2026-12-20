package com.egakh.familytree.frame;

import com.egakh.familytree.text.ServerText;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
//? if >=1.21 {
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.saveddata.maps.MapId;
//?} else {
/*import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.item.MapItem;
*///?}

import java.util.ArrayList;
import java.util.List;

/**
 * The vanilla items behind a framed tree: locked filled maps that hold the picture, and the text each one carries so
 * the server can find the rest. A server without Family Tree shows the same maps and ignores the text.
 */
public final class FramedTreeItems {
    static final String DATA_KEY = "familytree_frame";

    private FramedTreeItems() {}

    /** Saves the picture's maps in the world and returns the item that hangs them. */
    public static ItemStack create(ServerLevel overworld, FrameUploads.Picture picture, String language) {
        int[] maps = new int[picture.tiles().length];
        for (int i = 0; i < maps.length; i++) maps[i] = store(overworld, picture.tiles()[i]);
        int preview = store(overworld, FrameGrid.preview(picture.tiles(), picture.columns(), picture.rows()));
        return stack(new FrameData(picture.columns(), picture.rows(), FrameData.KIT, preview, maps, picture.title()), language);
    }

    /**
     * A locked map never redraws from the world, and one that doesn't track positions gets no player or frame
     * markers, so the colors stay as stored.
     */
    private static int store(ServerLevel overworld, byte[] colors) {
        MapItemSavedData blank = MapItemSavedData.createFresh(0, 0, (byte) 0, false, false, overworld.dimension());
        System.arraycopy(colors, 0, blank.colors, 0, colors.length);
        MapItemSavedData locked = blank.locked();
        locked.setDirty();
        //? if >=1.21 {
        MapId id = overworld.getFreeMapId();
        overworld.setMapData(id, locked);
        return id.id();
        //?} else {
        /*int id = overworld.getFreeMapId();
        overworld.setMapData(MapItem.makeKey(id), locked);
        return id;
        *///?}
    }

    /** The carried item is named after the tree. Tiles stay unnamed, so a wall of them shows no name tags. */
    public static ItemStack stack(FrameData data, String language) {
        ItemStack stack = new ItemStack(Items.FILLED_MAP);
        MutableComponent title = data.title().isEmpty() ? ServerText.tr(language, "familytree.frame.item.name")
                : Component.literal(data.title());
        List<Component> lore = new ArrayList<>();
        if (data.kit()) {
            lore.add(line(ServerText.tr(language, "familytree.frame.item.size", data.columns(), data.rows())));
            lore.add(line(ServerText.tr(language, "familytree.frame.item.hint")));
        } else {
            lore.add(line(title.copy()));
            lore.add(line(ServerText.tr(language, "familytree.frame.item.part", data.index() + 1, data.maps().length)));
        }
        Component name = data.kit() ? title.copy().withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)) : null;
        //? if >=1.21 {
        stack.set(DataComponents.MAP_ID, new MapId(data.map()));
        CompoundTag tag = new CompoundTag();
        tag.putString(DATA_KEY, data.encode());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (name != null) stack.set(DataComponents.CUSTOM_NAME, name);
        stack.set(DataComponents.LORE, new ItemLore(lore));
        //?} else {
        /*CompoundTag tag = stack.getOrCreateTag();
        tag.putInt("map", data.map());
        tag.putString(DATA_KEY, data.encode());
        if (name != null) stack.setHoverName(name);
        ListTag lines = new ListTag();
        for (Component text : lore) lines.add(StringTag.valueOf(Component.Serializer.toJson(text)));
        stack.getOrCreateTagElement("display").put("Lore", lines);
        *///?}
        return stack;
    }

    /** Null for any item that isn't part of a framed tree. */
    public static FrameData read(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.FILLED_MAP)) return null;
        //? if >=1.21 {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return null;
        CompoundTag tag = custom.copyTag();
        //?} else {
        /*CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        *///?}
        //? if >=1.21.5 {
        return FrameData.parse(tag.getStringOr(DATA_KEY, ""));
        //?} else {
        /*return FrameData.parse(tag.getString(DATA_KEY));
        *///?}
    }

    private static Component line(MutableComponent text) {
        return text.withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY));
    }
}
