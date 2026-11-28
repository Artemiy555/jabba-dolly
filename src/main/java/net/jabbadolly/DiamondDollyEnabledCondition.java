package net.jabbadolly;

import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;

/** Recipe condition {@code jabbadolly:diamond_dolly_enabled}, backed by the common config. */
public final class DiamondDollyEnabledCondition implements ICondition {
    public static final ResourceLocation NAME = JabbaDolly.id("diamond_dolly_enabled");
    public static final DiamondDollyEnabledCondition INSTANCE = new DiamondDollyEnabledCondition();

    private DiamondDollyEnabledCondition() {}

    @Override
    public ResourceLocation getID() {
        return NAME;
    }

    @Override
    public boolean test(IContext context) {
        return DollyConfig.get(DollyConfig.DIAMOND_DOLLY_ENABLED::get, true);
    }

    public static final class Serializer implements IConditionSerializer<DiamondDollyEnabledCondition> {
        public static final Serializer INSTANCE = new Serializer();

        @Override
        public void write(JsonObject json, DiamondDollyEnabledCondition value) {}

        @Override
        public DiamondDollyEnabledCondition read(JsonObject json) {
            return DiamondDollyEnabledCondition.INSTANCE;
        }

        @Override
        public ResourceLocation getID() {
            return NAME;
        }
    }
}
