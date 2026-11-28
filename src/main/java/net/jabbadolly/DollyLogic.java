package net.jabbadolly;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;

import javax.annotation.Nullable;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Server-side pick up / place logic (port of ItemBarrelMover#pickupContainer / #placeContainer).
 * Only common classes are used here, so it is safe on a dedicated server.
 */
public final class DollyLogic {
    /** Same compound name as the original mod. */
    public static final String TAG_CONTAINER = "Container";
    public static final String K_BLOCK = "Block";
    public static final String K_STATE = "State";
    public static final String K_TYPE = "TEType";
    public static final String K_DATA = "NBT";
    public static final String K_SPAWNER = "isSpawner";

    public record Outcome(boolean success, boolean handled, @Nullable String message) {
        public static final Outcome PASS = new Outcome(false, false, null);
        public static final Outcome OK = new Outcome(true, true, null);

        static Outcome fail(String key) {
            return new Outcome(false, true, "message.jabbadolly." + key);
        }
    }

    private DollyLogic() {}

    @Nullable
    public static CompoundTag getContainer(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(TAG_CONTAINER, Tag.TAG_COMPOUND) ? tag.getCompound(TAG_CONTAINER) : null;
    }

    public static void clearContainer(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return;
        tag.remove(TAG_CONTAINER);
        // An empty dolly must have no NBT at all, so that the strict-NBT ingredient of the
        // diamond dolly recipe accepts it (and never accepts a loaded one).
        if (tag.isEmpty()) stack.setTag(null);
    }

    // ------------------------------------------------------------------ pick up

    public static Outcome pickup(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack dolly, boolean diamond) {
        if (getContainer(dolly) != null) return Outcome.PASS;
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || state.isAir()) return Outcome.PASS;
        if (player instanceof FakePlayer) return Outcome.fail("denied");

        MovableRules.Verdict verdict = MovableRules.check(state, be, diamond);
        if (verdict == MovableRules.Verdict.DENIED_SPAWNER) return Outcome.fail(diamond ? "spawner_disabled" : "spawner");
        if (!verdict.allowed()) return Outcome.fail("denied");

        if (!canEdit(level, pos, player)) return Outcome.fail("protected");
        if (state.getDestroySpeed(level, pos) < 0) return Outcome.fail("denied");

        BlockState saved = state;
        if (saved.hasProperty(BlockStateProperties.CHEST_TYPE)
                && saved.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE) {
            // Vanilla-style double chests: every half has its own 27-slot block entity, so we take just this
            // half and the other half turns back into a single chest on its own (ChestBlock#updateShape).
            // Other blocks with a chest_type property may share one inventory between halves: refuse.
            if (!(saved.getBlock() instanceof ChestBlock)) return Outcome.fail("double_chest");
            saved = saved.setValue(BlockStateProperties.CHEST_TYPE, ChestType.SINGLE);
        }
        if (isBusy(level, pos, state, player)) return Outcome.fail("in_use");
        if (saved.hasProperty(BlockStateProperties.WATERLOGGED)) saved = saved.setValue(BlockStateProperties.WATERLOGGED, false);
        if (saved.hasProperty(BlockStateProperties.OPEN)) saved = saved.setValue(BlockStateProperties.OPEN, false);

        // Claims / protection mods (FTB Chunks etc.) listen to the break event.
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, state, player);
        if (MinecraftForge.EVENT_BUS.post(event)) return Outcome.fail("protected");
        if (level.getBlockState(pos) != state || level.getBlockEntity(pos) != be) return Outcome.fail("denied");

        ResourceLocation typeKey = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        if (typeKey == null) return Outcome.fail("denied");

        CompoundTag data;
        try {
            data = be.saveWithoutMetadata();
        } catch (RuntimeException e) {
            JabbaDolly.LOGGER.error("[jabbadolly] failed to save block entity at {}", pos, e);
            return Outcome.fail("denied");
        }
        data.remove("x");
        data.remove("y");
        data.remove("z");
        data.remove("id");
        int max = DollyConfig.get(DollyConfig.MAX_DATA_BYTES::get, 262144);
        if (byteSize(data) > max) return Outcome.fail("too_complex");

        CompoundTag container = new CompoundTag();
        container.putString(K_BLOCK, BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        container.put(K_STATE, NbtUtils.writeBlockState(saved));
        container.putString(K_TYPE, typeKey.toString());
        container.put(K_DATA, data);
        container.putBoolean(K_SPAWNER, verdict == MovableRules.Verdict.ALLOWED_SPAWNER);

        // Remove the block without letting it drop its inventory: the block entity goes first, so
        // onRemove() of chests/machines finds nothing to spill (the position is already air by then).
        level.removeBlockEntity(pos);
        if (!level.setBlock(pos, level.getFluidState(pos).createLegacyBlock(), Block.UPDATE_ALL)) {
            // Could not remove the block: put the data back into the (recreated) block entity and bail out.
            BlockEntity again = level.getBlockEntity(pos);
            if (again != null) {
                again.load(data);
                again.setChanged();
            }
            return Outcome.fail("protected");
        }
        dolly.getOrCreateTag().put(TAG_CONTAINER, container);

        closeInvalidMenus(level);
        level.gameEvent(player, GameEvent.BLOCK_DESTROY, pos);
        SoundType sound = state.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getBreakSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        return Outcome.OK;
    }

    // ------------------------------------------------------------------ place

    public static Outcome place(ServerLevel level, BlockPlaceContext ctx, ServerPlayer player, ItemStack dolly,
                                InteractionHand hand, boolean diamond) {
        CompoundTag container = getContainer(dolly);
        if (container == null) return Outcome.PASS;
        if (player instanceof FakePlayer) return Outcome.fail("denied");

        BlockState stored = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), container.getCompound(K_STATE));
        ResourceLocation typeKey = ResourceLocation.tryParse(container.getString(K_TYPE));
        BlockEntityType<?> type = typeKey == null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(typeKey).orElse(null);
        if (stored.isAir() || type == null) return Outcome.fail("unknown_block");

        BlockPos target = ctx.getClickedPos();
        Direction face = ctx.getClickedFace();
        if (!ctx.canPlace() || !level.isInWorldBounds(target) || !level.getWorldBorder().isWithinBounds(target)) {
            return Outcome.fail("cannot_place");
        }
        if (!player.mayUseItemAt(target, face, dolly) || !canEdit(level, target, player)) return Outcome.fail("protected");

        BlockState state = orient(stored, player);
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(target).getType() == Fluids.WATER);
        }
        if (!state.canSurvive(level, target) || !level.isUnobstructed(state, target, CollisionContext.of(player))) {
            return Outcome.fail("cannot_place");
        }

        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, target);
        if (!level.setBlock(target, state, Block.UPDATE_ALL)) return Outcome.fail("cannot_place");
        if (ForgeEventFactory.onBlockPlace(player, snapshot, face)) {
            snapshot.restore(true, false);
            return Outcome.fail("protected");
        }
        BlockEntity be = level.getBlockEntity(target);
        if (be == null || be.getType() != type) {
            level.removeBlockEntity(target);
            snapshot.restore(true, false);
            return Outcome.fail("unknown_block");
        }

        CompoundTag data = container.getCompound(K_DATA).copy();
        data.putString("id", typeKey.toString());
        data.putInt("x", target.getX());
        data.putInt("y", target.getY());
        data.putInt("z", target.getZ());
        try {
            be.load(data);
        } catch (RuntimeException e) {
            JabbaDolly.LOGGER.error("[jabbadolly] failed to load carried block entity {} at {}", typeKey, target, e);
            level.removeBlockEntity(target);
            snapshot.restore(true, false);
            return Outcome.fail("unknown_block");
        }
        be.setChanged();
        BlockState now = level.getBlockState(target);
        level.sendBlockUpdated(target, now, now, Block.UPDATE_ALL);
        level.updateNeighbourForOutputSignal(target, now.getBlock());
        level.gameEvent(player, GameEvent.BLOCK_PLACE, target);
        SoundType sound = now.getSoundType(level, target, player);
        level.playSound(null, target, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);

        boolean spawner = container.getBoolean(K_SPAWNER);
        clearContainer(dolly);
        if (spawner && diamond && !player.getAbilities().instabuild) {
            dolly.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
        }
        return Outcome.OK;
    }

    // ------------------------------------------------------------------ helpers

    private static boolean canEdit(ServerLevel level, BlockPos pos, ServerPlayer player) {
        return player.mayBuild()
                && level.mayInteract(player, pos)
                && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer());
    }

    /** Someone has this (or, conservatively, any nearby) container open: moving it now could dupe items. */
    private static boolean isBusy(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player) {
        if (state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN)) return true;
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity && ChestBlockEntity.getOpenCount(level, pos) > 0) return true;
        int radius = DollyConfig.get(DollyConfig.BUSY_RADIUS::get, 8);
        if (radius <= 0) return false;
        Vec3 center = Vec3.atCenterOf(pos);
        double r2 = (double) radius * radius;
        for (ServerPlayer other : level.players()) {
            if (other != player && other.containerMenu != other.inventoryMenu && other.distanceToSqr(center) <= r2) {
                return true;
            }
        }
        return false;
    }

    private static void closeInvalidMenus(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (p.containerMenu != p.inventoryMenu && !p.containerMenu.stillValid(p)) p.closeContainer();
        }
    }

    /** Turn the "facing" towards the player, like the original did per supported mod. */
    static BlockState orient(BlockState state, ServerPlayer player) {
        if (!DollyConfig.get(DollyConfig.ROTATE_TO_PLAYER::get, true)) return state;
        for (Property<?> prop : state.getProperties()) {
            if (!(prop instanceof DirectionProperty dp)) continue;
            // "subfacing" is used by Titanium-based mods (Functional Storage drawers, etc.)
            String name = dp.getName();
            if (!name.equals("facing") && !name.equals("horizontal_facing") && !name.equals("subfacing")) continue;
            Direction current = state.getValue(dp);
            Direction want = player.getDirection().getOpposite();
            if (dp.getPossibleValues().contains(Direction.UP)) {
                if (DollyConfig.get(DollyConfig.ALLOW_VERTICAL_PLACEMENT::get, true)) {
                    float pitch = player.getXRot();
                    if (pitch > 65.0F) want = Direction.UP;
                    else if (pitch < -65.0F) want = Direction.DOWN;
                } else if (current.getAxis() == Direction.Axis.Y) {
                    want = current;
                }
            }
            return dp.getPossibleValues().contains(want) ? state.setValue(dp, want) : state;
        }
        return state;
    }

    static int byteSize(CompoundTag tag) {
        CountingStream counter = new CountingStream();
        try (DataOutputStream out = new DataOutputStream(counter)) {
            NbtIo.write(tag, out);
        } catch (IOException e) {
            return Integer.MAX_VALUE;
        }
        return counter.count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) counter.count;
    }

    private static final class CountingStream extends OutputStream {
        long count;

        @Override
        public void write(int b) {
            count++;
        }

        @Override
        public void write(byte[] b, int off, int len) {
            count += len;
        }
    }
}
