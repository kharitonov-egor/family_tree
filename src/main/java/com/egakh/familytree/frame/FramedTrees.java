package com.egakh.familytree.frame;

import com.egakh.familytree.network.RequestLimiter;
import com.egakh.familytree.network.payloads.FrameResult;
import com.egakh.familytree.network.payloads.FrameTileRequest;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.platform.ServerTransport;
import com.egakh.familytree.settings.FamilyTreeServerSettings;
import com.egakh.familytree.text.ServerText;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Family trees on a wall: a grid of vanilla item frames, each with a locked map. Players without the mod see them,
 * the world saves them like any other map, and Family Tree's own save holds nothing about them.
 */
public final class FramedTrees {
    private static final FrameUploads UPLOADS = new FrameUploads();
    private static final RequestLimiter<UUID> COOLDOWN = new RequestLimiter<>(
            () -> FamilyTreeServerSettings.current().cooldowns().frame() * 1_000_000L, System::nanoTime);

    private FramedTrees() {}

    /** The client sends every tile at once, so only the first one answers a refusal. */
    public static void upload(FrameTileRequest packet, ServerPlayer player) {
        if (!mayFrame(player)) {
            UPLOADS.forget(player.getUUID());
            if (packet.index() == 0) reply(player, packet, FrameResult.Status.NOT_ALLOWED, 0);
            return;
        }
        FrameUploads.Outcome outcome = UPLOADS.accept(player.getUUID(), packet.requestId(), packet.columns(), packet.rows(),
                packet.index(), packet.title(), packet.colors());
        if (outcome.status() == FrameUploads.Status.INVALID) reply(player, packet, FrameResult.Status.INVALID, 0);
        if (outcome.status() != FrameUploads.Status.COMPLETE) return;
        FrameUploads.Picture picture = outcome.picture();
        int maps = picture.tiles().length;
        boolean pays = FamilyTreeServerSettings.current().framedTrees().cost() && !player.getAbilities().instabuild;
        if (pays && emptyMaps(player) < maps) {
            reply(player, packet, FrameResult.Status.NEED_MAPS, maps);
            return;
        }
        if (!COOLDOWN.allow(player.getUUID())) {
            reply(player, packet, FrameResult.Status.BUSY, 0);
            return;
        }
        if (pays) takeEmptyMaps(player, maps);
        give(player, FramedTreeItems.create(player.level().getServer().overworld(), picture, ServerText.language(player)));
        reply(player, packet, FrameResult.Status.FRAMED, maps);
    }

    public static boolean mayFrame(ServerPlayer player) {
        return ServerPetAccess.allowed(player, FamilyTreePermission.USE) && ServerPetAccess.allowed(player, FamilyTreePermission.FRAME);
    }

    /**
     * Hangs every map of a framed tree when its item is used on a wall. Null leaves any other map to Minecraft. A
     * tile that ended up in an inventory, such as one taken down without the mod, hangs the whole tree too.
     */
    public static InteractionResult useOn(UseOnContext context) {
        ItemStack held = context.getItemInHand();
        FrameData data = FramedTreeItems.read(held);
        if (data == null) return null;
        Level level = context.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.PASS;
        if (!ServerPetAccess.allowed(player, FamilyTreePermission.FRAME)) {
            ServerText.send(player, Component.translatable("familytree.permission.denied", FamilyTreePermission.FRAME.node()));
            return InteractionResult.FAIL;
        }
        Direction face = context.getClickedFace();
        List<ItemFrame> frames = hang(level, context.getClickedPos().relative(face), face, data, ServerText.language(player),
                pos -> level.mayInteract(player, pos) && player.mayUseItemAt(pos, face, held));
        if (frames.isEmpty()) {
            ServerText.send(player, Component.translatable("familytree.frame.no_room", data.columns(), data.rows()));
            return InteractionResult.FAIL;
        }
        if (!player.getAbilities().instabuild) held.shrink(1);
        return InteractionResult.SUCCESS_SERVER;
    }

    /**
     * Hangs one frame per tile, with the bottom row's middle tile at {@code clicked}. It hangs none, and returns an
     * empty list, when any tile has no free wall behind it or {@code allowed} refuses its block.
     */
    public static List<ItemFrame> hang(Level level, BlockPos clicked, Direction face, FrameData data, String language,
            Predicate<BlockPos> allowed) {
        if (face.getAxis().isVertical()) return List.of();
        Direction right = face.getCounterClockWise();
        List<ItemFrame> frames = new ArrayList<>();
        for (int index = 0; index < data.maps().length; index++) {
            BlockPos pos = tilePos(clicked, right, data, index);
            ItemFrame frame = new ItemFrame(level, pos, face);
            if (!allowed.test(pos) || !frame.survives()) return List.of();
            frames.add(frame);
        }
        for (int index = 0; index < frames.size(); index++) {
            frames.get(index).setItem(FramedTreeItems.stack(data.tile(index), language), false);
            level.addFreshEntity(frames.get(index));
        }
        frames.get(0).playPlacementSound();
        return frames;
    }

    /**
     * Takes the whole tree down as one item when any of its frames loses its map: a punch, a broken wall, or an
     * explosion. False leaves a frame that holds anything else to Minecraft.
     */
    public static boolean takeDown(ItemFrame frame, Entity breaker) {
        FrameData data = tile(frame);
        Level level = frame.level();
        Direction face = frame.getDirection();
        if (data == null || level.isClientSide() || face.getAxis().isVertical()) return false;
        if (frame.isRemoved()) return true;
        Direction right = face.getCounterClockWise();
        BlockPos clicked = frame.getPos().relative(right, -FrameGrid.right(data.columns(), data.index()))
                .below(FrameGrid.up(data.columns(), data.rows(), data.index()));
        for (int index = 0; index < data.maps().length; index++) {
            if (index == data.index()) continue;
            BlockPos pos = tilePos(clicked, right, data, index);
            AABB block = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
            for (ItemFrame other : level.getEntitiesOfClass(ItemFrame.class, block)) {
                FrameData tile = other.getPos().equals(pos) && other.getDirection() == face ? tile(other) : null;
                if (tile != null && tile.index() == index && tile.samePicture(data)) other.discard();
            }
        }
        frame.discard();
        if (breaker instanceof Player player && player.getAbilities().instabuild) return true;
        String language = ServerText.language(breaker instanceof ServerPlayer player ? player : null);
        ItemEntity drop = new ItemEntity(level, frame.getX(), frame.getY(), frame.getZ(), FramedTreeItems.stack(data.asKit(), language));
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
        return true;
    }

    /** A right click turns the item in a frame, which would turn one tile of the picture. */
    public static boolean holdsTile(ItemFrame frame) {
        return tile(frame) != null;
    }

    private static BlockPos tilePos(BlockPos anchor, Direction right, FrameData data, int index) {
        return anchor.relative(right, FrameGrid.right(data.columns(), index))
                .above(FrameGrid.up(data.columns(), data.rows(), index));
    }

    private static FrameData tile(ItemFrame frame) {
        FrameData data = FramedTreeItems.read(frame.getItem());
        return data == null || data.kit() ? null : data;
    }

    private static int emptyMaps(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.MAP)) count += stack.getCount();
        }
        return count;
    }

    private static void takeEmptyMaps(ServerPlayer player, int maps) {
        for (int slot = 0; slot < player.getInventory().getContainerSize() && maps > 0; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.is(Items.MAP)) continue;
            int taken = Math.min(maps, stack.getCount());
            stack.shrink(taken);
            maps -= taken;
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (player.getInventory().add(stack)) return;
        ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack);
        drop.setNoPickUpDelay();
        player.level().addFreshEntity(drop);
    }

    private static void reply(ServerPlayer player, FrameTileRequest packet, FrameResult.Status status, int maps) {
        ServerTransport.send(player, new FrameResult(packet.requestId(), status, maps));
    }

    public static void disconnect(UUID player) {
        UPLOADS.forget(player);
        COOLDOWN.remove(player);
    }

    public static void stop() {
        UPLOADS.clear();
        COOLDOWN.clear();
    }
}
