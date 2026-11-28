package net.jabbadolly.item;

import net.jabbadolly.DollyConfig;
import net.jabbadolly.DollyLogic;
import net.jabbadolly.JabbaDolly;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The dolly (port of ItemBarrelMover / ItemDiamondMover). Right-click a movable container to load it,
 * right-click a block face to put it down again. All world logic runs on the logical server.
 */
public class DollyItem extends Item {
    /** Original ItemDiamondMover: setMaxDamage(6), damaged only by spawner placement. */
    public static final int DIAMOND_USES = 6;

    public enum Type { NORMAL, DIAMOND }

    private final Type type;

    public DollyItem(Type type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public Type getType() {
        return type;
    }

    public static boolean isFilled(ItemStack stack) {
        return DollyLogic.getContainer(stack) != null;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        boolean filled = isFilled(stack);
        if (level.isClientSide) {
            // Do not predict anything; the server decides. Swallowing the click while loaded
            // avoids the client opening/using the clicked block.
            return filled ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) return InteractionResult.PASS;
        if (player.getCooldowns().isOnCooldown(this)) return filled ? InteractionResult.FAIL : InteractionResult.PASS;

        boolean diamond = type == Type.DIAMOND;
        DollyLogic.Outcome outcome = filled
                ? DollyLogic.place(sl, new BlockPlaceContext(context), sp, stack, context.getHand(), diamond)
                : DollyLogic.pickup(sl, context.getClickedPos(), sp, stack, diamond);

        if (outcome.message() != null) {
            sp.displayClientMessage(Component.translatable(outcome.message()).withStyle(ChatFormatting.RED), true);
        }
        if (outcome.success()) {
            int cd = DollyConfig.get(DollyConfig.COOLDOWN_TICKS::get, 10);
            if (cd > 0) player.getCooldowns().addCooldown(this, cd);
            return InteractionResult.SUCCESS;
        }
        // A refused pick-up of a container swallows the click so the message stays visible;
        // anything that is not a container (no block entity) falls through to normal behaviour.
        return outcome.handled() ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Folding (original: sneak + right-click with an empty normal dolly).
        if (type == Type.NORMAL && player.isShiftKeyDown() && !isFilled(stack)
                && !DollyConfig.get(DollyConfig.DISABLE_DOLLY_FOLDING::get, false)) {
            if (!level.isClientSide) {
                ItemStack folded = new ItemStack(JabbaDolly.FOLDED_DOLLY.get());
                return InteractionResultHolder.success(ItemUtils.createFilledResult(stack, player, folded, false));
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || !isFilled(stack)) return;
        if (player.isCreative() || player.isSpectator() || !DollyConfig.get(DollyConfig.SLOWNESS::get, true)) return;
        int amp = DollyConfig.get(DollyConfig.SLOWNESS_AMPLIFIER::get, 1);
        refresh(player, MobEffects.MOVEMENT_SLOWDOWN, amp);
        refresh(player, MobEffects.DIG_SLOWDOWN, amp);
    }

    /** Re-apply only when about to run out, to avoid sending an effect packet every tick. */
    private static void refresh(Player player, MobEffect effect, int amp) {
        MobEffectInstance cur = player.getEffect(effect);
        if (cur == null || cur.getAmplifier() < amp || (cur.getAmplifier() == amp && cur.getDuration() <= 5)) {
            player.addEffect(new MobEffectInstance(effect, 25, amp, false, false, true));
        }
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return isFilled(stack) ? getDescriptionId() + ".full" : getDescriptionId();
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag container = DollyLogic.getContainer(stack);
        if (container != null) {
            ResourceLocation id = ResourceLocation.tryParse(container.getString(DollyLogic.K_BLOCK));
            Block block = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            Component name = block != null ? block.getName() : Component.literal(String.valueOf(id));
            tooltip.add(Component.translatable("tooltip.jabbadolly.contains", name).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.jabbadolly.place_hint").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.jabbadolly.usage").withStyle(ChatFormatting.GRAY));
        if (type == Type.DIAMOND) {
            tooltip.add(Component.translatable("tooltip.jabbadolly.spawner").withStyle(ChatFormatting.AQUA));
        } else if (!DollyConfig.get(DollyConfig.DISABLE_DOLLY_FOLDING::get, false)) {
            tooltip.add(Component.translatable("tooltip.jabbadolly.folding_hint.1").withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("tooltip.jabbadolly.folding_hint.2").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    // A loaded dolly carries a whole container: do not let it burn, explode or despawn.
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && isFilled(stack) && !entity.isInvulnerable()) entity.setInvulnerable(true);
        return false;
    }

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return isFilled(stack) ? Integer.MAX_VALUE : super.getEntityLifespan(stack, level);
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repairCandidate) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return false;
    }
}
