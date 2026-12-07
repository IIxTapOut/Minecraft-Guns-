package de.modernarms.mixin;

import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Leaves out mixins that other mods make unnecessary or impossible. Sodium and Embeddium replace
 * {@code LevelRenderer.setupRender} outright (nothing may be injected into it), and centre their block sections on the
 * camera anyway - which is all {@link LevelRendererMixin} does for the drone.
 */
public class ModernArmsMixinPlugin implements IMixinConfigPlugin {
    /** Mod ids of renderers that take over {@code LevelRenderer.setupRender}. */
    private static final String[] RENDERERS = {"sodium", "embeddium", "rubidium"};

    static boolean loaded(String modId) {
        LoadingModList mods = LoadingModList.get();
        return mods != null && mods.getModFileById(modId) != null;
    }

    static boolean sodiumLike() {
        for (String id : RENDERERS) if (loaded(id)) return true;
        return false;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".LevelRendererMixin")) return !sodiumLike();
        return true;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
