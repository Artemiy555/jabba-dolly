package net.jabbadolly;

import com.mojang.logging.LogUtils;
import net.jabbadolly.item.DollyItem;
import net.jabbadolly.item.FoldedDollyItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

/**
 * 1.20.1 port of the JABBA dolly (originally by ProfMobius, 1.7.10 fork maintained by GT: New Horizons).
 * Licensed under CC BY-NC-SA 4.0, like the original.
 */
@Mod(JabbaDolly.MODID)
public final class JabbaDolly {
    public static final String MODID = "jabbadolly";
    public static final Logger LOGGER = LogUtils.getLogger();

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    /** Plain dolly: unlimited uses, can be folded (sneak + right-click in the air). */
    public static final RegistryObject<DollyItem> DOLLY = ITEMS.register("dolly",
            () -> new DollyItem(DollyItem.Type.NORMAL, new Item.Properties().stacksTo(1)));
    /** Diamond dolly: like the plain one, but can also carry spawners (6 spawner moves, if enabled in config). */
    public static final RegistryObject<DollyItem> DIAMOND_DOLLY = ITEMS.register("diamond_dolly",
            () -> new DollyItem(DollyItem.Type.DIAMOND, new Item.Properties().durability(DollyItem.DIAMOND_USES)));
    /** Folded dolly: stackable storage form of the plain dolly. */
    public static final RegistryObject<FoldedDollyItem> FOLDED_DOLLY = ITEMS.register("folded_dolly",
            () -> new FoldedDollyItem(new Item.Properties().stacksTo(64)));

    public JabbaDolly(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        ITEMS.register(modBus);
        modBus.addListener(this::addCreative);
        modBus.addListener(this::onConfigChanged);
        modBus.addListener(this::onConfigLoaded);
        context.registerConfig(ModConfig.Type.COMMON, DollyConfig.SPEC);
        CraftingHelper.register(DiamondDollyEnabledCondition.Serializer.INSTANCE);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(DOLLY);
            event.accept(DIAMOND_DOLLY);
            event.accept(FOLDED_DOLLY);
        }
    }

    private void onConfigLoaded(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == DollyConfig.SPEC) MovableRules.invalidate();
    }

    private void onConfigChanged(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == DollyConfig.SPEC) MovableRules.invalidate();
    }
}
