package net.jabbadolly;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.function.Supplier;

/**
 * Common config: {@code config/jabbadolly-common.toml}. Read on the logical server, so on a dedicated server
 * the server's copy is the one that matters. Changes to the lists are picked up on file reload.
 */
public final class DollyConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ALLOWED_BLOCKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DENIED_BLOCKS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ALLOWED_BLOCK_ENTITY_CLASSES;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DENIED_BLOCK_ENTITY_CLASSES;

    public static final ForgeConfigSpec.BooleanValue DIAMOND_DOLLY_ENABLED;
    public static final ForgeConfigSpec.BooleanValue DIAMOND_DOLLY_SPAWNERS;
    public static final ForgeConfigSpec.BooleanValue DISABLE_DOLLY_FOLDING;
    public static final ForgeConfigSpec.BooleanValue ROTATE_TO_PLAYER;
    public static final ForgeConfigSpec.BooleanValue ALLOW_VERTICAL_PLACEMENT;
    public static final ForgeConfigSpec.BooleanValue SLOWNESS;
    public static final ForgeConfigSpec.IntValue SLOWNESS_AMPLIFIER;
    public static final ForgeConfigSpec.IntValue MAX_DATA_BYTES;
    public static final ForgeConfigSpec.IntValue BUSY_RADIUS;
    public static final ForgeConfigSpec.IntValue COOLDOWN_TICKS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("What the dolly may pick up.",
                "Order of checks: spawner rule -> denied lists/tag -> allowed lists/tag. A block that matches nothing is NOT movable.",
                "Block patterns: a full block id ('minecraft:chest'), a glob with '*' ('gtceu:*_crate', '*:lootr_*'),",
                "or a block tag prefixed with '#' ('#forge:chests/wooden').",
                "The datapack tags #jabbadolly:movable, #jabbadolly:immovable and #jabbadolly:spawners are checked as well.")
                .push("rules");
        ALLOWED_BLOCKS = b.comment("Blocks that may be picked up (with their block entity data).")
                .defineListAllowEmpty(List.of("allowedBlocks"), () -> List.of(
                        "minecraft:chest",
                        "minecraft:trapped_chest",
                        "minecraft:barrel",
                        "quark:*_chest",
                        "sophisticatedstorage:*chest",
                        "sophisticatedstorage:*barrel*",
                        "gtceu:*_crate",
                        "gtceu:*_drum",
                        "ae2:sky_stone_chest",
                        "ae2:smooth_sky_stone_chest"
                ), DollyConfig::isString);
        DENIED_BLOCKS = b.comment("Blocks that may never be picked up. Wins over every allow rule.")
                .defineListAllowEmpty(List.of("deniedBlocks"), () -> List.of(
                        "lootr:*",
                        "*:lootr_*",
                        "minecraft:spawner",
                        "minecraft:end_portal",
                        "minecraft:end_gateway",
                        "minecraft:*command_block",
                        "minecraft:structure_block",
                        "minecraft:jigsaw",
                        "ae2:*cable*",
                        "ae2:controller",
                        "ae2:*interface*",
                        "ae2:*pattern_provider*",
                        "ae2:drive",
                        "ae2:*crafting*",
                        "ae2:*spatial*",
                        "enderio:*conduit*",
                        "cb_multipart:*",
                        "sophisticatedstorage:controller",
                        "sophisticatedstorage:storage_*",
                        "sophisticatedstorage:*_storage_connector",
                        "functionalstorage:*controller*",
                        "gtceu:*_multiblock_tank",
                        "gtceu:*_tank_valve"
                ), DollyConfig::isString);
        ALLOWED_BLOCK_ENTITY_CLASSES = b.comment(
                        "Fully qualified Java class/interface names. A block entity that is an instance of one of these is movable",
                        "(this is how the original 1.7.10 mod listed movable tiles). Classes that are not installed are ignored.")
                .defineListAllowEmpty(List.of("allowedBlockEntityClasses"), () -> List.of(
                        "net.minecraft.world.level.block.entity.ChestBlockEntity"
                ), DollyConfig::isString);
        DENIED_BLOCK_ENTITY_CLASSES = b.comment(
                        "Fully qualified Java class/interface names that are never movable. Checked against the block entity and,",
                        "for GregTech machines, against the machine object returned by getMetaMachine() (multiblock parts/controllers).")
                .defineListAllowEmpty(List.of("deniedBlockEntityClasses"), () -> List.of(
                        "net.minecraft.world.level.block.entity.SpawnerBlockEntity",
                        "net.minecraft.world.level.block.entity.CommandBlockEntity",
                        "net.minecraft.world.level.block.entity.StructureBlockEntity",
                        "net.minecraft.world.level.block.entity.JigsawBlockEntity",
                        "net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity",
                        "net.minecraft.world.level.block.entity.TheEndPortalBlockEntity",
                        "noobanidus.mods.lootr.api.blockentity.ILootBlockEntity",
                        "appeng.api.networking.IInWorldGridNodeHost",
                        "com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart",
                        "com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController",
                        "com.enderio.conduits.common.conduit.block.ConduitBlockEntity",
                        "codechicken.multipart.block.TileMultipart",
                        "com.buuz135.functionalstorage.block.tile.DrawerControllerTile",
                        "com.buuz135.functionalstorage.block.tile.StorageControllerTile",
                        "ic2.core.block.machine.tileentity.TileEntityNuke"
                ), DollyConfig::isString);
        b.pop();

        b.push("dolly");
        DIAMOND_DOLLY_ENABLED = b.comment("Enable the Diamond Dolly crafting recipe (original option 'diamondDollyActive').")
                .define("diamondDollyEnabled", true);
        DIAMOND_DOLLY_SPAWNERS = b.comment(
                        "Allow the Diamond Dolly to carry mob spawners (blocks in #jabbadolly:spawners or spawner block entities).",
                        "Each spawner placement costs 1 of its " + 6 + " uses, as in the original. Off by default.",
                        "When on, this overrides the spawner entries in deniedBlocks/deniedBlockEntityClasses.")
                .define("diamondDollyCanMoveSpawners", false);
        DISABLE_DOLLY_FOLDING = b.comment("Disables folding dollies into stackable Folded Dollies (original option 'disableDollyStacking').")
                .define("disableDollyFolding", false);
        ROTATE_TO_PLAYER = b.comment("When placing, turn the block's 'facing' towards the player (like the original).")
                .define("rotateToPlayer", true);
        ALLOW_VERTICAL_PLACEMENT = b.comment("If the block can face up/down (barrels, crates), looking steeply up/down places it vertically",
                        "(original option 'allowVerticalPlacement').")
                .define("allowVerticalPlacement", true);
        SLOWNESS = b.comment("Carrying a loaded dolly gives Slowness and Mining Fatigue (like the original).")
                .define("slowness", true);
        SLOWNESS_AMPLIFIER = b.comment("Amplifier of those effects (0 = level I). Original: 1.")
                .defineInRange("slownessAmplifier", 1, 0, 4);
        MAX_DATA_BYTES = b.comment(
                        "Maximum size (bytes of uncompressed NBT) of a block entity that may be picked up.",
                        "The original used 1048576, but item NBT is sent to clients and very large stacks can disconnect them.")
                .defineInRange("maxDataBytes", 262144, 1024, 1048576);
        BUSY_RADIUS = b.comment(
                        "Refuse to pick up a container while another player within this many blocks has any container screen open",
                        "(prevents duping through an open GUI). 0 disables the check.")
                .defineInRange("busyCheckRadius", 8, 0, 64);
        COOLDOWN_TICKS = b.comment("Cooldown after picking up / placing, so holding right-click does not immediately pick the block up again.")
                .defineInRange("cooldownTicks", 10, 0, 100);
        b.pop();

        SPEC = b.build();
    }

    private DollyConfig() {}

    private static boolean isString(Object o) {
        return o instanceof String;
    }

    /** Safe read: returns the fallback if the config is not loaded yet. */
    public static <T> T get(Supplier<T> value, T fallback) {
        try {
            return value.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }
}
