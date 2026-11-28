package net.jabbadolly.item;

import net.jabbadolly.JabbaDolly;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Port of ItemFoldedBarrelMover: right-click turns one folded dolly back into a dolly. */
public class FoldedDollyItem extends Item {
    public FoldedDollyItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            ItemStack dolly = new ItemStack(JabbaDolly.DOLLY.get());
            return InteractionResultHolder.success(ItemUtils.createFilledResult(stack, player, dolly, false));
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.jabbadolly.folded_hint").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }
}
