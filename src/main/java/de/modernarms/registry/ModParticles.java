package de.modernarms.registry;

import de.modernarms.ModernArms;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Explosion and engine particles (drawn by the client, see de.modernarms.client.fx). */
public final class ModParticles {
    private ModParticles() {}

    public static final DeferredRegister<ParticleType<?>> REGISTER = DeferredRegister.create(Registries.PARTICLE_TYPE, ModernArms.MODID);

    /** Rolling fire of a detonation: white-hot, orange, dark red, soot. Glows. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FIREBALL = reg("fireball", true);
    /** Dark smoke that rises, spreads and hangs about. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SMOKE = reg("smoke", true);
    /** Earth thrown up and rolling out along the ground. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> DUST = reg("dust", true);
    /** Glowing fragments and embers, falling and bouncing. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SPARK = reg("spark", false);
    /** Hot, faint engine exhaust behind a jet. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> EXHAUST = reg("exhaust", false);
    /** Afterburner flame behind the nozzle. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> AFTERBURNER = reg("afterburner", false);

    /** Condensation trail behind a jet flying high: hangs in the sky and slowly spreads out. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CONTRAIL = reg("contrail", true);
    /** Wisp of vapour pulled off a wingtip in a hard turn. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> VAPOUR = reg("vapour", false);

    /** Thick, pale smoke of a smoke screen or smoke grenade: big, slow, opaque enough to hide behind. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SCREEN_SMOKE = reg("screen_smoke", true);

    private static DeferredHolder<ParticleType<?>, SimpleParticleType> reg(String id, boolean always) {
        return REGISTER.register(id, () -> new SimpleParticleType(always));
    }
}
