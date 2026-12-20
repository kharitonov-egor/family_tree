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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Family trees on a wall: a grid of vanilla glow item frames, each with a locked map. Players without the mod see them,
 * the world saves them like any other map, and Family Tree's own save holds nothing about them.
 */
public final class FramedTrees {
    private static final FrameUploads UPLOADS = new FrameUploads();
    private static final RequestLimiter<UUID> COOLDOWN = new RequestLimiter<>(
            () -> FamilyTreeServerSettings.current().cooldowns().frame() * 1_000_000L, System::nanoTime);
    /** Frames a tree took down with it. Minecraft can still ask such a frame for its drop, which must stay one item. */
    private static final Set<ItemFrame> TAKEN_DOWN = Collections.newSetFromMap(new WeakHashMap<>());

    private FramedTrees() {}

    /**
     * The client sends every tile at once. A request's first tile is refused when the player may not frame, lacks
     * the maps, or is on cooldown, and the tiles behind it are dropped unread. The last tile checks maps and
     * cooldown again, since both can change while the tiles arrive.
     */
    public static void upload(FrameTileRequest packet, ServerPlayer player) {
        UUID id = player.getUUID();
        if (UPLOADS.refused(id, packet.requestId())) return;
        int maps = packet.columns() * packet.rows();
        boolean pays = FamilyTreeServerSettings.current().framedTrees().cost() && !player.getAbilities().instabuild;
        if (!mayFrame(player)) {
            refuse(player, packet, FrameResult.Status.NOT_ALLOWED, 0);
            return;
        }
        if (UPLOADS.starts(id, packet.requestId()) && FrameGrid.valid(packet.columns(), packet.rows())) {
            if (pays && emptyMaps(player) < maps) {
                refuse(player, packet, FrameResult.Status.NEED_MAPS, maps);
                return;
            }
            if (!COOLDOWN.ready(id)) {
                refuse(player, packet, FrameResult.Status.BUSY, 0);
                return;
            }
        }
        FrameUploads.Outcome outcome = UPLOADS.accept(id, packet.requestId(), packet.columns(), packet.rows(),
                packet.index(), packet.title(), packet.colors());
        if (outcome.status() == FrameUploads.Status.INVALID) refuse(player, packet, FrameResult.Status.INVALID, 0);
        if (outcome.status() != FrameUploads.Status.COMPLETE) return;
        FrameUploads.Picture picture = outcome.picture();
        if (pays && emptyMaps(player) < maps) {
            reply(player, packet, FrameResult.Status.NEED_MAPS, maps);
            return;
        }
        if (!COOLDOWN.allow(id)) {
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
     * Hangs one glow item frame per tile, with the bottom row's middle tile at {@code clicked}. When that spot has no
     * room it tries the shifts {@link FrameGrid#shifts} lists, in order, with the stricter checks of {@link #frames}.
     * It hangs none, and returns an empty list, when no spot has a free wall behind every tile that {@code allowed}
     * accepts. Glow frames show the maps at full light, so the tree reads at night like a vanilla glow frame's map.
     */
    public static List<ItemFrame> hang(Level level, BlockPos clicked, Direction face, FrameData data, String language,
            Predicate<BlockPos> allowed) {
        if (face.getAxis().isVertical()) return List.of();
        Direction right = face.getCounterClockWise();
        List<ItemFrame> frames = List.of();
        for (int[] shift : FrameGrid.shifts(data.columns(), data.rows())) {
            boolean shifted = shift[0] != 0 || shift[1] != 0;
            frames = frames(level, clicked.relative(right, shift[0]).above(shift[1]), face, right, data, allowed, shifted);
            if (!frames.isEmpty()) break;
        }
        for (int index = 0; index < frames.size(); index++) {
            ItemFrame frame = frames.get(index);
            // A frame plays a sound for the item it gets. One placement sound stands for up to 48 of them.
            frame.setSilent(true);
            frame.setItem(FramedTreeItems.stack(data.tile(index), language), false);
            frame.setSilent(false);
            level.addFreshEntity(frame);
        }
        if (!frames.isEmpty()) frames.get(0).playPlacementSound();
        return frames;
    }

    /**
     * The frames for one spot, or none when any tile can't hang there. A shifted spot is one the player didn't aim at,
     * so it also needs a flat wall, an empty block in front, and no entity such as an armor stand in the way.
     */
    private static List<ItemFrame> frames(Level level, BlockPos anchor, Direction face, Direction right, FrameData data,
            Predicate<BlockPos> allowed, boolean shifted) {
        List<ItemFrame> frames = new ArrayList<>();
        for (int index = 0; index < data.maps().length; index++) {
            BlockPos pos = tilePos(anchor, right, data, index);
            BlockPos wall = pos.relative(face.getOpposite());
            ItemFrame frame = new GlowItemFrame(level, pos, face);
            if (!allowed.test(pos) || !frame.survives()) return List.of();
            if (shifted && (!level.getBlockState(wall).isFaceSturdy(level, wall, face) || !level.getBlockState(pos).isAir()
                    || !level.getEntities(frame, filledFrameBox(frame, pos, face)).isEmpty())) return List.of();
            frames.add(frame);
        }
        return frames;
    }

    /** An empty frame's box is smaller than the map it will hold, so check the whole block face at the frame's depth. */
    private static AABB filledFrameBox(ItemFrame frame, BlockPos pos, Direction face) {
        AABB depth = frame.getBoundingBox(), block = new AABB(pos);
        Direction.Axis axis = face.getAxis();
        return new AABB(axis == Direction.Axis.X ? depth.minX : block.minX, axis == Direction.Axis.Y ? depth.minY : block.minY,
                axis == Direction.Axis.Z ? depth.minZ : block.minZ, axis == Direction.Axis.X ? depth.maxX : block.maxX,
                axis == Direction.Axis.Y ? depth.maxY : block.maxY, axis == Direction.Axis.Z ? depth.maxZ : block.maxZ);
    }

    /**
     * Takes the whole tree down as one item when any of its frames loses its map: a punch, a broken wall, a piston,
     * or an explosion. Minecraft removes the frame before it asks for the drop on every path but the punch, so a
     * removed frame still takes its tree down. False leaves a frame that holds anything else to Minecraft.
     */
    public static boolean takeDown(ItemFrame frame, Entity breaker) {
        FrameData data = tile(frame);
        Level level = frame.level();
        Direction face = frame.getDirection();
        if (data == null || level.isClientSide() || face.getAxis().isVertical()) return false;
        if (!TAKEN_DOWN.add(frame)) return true;
        Direction right = face.getCounterClockWise();
        BlockPos clicked = frame.getPos().relative(right, -FrameGrid.right(data.columns(), data.index()))
                .below(FrameGrid.up(data.columns(), data.rows(), data.index()));
        for (int index = 0; index < data.maps().length; index++) {
            if (index == data.index()) continue;
            BlockPos pos = tilePos(clicked, right, data, index);
            AABB block = new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
            for (ItemFrame other : level.getEntitiesOfClass(ItemFrame.class, block)) {
                FrameData tile = other.getPos().equals(pos) && other.getDirection() == face ? tile(other) : null;
                if (tile != null && tile.index() == index && tile.samePicture(data) && TAKEN_DOWN.add(other)) other.discard();
            }
        }
        if (!frame.isRemoved()) frame.discard();
        if (!entityDrops(level) || breaker instanceof Player player && player.getAbilities().instabuild) return true;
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

    /** Minecraft's own item frames drop nothing with this game rule off. */
    private static boolean entityDrops(Level level) {
        //? if >=1.21.11 {
        return !(level instanceof net.minecraft.server.level.ServerLevel server)
                || server.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.ENTITY_DROPS);
        //?} else if >=1.21.2 {
        /*return !(level instanceof net.minecraft.server.level.ServerLevel server)
                || server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOENTITYDROPS);
        *///?} else {
        /*return level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOENTITYDROPS);
        *///?}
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

    /**
     * A creative inventory with no free slot deletes an item it is given, and one the player touches on the ground.
     * So the tree takes the hand there, and the item it replaces is thrown ahead as the drop key throws it.
     */
    private static void give(ServerPlayer player, ItemStack stack) {
        if (player.getInventory().getFreeSlot() >= 0 && player.getInventory().add(stack)) return;
        if (!player.getAbilities().instabuild) {
            ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), stack);
            drop.setNoPickUpDelay();
            player.level().addFreshEntity(drop);
            return;
        }
        ItemStack replaced = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        ItemEntity thrown = new ItemEntity(player.level(), player.getX(), player.getEyeY() - 0.3, player.getZ(), replaced);
        thrown.setPickUpDelay(40);
        thrown.setDeltaMovement(player.getLookAngle().scale(0.3));
        player.level().addFreshEntity(thrown);
    }

    private static void refuse(ServerPlayer player, FrameTileRequest packet, FrameResult.Status status, int maps) {
        UPLOADS.refuse(player.getUUID(), packet.requestId());
        reply(player, packet, status, maps);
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
