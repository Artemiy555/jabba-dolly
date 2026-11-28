package net.jabbadolly.gametest;

import com.mojang.authlib.GameProfile;
import net.jabbadolly.DollyLogic;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import java.util.UUID;
import net.jabbadolly.JabbaDolly;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Only registered when GameTests are enabled (runGameTestServer / forge.enabledGameTestNamespaces);
 * inert in a normal client or server.
 */
@GameTestHolder(JabbaDolly.MODID)
@PrefixGameTestTemplate(false)
public final class DollyGameTests {
    private static final String TEMPLATE = "empty3x3x3";
    private static final BlockPos FLOOR = new BlockPos(2, 0, 2);
    private static final BlockPos TARGET = FLOOR.above();

    private DollyGameTests() {}

    @GameTest(template = TEMPLATE)
    public static void chestRoundTripKeepsItems(GameTestHelper h) {
        BlockPos chest = new BlockPos(0, 1, 0);
        h.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
        Container inv = container(h, chest);
        inv.setItem(0, new ItemStack(Items.DIAMOND, 5));
        inv.setItem(26, new ItemStack(Items.IRON_INGOT, 64));

        ServerPlayer player = mockPlayer(h);
        ItemStack dolly = new ItemStack(JabbaDolly.DOLLY.get());
        DollyLogic.Outcome up = DollyLogic.pickup(h.getLevel(), h.absolutePos(chest), player, dolly, false);
        check(h, up.success(), "pickup failed: " + up.message());
        h.assertBlockPresent(Blocks.AIR, chest);
        check(h, DollyLogic.getContainer(dolly) != null, "dolly is not loaded");
        check(h, h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(h.absolutePos(chest)).inflate(2)).isEmpty(), "items were dropped");

        placeOnFloor(h, player, dolly, false);
        h.assertBlockPresent(Blocks.CHEST, TARGET);
        Container moved = container(h, TARGET);
        check(h, moved.getItem(0).is(Items.DIAMOND) && moved.getItem(0).getCount() == 5, "slot 0 lost");
        check(h, moved.getItem(26).is(Items.IRON_INGOT) && moved.getItem(26).getCount() == 64, "slot 26 lost");
        check(h, dolly.getTag() == null, "dolly still has NBT after placing");
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void doubleChestSplitsCleanly(GameTestHelper h) {
        // facing north: the LEFT half connects to the east (clockwise) neighbour, which is the RIGHT half.
        BlockPos left = new BlockPos(0, 1, 0);
        BlockPos right = new BlockPos(1, 1, 0);
        BlockState base = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        h.setBlock(left, base.setValue(ChestBlock.TYPE, ChestType.LEFT));
        h.setBlock(right, base.setValue(ChestBlock.TYPE, ChestType.RIGHT));
        container(h, left).setItem(3, new ItemStack(Items.GOLD_INGOT, 7));
        container(h, right).setItem(4, new ItemStack(Items.EMERALD, 9));

        ServerPlayer player = mockPlayer(h);
        ItemStack dolly = new ItemStack(JabbaDolly.DOLLY.get());
        DollyLogic.Outcome up = DollyLogic.pickup(h.getLevel(), h.absolutePos(left), player, dolly, false);
        check(h, up.success(), "pickup failed: " + up.message());
        BlockState rest = h.getBlockState(right);
        check(h, rest.is(Blocks.CHEST) && rest.getValue(ChestBlock.TYPE) == ChestType.SINGLE, "other half is not single: " + rest);
        check(h, container(h, right).getItem(4).getCount() == 9, "other half lost its items");

        placeOnFloor(h, player, dolly, false);
        BlockState placed = h.getBlockState(TARGET);
        check(h, placed.is(Blocks.CHEST) && placed.getValue(ChestBlock.TYPE) == ChestType.SINGLE, "placed chest is not single: " + placed);
        check(h, container(h, TARGET).getItem(3).getCount() == 7, "carried half lost its items");
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void barrelKeepsItemsAndFaces(GameTestHelper h) {
        BlockPos barrel = new BlockPos(0, 1, 0);
        h.setBlock(barrel, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        container(h, barrel).setItem(10, new ItemStack(Items.COAL, 33));
        ServerPlayer player = mockPlayer(h);
        ItemStack dolly = new ItemStack(JabbaDolly.DOLLY.get());
        check(h, DollyLogic.pickup(h.getLevel(), h.absolutePos(barrel), player, dolly, false).success(), "barrel pickup failed");
        placeOnFloor(h, player, dolly, false);
        h.assertBlockPresent(Blocks.BARREL, TARGET);
        check(h, container(h, TARGET).getItem(10).getCount() == 33, "barrel lost items");
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void unlistedBlocksAndSpawnersAreRefused(GameTestHelper h) {
        BlockPos furnace = new BlockPos(0, 1, 0);
        BlockPos spawner = new BlockPos(1, 1, 0);
        h.setBlock(furnace, Blocks.FURNACE);
        h.setBlock(spawner, Blocks.SPAWNER);
        ServerPlayer player = mockPlayer(h);

        ItemStack dolly = new ItemStack(JabbaDolly.DOLLY.get());
        DollyLogic.Outcome f = DollyLogic.pickup(h.getLevel(), h.absolutePos(furnace), player, dolly, false);
        check(h, !f.success() && f.handled(), "furnace should be refused");
        h.assertBlockPresent(Blocks.FURNACE, furnace);

        DollyLogic.Outcome s = DollyLogic.pickup(h.getLevel(), h.absolutePos(spawner), player, dolly, false);
        check(h, !s.success(), "normal dolly must not take spawners");
        ItemStack diamond = new ItemStack(JabbaDolly.DIAMOND_DOLLY.get());
        DollyLogic.Outcome d = DollyLogic.pickup(h.getLevel(), h.absolutePos(spawner), player, diamond, true);
        check(h, !d.success(), "spawners are disabled by default config");
        h.assertBlockPresent(Blocks.SPAWNER, spawner);
        // (a damageable item always carries a Damage tag, so check the carried data, not the whole tag)
        check(h, dolly.getTag() == null && DollyLogic.getContainer(diamond) == null, "refused pickup changed the dolly");
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void recipesLoadAndRefuseLoadedDolly(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager();
        check(h, recipes.byKey(JabbaDolly.id("dolly")).isPresent(), "dolly recipe missing");
        check(h, recipes.byKey(JabbaDolly.id("dolly_from_folded")).isPresent(), "unfold recipe missing");
        var diamond = recipes.byKey(JabbaDolly.id("diamond_dolly"));
        check(h, diamond.isPresent(), "diamond dolly recipe missing (condition/forge:nbt ingredient failed?)");
        var ingredient = diamond.get().getIngredients().stream().filter(i -> !i.isEmpty()
                && i.test(new ItemStack(JabbaDolly.DOLLY.get()))).findFirst();
        check(h, ingredient.isPresent(), "empty dolly is not accepted by the diamond recipe");
        ItemStack loaded = new ItemStack(JabbaDolly.DOLLY.get());
        loaded.getOrCreateTag().put(DollyLogic.TAG_CONTAINER, new net.minecraft.nbt.CompoundTag());
        check(h, !ingredient.get().test(loaded), "a loaded dolly must not be usable in the diamond recipe");
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void configPatternsMatch(GameTestHelper h) {
        var m = net.jabbadolly.MovableRules.BlockMatcher.of(java.util.List.of("gtceu:*_crate", "*:*arrel", "#minecraft:logs", "trapped_chest"));
        check(h, m.matches(Blocks.BARREL.defaultBlockState()), "glob '*:*arrel' should match minecraft:barrel");
        check(h, m.matches(Blocks.OAK_LOG.defaultBlockState()), "tag #minecraft:logs should match oak_log");
        check(h, m.matches(Blocks.TRAPPED_CHEST.defaultBlockState()), "bare id should default to minecraft:");
        check(h, !m.matches(Blocks.CHEST.defaultBlockState()), "chest must not match");
        h.succeed();
    }

    /**
     * A survival ServerPlayer that is not added to the player list. GameTestHelper#makeMockServerPlayerInLevel
     * crashes on Forge 1.20.1 (its connection has no netty channel), so packets here are just queued and dropped.
     */
    private static ServerPlayer mockPlayer(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "dolly-test"));
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        Vec3 pos = h.absoluteVec(new Vec3(0.5, 6.0, 0.5));
        p.moveTo(pos.x, pos.y, pos.z, 0.0F, 0.0F);
        return p;
    }

    private static Container container(GameTestHelper h, BlockPos rel) {
        BlockEntity be = h.getBlockEntity(rel);
        if (!(be instanceof Container c)) throw new net.minecraft.gametest.framework.GameTestAssertException("no container at " + rel);
        return c;
    }

    private static void placeOnFloor(GameTestHelper h, ServerPlayer player, ItemStack dolly, boolean diamond) {
        h.setBlock(FLOOR, Blocks.STONE);
        BlockPos floorAbs = h.absolutePos(FLOOR);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floorAbs).add(0, 0.5, 0), Direction.UP, floorAbs, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, dolly);
        BlockPlaceContext ctx = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, dolly, hit);
        DollyLogic.Outcome out = DollyLogic.place(h.getLevel(), ctx, player, dolly, InteractionHand.MAIN_HAND, diamond);
        check(h, out.success(), "place failed: " + out.message());
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) throw new net.minecraft.gametest.framework.GameTestAssertException(message);
    }
}
