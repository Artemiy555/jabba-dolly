package net.jabbadolly.client;

import net.jabbadolly.JabbaDolly;
import net.jabbadolly.item.DollyItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client only (never loaded on a dedicated server): empty/loaded dolly textures. */
@Mod.EventBusSubscriber(modid = JabbaDolly.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ResourceLocation filled = JabbaDolly.id("filled");
            ItemProperties.register(JabbaDolly.DOLLY.get(), filled, (stack, level, entity, seed) -> DollyItem.isFilled(stack) ? 1.0F : 0.0F);
            ItemProperties.register(JabbaDolly.DIAMOND_DOLLY.get(), filled, (stack, level, entity, seed) -> DollyItem.isFilled(stack) ? 1.0F : 0.0F);
        });
    }
}
