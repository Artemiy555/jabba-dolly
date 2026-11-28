package net.jabbadolly;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Allow/deny logic. Port of ItemBarrelMover#isTEMovable from JABBA (GTNH fork), with the class lists moved
 * into config and extended with block-id patterns and datapack tags.
 */
public final class MovableRules {
    public static final TagKey<Block> MOVABLE = TagKey.create(Registries.BLOCK, JabbaDolly.id("movable"));
    public static final TagKey<Block> IMMOVABLE = TagKey.create(Registries.BLOCK, JabbaDolly.id("immovable"));
    public static final TagKey<Block> SPAWNERS = TagKey.create(Registries.BLOCK, JabbaDolly.id("spawners"));

    public enum Verdict {
        ALLOWED,
        ALLOWED_SPAWNER,
        DENIED,
        DENIED_SPAWNER,
        NOT_LISTED;

        public boolean allowed() {
            return this == ALLOWED || this == ALLOWED_SPAWNER;
        }
    }

    private static volatile Compiled compiled;
    private static final Map<Class<?>, Method> META_MACHINE_GETTERS = new ConcurrentHashMap<>();
    private static final Method NO_METHOD;

    static {
        try {
            NO_METHOD = Object.class.getMethod("hashCode");
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private MovableRules() {}

    public static void invalidate() {
        compiled = null;
    }

    public static boolean isSpawner(BlockState state, BlockEntity be) {
        return be instanceof SpawnerBlockEntity || state.is(SPAWNERS);
    }

    public static Verdict check(BlockState state, BlockEntity be, boolean diamondDolly) {
        Compiled c = compiled();
        // Spawners first, as in the original: only the diamond dolly, and only if enabled.
        if (isSpawner(state, be)) {
            boolean enabled = DollyConfig.get(DollyConfig.DIAMOND_DOLLY_SPAWNERS::get, false);
            return diamondDolly && enabled ? Verdict.ALLOWED_SPAWNER : Verdict.DENIED_SPAWNER;
        }
        if (state.is(IMMOVABLE) || c.denied.matches(state) || c.isDeniedClass(be)) {
            return Verdict.DENIED;
        }
        if (state.is(MOVABLE) || c.allowed.matches(state) || c.isAllowedClass(be)) {
            return Verdict.ALLOWED;
        }
        return Verdict.NOT_LISTED;
    }

    private static Compiled compiled() {
        Compiled c = compiled;
        if (c == null) {
            c = new Compiled(
                    BlockMatcher.of(DollyConfig.get(DollyConfig.ALLOWED_BLOCKS::get, List.of())),
                    BlockMatcher.of(DollyConfig.get(DollyConfig.DENIED_BLOCKS::get, List.of())),
                    loadClasses(DollyConfig.get(DollyConfig.ALLOWED_BLOCK_ENTITY_CLASSES::get, List.of())),
                    loadClasses(DollyConfig.get(DollyConfig.DENIED_BLOCK_ENTITY_CLASSES::get, List.of())));
            compiled = c;
        }
        return c;
    }

    private static List<Class<?>> loadClasses(List<? extends String> names) {
        List<Class<?>> out = new ArrayList<>();
        for (String raw : names) {
            String name = raw.trim();
            if (name.isEmpty()) continue;
            try {
                out.add(Class.forName(name, false, MovableRules.class.getClassLoader()));
            } catch (ClassNotFoundException | LinkageError e) {
                JabbaDolly.LOGGER.debug("[jabbadolly] class {} from config is not present, ignoring", name);
            }
        }
        return out;
    }

    /** GregTech CEu machines live in a generic block entity; the interesting object is getMetaMachine(). */
    private static Object metaMachine(BlockEntity be) {
        Method m = META_MACHINE_GETTERS.computeIfAbsent(be.getClass(), cls -> {
            try {
                Method found = cls.getMethod("getMetaMachine");
                return found.getParameterCount() == 0 ? found : NO_METHOD;
            } catch (NoSuchMethodException | SecurityException e) {
                return NO_METHOD;
            }
        });
        if (m == NO_METHOD) return null;
        try {
            return m.invoke(be);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private record Compiled(BlockMatcher allowed, BlockMatcher denied, List<Class<?>> allowedClasses,
                            List<Class<?>> deniedClasses) {
        boolean isAllowedClass(BlockEntity be) {
            return be != null && instanceOfAny(be, allowedClasses);
        }

        boolean isDeniedClass(BlockEntity be) {
            if (be == null) return false;
            if (instanceOfAny(be, deniedClasses)) return true;
            Object machine = metaMachine(be);
            return machine != null && instanceOfAny(machine, deniedClasses);
        }

        private static boolean instanceOfAny(Object o, List<Class<?>> classes) {
            for (Class<?> cls : classes) {
                if (cls.isInstance(o)) return true;
            }
            return false;
        }
    }

    /** Matches block ids against globs ("gtceu:*_crate") and tags ("#forge:chests"). */
    public static final class BlockMatcher {
        private final List<Pattern> patterns;
        private final List<TagKey<Block>> tags;

        private BlockMatcher(List<Pattern> patterns, List<TagKey<Block>> tags) {
            this.patterns = patterns;
            this.tags = tags;
        }

        public static BlockMatcher of(List<? extends String> entries) {
            List<Pattern> patterns = new ArrayList<>();
            List<TagKey<Block>> tags = new ArrayList<>();
            for (String raw : entries) {
                String e = raw.trim().toLowerCase(java.util.Locale.ROOT);
                if (e.isEmpty()) continue;
                if (e.startsWith("#")) {
                    ResourceLocation rl = ResourceLocation.tryParse(e.substring(1));
                    if (rl != null) tags.add(TagKey.create(Registries.BLOCK, rl));
                    else JabbaDolly.LOGGER.warn("[jabbadolly] invalid tag in config: {}", raw);
                    continue;
                }
                if (!e.contains(":")) e = "minecraft:" + e;
                String[] parts = e.split("\\*", -1);
                StringBuilder re = new StringBuilder();
                for (int i = 0; i < parts.length; i++) {
                    if (i > 0) re.append(".*");
                    re.append(Pattern.quote(parts[i]));
                }
                patterns.add(Pattern.compile(re.toString()));
            }
            return new BlockMatcher(patterns, tags);
        }

        public boolean matches(BlockState state) {
            for (TagKey<Block> tag : tags) {
                if (state.is(tag)) return true;
            }
            if (patterns.isEmpty()) return false;
            ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            String id = key.toString();
            for (Pattern p : patterns) {
                if (p.matcher(id).matches()) return true;
            }
            return false;
        }
    }
}
