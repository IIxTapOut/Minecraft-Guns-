package de.modernarms.gun;

import de.modernarms.Config;
import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.entity.BulletDamageSource;
import de.modernarms.entity.BulletEntity;
import de.modernarms.item.AmmoItem;
import de.modernarms.item.AttachmentItem;
import de.modernarms.network.GunActionPayload;
import de.modernarms.network.RecoilPayload;
import de.modernarms.network.ReloadStatePayload;
import de.modernarms.registry.ModItems;
import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Authoritative server-side weapon logic: fire rate, fire modes, ammo,
 * reloading, spread and recoil. The client only sends its inputs.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class GunServerHandler {
    private static final Map<UUID, ShooterState> STATES = new HashMap<>();

    private GunServerHandler() {}

    static final class ShooterState {
        boolean trigger;
        boolean aiming;
        boolean pendingPress;
        boolean dryClicked;
        int burstLeft;
        float cooldown;
        int aimTicks;
        int reloadLeft;
        int reloadTotal;
        boolean reloadEmpty;
        boolean reloadStarted;
        int cycleIn = -1;
        SoundEvent cycleSound;
        boolean cycleEject;
        int lastSlot = -1;
        Item lastItem;
        Vec3 lastPos;

        boolean reloading() {
            return reloadLeft > 0;
        }

        /** Quick attachment menu: ticks of hand work left, and what is being fitted or taken off. */
        int attachLeft;
        AttachmentType attachType;
        boolean attachInstall;
        boolean attaching() {
            return attachLeft > 0;
        }
    }

    private static ShooterState state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), u -> new ShooterState());
    }

    // ------------------------------------------------------------------ input

    public static void handleAction(ServerPlayer sp, GunActionPayload.Action action, boolean value) {
        ShooterState s = state(sp);
        ItemStack stack = sp.getMainHandItem();
        GunStats st = GunHelper.stats(stack);
        // the driver's hands are on the wheel (passengers may shoot)
        if (value && sp.getVehicle() instanceof de.modernarms.vehicle.VehicleEntity v && v.getControllingPassenger() == sp) return;
        switch (action) {
            case TRIGGER -> {
                s.trigger = value;
                if (value) {
                    s.pendingPress = true;
                } else {
                    s.dryClicked = false;
                }
            }
            case AIM -> s.aiming = value;
            case RELOAD -> {
                if (st != null) startReload(sp, s, stack, st);
            }
            case FIRE_MODE -> {
                if (st != null && st.fireModes().size() > 1) {
                    GunData d = GunHelper.data(stack);
                    int idx = st.fireModes().indexOf(d.fireMode());
                    FireMode next = st.fireModes().get((idx + 1) % st.fireModes().size());
                    GunHelper.setData(stack, d.withFireMode(next));
                    s.burstLeft = 0;
                    sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), ModSounds.FIRE_MODE.get(), SoundSource.PLAYERS, 0.6f, 1f);
                    sp.displayClientMessage(Component.translatable("message.modernarms.fire_mode",
                            Component.translatable("firemode.modernarms." + next.id()).withStyle(ChatFormatting.YELLOW)), true);
                }
            }
            case FLASHLIGHT -> {
                if (st != null && GunHelper.data(stack).has(AttachmentType.FLASHLIGHT)) FlashlightHandler.toggle(sp);
            }
            case AMMO_TYPE -> {
                if (st != null) cycleAmmoKind(sp, s, stack, st);
            }
            case STRIP_ATTACHMENTS -> {
                if (st != null) stripAttachments(sp, s, stack, st);
            }
        }
    }

    // ------------------------------------------------------------------ tick

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        ShooterState s = state(sp);
        ItemStack stack = sp.getMainHandItem();
        GunStats st = GunHelper.stats(stack);
        int slot = sp.getInventory().selected;
        FlashlightHandler.tick(sp, stack);

        Vec3 pos = sp.position();
        boolean moving = s.lastPos != null && pos.subtract(s.lastPos).horizontalDistanceSqr() > 0.0009;
        s.lastPos = pos;

        if (st == null || sp.isSpectator()) {
            if (s.reloading()) cancelReload(sp, s);
            if (s.attaching()) cancelAttach(sp, s);
            s.pendingPress = false;
            s.burstLeft = 0;
            s.aimTicks = 0;
            s.cooldown = 0;
            s.cycleIn = -1;
            s.lastItem = null;
            return;
        }
        if (slot != s.lastSlot || stack.getItem() != s.lastItem) {
            // swapped weapon: cancel reload, short draw time
            if (s.reloading()) cancelReload(sp, s);
            if (s.attaching()) cancelAttach(sp, s);
            s.cooldown = Math.max(s.cooldown, st.gunClass() == GunClass.PISTOL ? 4 : 8);
            s.aimTicks = 0;
            s.burstLeft = 0;
            s.pendingPress = false;
            s.cycleIn = -1;
            s.lastSlot = slot;
            s.lastItem = stack.getItem();
        }

        GunData d = GunHelper.data(stack);
        int aimMax = GunHelper.aimTicks(st, d);
        if (s.aiming && !s.reloading() && !sp.isSprinting()) s.aimTicks = Math.min(aimMax, s.aimTicks + 1);
        else s.aimTicks = Math.max(0, s.aimTicks - 2);

        s.cooldown -= 1f;
        if (s.cycleIn >= 0 && --s.cycleIn < 0 && s.cycleSound != null) {
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), s.cycleSound, SoundSource.PLAYERS, 0.8f, 1f);
            if (s.cycleEject && !s.reloading()) {
                Vec3 look = sp.getLookAngle();
                ejectCasing(sp.serverLevel(), sp, st, sp.getEyePosition(), look, look.cross(new Vec3(0, 1, 0)).normalize());
            }
        }

        if (s.attaching()) {
            // hands busy on the gun: no shooting until the attachment is on (or off)
            s.pendingPress = false;
            s.burstLeft = 0;
            if (--s.attachLeft == 0) finishAttach(sp, s, stack, st);
            if (s.cooldown < 0) s.cooldown = 0;
            return;
        }
        if (s.reloading()) {
            if (s.pendingPress && st.singleShellReload() && d.ammo() > 0) {
                cancelReload(sp, s); // shotgun: shooting interrupts shell-by-shell loading
            } else {
                s.pendingPress = false;
                tickReload(sp, s, stack, st);
                if (s.cooldown < 0) s.cooldown = 0;
                return;
            }
        }

        FireMode mode = st.fireModes().contains(d.fireMode()) ? d.fireMode() : st.fireModes().getFirst();
        if (mode == FireMode.BURST && s.pendingPress && s.cooldown <= 0 && s.burstLeft == 0) {
            s.burstLeft = 3;
            s.pendingPress = false;
        }
        boolean wants = switch (mode) {
            case AUTO -> s.trigger;
            case SEMI -> s.pendingPress;
            case BURST -> s.burstLeft > 0;
        };
        boolean fired = false;
        int guard = 0;
        while (wants && s.cooldown <= 0 && guard++ < 4) {
            d = GunHelper.data(stack);
            if (d.ammo() <= 0) {
                if (!s.dryClicked) {
                    sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), ModSounds.DRY_FIRE.get(), SoundSource.PLAYERS, 0.8f, 1f);
                    s.dryClicked = true;
                    startReload(sp, s, stack, st);
                }
                s.burstLeft = 0;
                s.pendingPress = false;
                break;
            }
            fire(sp, s, stack, st, d, moving);
            fired = true;
            s.cooldown += st.ticksPerShot();
            switch (mode) {
                case SEMI -> {
                    s.pendingPress = false;
                    wants = false;
                }
                case BURST -> {
                    s.burstLeft--;
                    wants = s.burstLeft > 0;
                }
                case AUTO -> wants = s.trigger;
            }
        }
        if (!fired && s.cooldown < 0) s.cooldown = 0;
    }

    // ------------------------------------------------------------------ firing

    private static void fire(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st, GunData d, boolean moving) {
        if (st.gunClass() == GunClass.LAUNCHER) {
            fireLauncher(sp, s, stack, st, d, moving);
            return;
        }
        ServerLevel level = sp.serverLevel();
        RandomSource rnd = sp.getRandom();
        int aimMax = GunHelper.aimTicks(st, d);
        float aim = aimMax <= 0 ? 1f : (float) s.aimTicks / aimMax;
        float spread = GunHelper.spread(st, d, aim, moving, sp.isSprinting(), !sp.onGround(), sp.isCrouching())
                * de.modernarms.infantry.Infantry.spreadFactor(sp, st.gunClass() == GunClass.LMG);
        boolean suppressed = GunHelper.suppressed(st, d);

        Vec3 eye = de.modernarms.infantry.Infantry.eye(sp);
        Vec3 look = sp.getLookAngle();
        AmmoKind kind = d.ammoKind();
        boolean slug = kind == AmmoKind.SLUG;
        int pellets = slug ? 1 : st.pellets();
        float damage = GunHelper.damage(st, d) * kind.damageMult() * (slug ? st.pellets() * 0.75f : 1f);
        float armorPen = Math.min(0.95f, st.armorPenetration() + kind.armorPenBonus());
        float range = slug ? 45f : st.effectiveRange();
        if (slug) spread *= 0.3f;
        float velocity = st.muzzleVelocity() * (suppressed ? 0.97f : 1f) * (slug ? 1.1f : 1f);
        for (int i = 0; i < pellets; i++) {
            Vec3 dir = applySpread(look, spread, rnd);
            BulletEntity bullet = new BulletEntity(level, sp, damage, armorPen, st.headshotMultiplier(),
                    range, st.knockback() * (slug ? 2.5f : 1f));
            bullet.setDiameter(slug ? 18.5f : st.caliber().diameterMm());
            bullet.setKind(kind);
            float v = pellets > 1 ? velocity * (0.95f + rnd.nextFloat() * 0.1f) : velocity;
            bullet.launch(eye, dir, v);
            level.addFreshEntity(bullet);
        }
        GunHelper.setData(stack, d.withAmmo(d.ammo() - 1));

        // sound
        SoundEvent sound;
        float volume;
        if (suppressed) {
            boolean small = st.gunClass() == GunClass.PISTOL || st.gunClass() == GunClass.SMG;
            sound = small ? ModSounds.SUPPRESSED_PISTOL.get() : ModSounds.SUPPRESSED_RIFLE.get();
            volume = 1.0f;
        } else {
            sound = ModSounds.shot(st);
            volume = st.soundVolume();
        }
        playShotSound(level, sp, st, sound, volume, suppressed, 0.96f + rnd.nextFloat() * 0.08f);

        // muzzle flash & smoke
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 muzzle = eye.add(look.scale(1.1)).add(right.scale(0.25)).add(0, -0.15, 0);
        if (!suppressed) {
            // muzzle flash is shown to everyone else; the shooter sees the recoil kick instead of particles in the face
            for (ServerPlayer other : level.players()) {
                if (other == sp || other.distanceToSqr(muzzle) > 64 * 64) continue;
                level.sendParticles(other, ParticleTypes.FLAME, true, muzzle.x, muzzle.y, muzzle.z, 2, 0.02, 0.02, 0.02, 0.005);
                level.sendParticles(other, ParticleTypes.SMOKE, true, muzzle.x, muzzle.y, muzzle.z, 3, 0.04, 0.04, 0.04, 0.01);
            }
            // loud shots are heard by sculk and wardens - suppressed shots are not
            sp.gameEvent(GameEvent.PROJECTILE_SHOOT);
        } else {
            level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 1, 0.01, 0.01, 0.01, 0.005);
        }

        // spent casing flies out of the ejection port (pump/bolt guns eject when cycling)
        if (!st.boltAction() && !st.pumpAction()) {
            ejectCasing(level, sp, st, eye, look, right);
        }

        // recoil
        boolean flat = de.modernarms.infantry.Infantry.prone(sp);
        float recoilMult = GunHelper.recoilMultiplier(d, GunHelper.braced(d, (sp.isCrouching() || flat) && sp.onGround(), moving));
        recoilMult *= de.modernarms.infantry.Infantry.recoilFactor(sp);
        if (sp.isCrouching()) recoilMult *= 0.8f;
        recoilMult *= 1f - 0.2f * aim;
        float pitch = st.recoilVertical() * recoilMult * (0.85f + rnd.nextFloat() * 0.3f);
        float yaw = st.recoilHorizontal() * recoilMult * (rnd.nextFloat() * 2f - 1f);
        de.modernarms.network.ModNetwork.sendTo(sp, new RecoilPayload(pitch, yaw));

        // manual actions
        if (st.boltAction() || st.pumpAction()) {
            s.cycleSound = st.boltAction() ? ModSounds.BOLT.get() : ModSounds.PUMP.get();
            s.cycleIn = st.boltAction() ? 9 : 7;
            s.cycleEject = true;
        }
        sp.setSprinting(false);
    }

    /**
     * Rocket and grenade launchers: an explosive projectile instead of a bullet. Rocket launchers throw a backblast
     * out of the rear of the tube that hurts whoever stands behind - or the shooter, with a wall right behind him.
     */
    private static void fireLauncher(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st, GunData d, boolean moving) {
        ServerLevel level = sp.serverLevel();
        RandomSource rnd = sp.getRandom();
        int aimMax = GunHelper.aimTicks(st, d);
        float aim = aimMax <= 0 ? 1f : (float) s.aimTicks / aimMax;
        float spread = GunHelper.spread(st, d, aim, moving, sp.isSprinting(), !sp.onGround(), sp.isCrouching())
                * de.modernarms.infantry.Infantry.spreadFactor(sp, st.gunClass() == GunClass.LMG);
        Vec3 eye = de.modernarms.infantry.Infantry.eye(sp);
        Vec3 look = sp.getLookAngle();
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        de.modernarms.vehicle.ShellEntity.Kind kind = switch (st.caliber()) {
            case PG7 -> de.modernarms.vehicle.ShellEntity.Kind.RPG;
            case R66 -> de.modernarms.vehicle.ShellEntity.Kind.LAW;
            case PZF3 -> de.modernarms.vehicle.ShellEntity.Kind.PZF3;
            default -> de.modernarms.vehicle.ShellEntity.Kind.HE_40MM;
        };
        Vec3 dir = applySpread(look, spread, rnd);
        // m/s -> blocks per tick
        Vec3 from = eye.add(look.scale(0.9)).add(right.scale(0.12));
        var shell = new de.modernarms.vehicle.ShellEntity(level, sp, kind, from, dir.scale(st.muzzleVelocity() / 20.0));
        level.addFreshEntity(shell);
        GunHelper.setData(stack, d.withAmmo(d.ammo() - 1));
        playShotSound(level, sp, st, ModSounds.shot(st), st.soundVolume(), false, 0.96f + rnd.nextFloat() * 0.08f);
        sp.gameEvent(GameEvent.PROJECTILE_SHOOT);
        Vec3 muzzle = eye.add(look.scale(1.2)).add(right.scale(0.12));
        level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 4, 0.05, 0.05, 0.05, 0.02);
        level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 6, 0.08, 0.08, 0.08, 0.02);
        if (kind != de.modernarms.vehicle.ShellEntity.Kind.HE_40MM) backblast(level, sp, eye.add(right.scale(0.12)), look);
        float pitch = st.recoilVertical() * (sp.isCrouching() ? 0.8f : 1f) * de.modernarms.infantry.Infantry.recoilFactor(sp)
                * (0.85f + rnd.nextFloat() * 0.3f);
        float yaw = st.recoilHorizontal() * (rnd.nextFloat() * 2f - 1f);
        de.modernarms.network.ModNetwork.sendTo(sp, new RecoilPayload(pitch, yaw));
        sp.setSprinting(false);
        if (st.disposable()) {
            // the empty tube is thrown away
            level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_IRON.value(),
                    SoundSource.PLAYERS, 0.8f, 0.7f);
            if (!sp.getAbilities().instabuild) stack.shrink(1);
            else GunHelper.setData(stack, d); // creative: keep the loaded tube
        }
    }

    /** Hot gas and debris out of the back of the tube, up to ~6 blocks in a cone. */
    private static void backblast(ServerLevel level, ServerPlayer sp, Vec3 tube, Vec3 look) {
        Vec3 back = look.scale(-1);
        for (int i = 0; i < 14; i++) {
            Vec3 v = back.scale(0.35 + level.random.nextDouble() * 0.4).add(level.random.nextGaussian() * 0.08,
                    level.random.nextGaussian() * 0.08, level.random.nextGaussian() * 0.08);
            level.sendParticles(ParticleTypes.CLOUD, tube.x - look.x * 0.6, tube.y - look.y * 0.6, tube.z - look.z * 0.6, 0, v.x, v.y, v.z, 1);
        }
        level.sendParticles(ParticleTypes.FLAME, tube.x - look.x * 0.7, tube.y - look.y * 0.7, tube.z - look.z * 0.7, 6, 0.1, 0.1, 0.1, 0.05);
        var src = new net.minecraft.world.damagesource.DamageSource(level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                .getHolderOrThrow(de.modernarms.entity.ModDamageTypes.BACKBLAST), sp, sp);
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, sp.getBoundingBox().inflate(7))) {
            if (e == sp || !e.isAlive()) continue;
            Vec3 to = e.getBoundingBox().getCenter().subtract(tube);
            double dist = to.length();
            if (dist > 6.5 || to.normalize().dot(back) < 0.75) continue;
            e.hurt(src, (float) (10.0 * (1.0 - dist / 6.5)) + 1f);
            e.push(back.x * 0.6, 0.2, back.z * 0.6);
        }
        // a wall right behind the tube throws the blast back at the shooter
        var hit = level.clip(new net.minecraft.world.level.ClipContext(tube, tube.add(back.scale(1.6)),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, sp));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            // (no attacker: hurting yourself must not count as PvP)
            sp.hurt(new net.minecraft.world.damagesource.DamageSource(src.typeHolder()), 6f);
            sp.displayClientMessage(Component.translatable("message.modernarms.backblast").withStyle(ChatFormatting.RED), true);
        }
    }

    /**
     * Close sound for everyone near the shooter, plus a muffled, echoing distant variant for players further
     * away (a rifle is heard far beyond the 16 * volume blocks the close sound reaches).
     */
    public static void playShotSound(ServerLevel level, net.minecraft.world.entity.LivingEntity sp, GunStats st, SoundEvent close, float volume,
                                      boolean suppressed, float pitch) {
        double closeRange = 16.0 * Math.max(1.0f, volume);
        level.playSound(null, sp.getX(), sp.getEyeY(), sp.getZ(), close, sp instanceof ServerPlayer ? SoundSource.PLAYERS : SoundSource.HOSTILE, volume, pitch);
        NoiseHandler.gunshot(level, sp, st, suppressed);
        if (suppressed) return;
        SoundEvent far = switch (st.gunClass()) {
            case PISTOL, SMG -> ModSounds.DISTANT_PISTOL.get();
            case SNIPER, LMG -> st.caliber() == Caliber.C50BMG || st.gunClass() == GunClass.LMG
                    ? ModSounds.DISTANT_HEAVY.get() : ModSounds.DISTANT_RIFLE.get();
            default -> ModSounds.DISTANT_RIFLE.get();
        };
        double farRange = switch (st.gunClass()) {
            case PISTOL, SMG -> 140;
            case SHOTGUN -> 160;
            default -> st.caliber() == Caliber.C50BMG ? 320 : 240;
        };
        var holder = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(far);
        for (ServerPlayer other : level.players()) {
            double d = other.distanceTo(sp);
            if (other == sp || d < closeRange * 0.75 || d > farRange) continue;
            // place the sound 12 blocks from the listener in the shooter's direction, scale volume by distance
            Vec3 dir = sp.getEyePosition().subtract(other.getEyePosition()).normalize();
            Vec3 at = other.getEyePosition().add(dir.scale(Math.min(12.0, d)));
            float vol = (float) Math.max(0.08, 1.0 - d / farRange);
            other.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(holder,
                    SoundSource.PLAYERS, at.x, at.y, at.z, vol, pitch * 0.97f, level.random.nextLong()));
        }
    }

    private static void ejectCasing(ServerLevel level, ServerPlayer sp, GunStats st, Vec3 eye, Vec3 look, Vec3 right) {
        if (st.caliber().explosive()) return;
        ItemStack casing = new ItemStack(ModItems.AMMO.get(st.caliber()).get());
        Vec3 port = eye.add(look.scale(0.5)).add(right.scale(0.3)).add(0, -0.2, 0);
        Vec3 v = right.scale(0.25).add(0, 0.18, 0).add(look.scale(-0.05));
        var particle = new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, casing);
        // only for onlookers: in first person the casing would spawn right in front of the camera
        for (ServerPlayer other : level.players()) {
            if (other == sp) continue;
            level.sendParticles(other, particle, false, port.x, port.y, port.z, 0, v.x, v.y, v.z, 1.0);
        }
        // and the real thing lands on the ground to be picked up for the reloading press
        de.modernarms.reload.Reloading.eject(level, sp, st.caliber(), port, v.scale(0.6), 0.75f);
    }

    public static Vec3 applySpread(Vec3 dir, float spreadDeg, RandomSource rnd) {
        if (spreadDeg <= 0) return dir;
        double r = Math.toRadians(spreadDeg * 0.5) * Math.sqrt(rnd.nextDouble());
        double theta = rnd.nextDouble() * Math.PI * 2;
        Vec3 up0 = Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = dir.cross(up0).normalize();
        Vec3 up = right.cross(dir).normalize();
        Vec3 off = right.scale(Math.cos(theta)).add(up.scale(Math.sin(theta)));
        return dir.scale(Math.cos(r)).add(off.scale(Math.sin(r))).normalize();
    }

    // ------------------------------------------------------------------ reload

    public static boolean infiniteAmmo(ServerPlayer sp) {
        return Config.INFINITE_AMMO.get() || sp.getAbilities().instabuild && Config.CREATIVE_INFINITE_AMMO.get();
    }

    private static int countAmmo(ServerPlayer sp, Caliber cal, AmmoKind kind) {
        int n = 0;
        Inventory inv = sp.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack is = inv.getItem(i);
            if (is.getItem() instanceof AmmoItem a && a.caliber() == cal && a.kind() == kind) n += is.getCount();
        }
        return n;
    }

    private static int consumeAmmo(ServerPlayer sp, Caliber cal, AmmoKind kind, int wanted) {
        if (infiniteAmmo(sp)) return wanted;
        int taken = 0;
        Inventory inv = sp.getInventory();
        for (int i = 0; i < inv.getContainerSize() && taken < wanted; i++) {
            ItemStack is = inv.getItem(i);
            if (is.getItem() instanceof AmmoItem a && a.caliber() == cal && a.kind() == kind) {
                int t = Math.min(wanted - taken, is.getCount());
                is.shrink(t);
                taken += t;
            }
        }
        return taken;
    }

    private static void startReload(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st) {
        if (s.reloading() || st.disposable()) return;
        GunData d = GunHelper.data(stack);
        int cap = GunHelper.capacity(st, d);
        if (d.ammo() >= cap) return;
        if (!infiniteAmmo(sp) && countAmmo(sp, st.caliber(), d.ammoKind()) <= 0) {
            // empty magazine and none of the chosen type left: fall back to whatever variant the player carries
            AmmoKind other = d.ammo() == 0 ? firstAvailableKind(sp, st.caliber(), d.ammoKind()) : null;
            if (other == null) {
                sp.displayClientMessage(Component.translatable("message.modernarms.no_ammo",
                        Component.translatable("item.modernarms." + d.ammoKind().itemId(st.caliber()))).withStyle(ChatFormatting.RED), true);
                return;
            }
            d = d.withAmmoKind(other);
            GunHelper.setData(stack, d);
            announceKind(sp, st, other);
        }
        s.reloadEmpty = d.ammo() == 0;
        s.reloadStarted = true;
        s.burstLeft = 0;
        s.aimTicks = 0;
        if (st.singleShellReload()) {
            s.reloadTotal = st.reloadTicks() + 6;
        } else {
            s.reloadTotal = GunHelper.reloadTicks(st, d, s.reloadEmpty);
            SoundEvent out = st.breakAction() ? ModSounds.BREAK_OPEN.get()
                    : st.gunClass() == GunClass.LMG ? ModSounds.BELT.get() : ModSounds.MAG_OUT.get();
            play(sp, out);
            if (st.breakAction()) {
                // the extractors throw the fired hulls out as the barrels drop
                Vec3 look = sp.getLookAngle();
                Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
                for (int i = d.ammo(); i < st.magazine(); i++) ejectCasing(sp.serverLevel(), sp, st, sp.getEyePosition(), look, right);
            }
        }
        s.reloadTotal = pouched(sp, s.reloadTotal);
        s.reloadLeft = s.reloadTotal;
        de.modernarms.network.ModNetwork.sendTo(sp, new ReloadStatePayload(s.reloadTotal));
    }

    /** Magazine pouches on the plate carrier: the next magazine (or shell) is at hand. */
    public static int pouched(ServerPlayer sp, int ticks) {
        return de.modernarms.gear.Gear.pouches(sp) ? Math.max(1, Math.round(ticks * de.modernarms.gear.Gear.POUCH_RELOAD)) : ticks;
    }

    private static void tickReload(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st) {
        s.reloadLeft--;
        GunData d = GunHelper.data(stack);
        int cap = GunHelper.capacity(st, d);
        if (!st.singleShellReload()) {
            int elapsed = s.reloadTotal - s.reloadLeft;
            int magInAt = Math.round((s.reloadTotal - (s.reloadEmpty ? st.emptyReloadExtraTicks() : 0)) * 0.6f);
            if (elapsed == magInAt) play(sp, st.breakAction() ? ModSounds.SHELL_INSERT.get()
                    : st.gunClass() == GunClass.LMG ? ModSounds.BELT.get() : ModSounds.MAG_IN.get());
            if (st.breakAction() && s.reloadLeft == 4) play(sp, ModSounds.BREAK_CLOSE.get());
            else if (s.reloadEmpty && s.reloadLeft == 4) play(sp, st.boltAction() ? ModSounds.BOLT.get()
                    : st.gunClass() == GunClass.PISTOL ? ModSounds.SLIDE_RELEASE.get() : ModSounds.CHARGE.get());
            if (s.reloadLeft <= 0) {
                int taken = consumeAmmo(sp, st.caliber(), d.ammoKind(), cap - d.ammo());
                GunHelper.setData(stack, d.withAmmo(d.ammo() + taken));
                finishReload(sp, s);
            }
        } else if (s.reloadLeft <= 0) {
            int taken = consumeAmmo(sp, st.caliber(), d.ammoKind(), 1);
            if (taken > 0) {
                d = d.withAmmo(d.ammo() + 1);
                GunHelper.setData(stack, d);
                play(sp, ModSounds.SHELL_INSERT.get());
            }
            if (taken > 0 && d.ammo() < cap && (infiniteAmmo(sp) || countAmmo(sp, st.caliber(), d.ammoKind()) > 0)) {
                s.reloadTotal = pouched(sp, st.reloadTicks());
                s.reloadLeft = s.reloadTotal;
                de.modernarms.network.ModNetwork.sendTo(sp, new ReloadStatePayload(s.reloadTotal));
            } else {
                if (s.reloadEmpty && st.pumpAction()) {
                    s.cycleSound = ModSounds.PUMP.get();
                    s.cycleIn = 2;
                    s.cycleEject = false;
                    s.cooldown = Math.max(s.cooldown, 6);
                }
                finishReload(sp, s);
            }
        }
    }

    private static AmmoKind firstAvailableKind(ServerPlayer sp, Caliber cal, AmmoKind except) {
        for (AmmoKind k : AmmoKind.values()) {
            if (k != except && k.availableFor(cal) && countAmmo(sp, cal, k) > 0) return k;
        }
        return null;
    }

    private static void announceKind(ServerPlayer sp, GunStats st, AmmoKind k) {
        sp.displayClientMessage(Component.translatable("message.modernarms.ammo_kind",
                Component.translatable("item.modernarms." + k.itemId(st.caliber())).withStyle(ChatFormatting.YELLOW)), true);
    }

    /**
     * Switches to the next ammo variant the player carries: the rounds of the old type go back into the
     * inventory and the gun is reloaded with the new type.
     */
    private static void cycleAmmoKind(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st) {
        if (s.reloading()) return;
        GunData d = GunHelper.data(stack);
        AmmoKind[] all = AmmoKind.values();
        AmmoKind next = null;
        for (int i = 1; i <= all.length; i++) {
            AmmoKind k = all[(d.ammoKind().ordinal() + i) % all.length];
            if (k != d.ammoKind() && k.availableFor(st.caliber()) && (infiniteAmmo(sp) || countAmmo(sp, st.caliber(), k) > 0)) {
                next = k;
                break;
            }
        }
        if (next == null) {
            sp.displayClientMessage(Component.translatable("message.modernarms.no_other_ammo").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (d.ammo() > 0 && !infiniteAmmo(sp)) {
            ItemStack back = new ItemStack(ModItems.ammo(st.caliber(), d.ammoKind()), d.ammo());
            if (!sp.getInventory().add(back)) sp.drop(back, false);
        }
        GunHelper.setData(stack, d.withAmmo(0).withAmmoKind(next));
        announceKind(sp, st, next);
        startReload(sp, s, stack, st);
    }

    private static void finishReload(ServerPlayer sp, ShooterState s) {
        s.reloadLeft = 0;
        s.reloadStarted = false;
        s.dryClicked = false;
        de.modernarms.network.ModNetwork.sendTo(sp, new ReloadStatePayload(0));
    }

    private static void cancelReload(ServerPlayer sp, ShooterState s) {
        s.reloadLeft = 0;
        s.reloadStarted = false;
        de.modernarms.network.ModNetwork.sendTo(sp, new ReloadStatePayload(0));
    }

    private static void play(ServerPlayer sp, SoundEvent sound) {
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), sound, SoundSource.PLAYERS, 0.8f,
                0.95f + sp.getRandom().nextFloat() * 0.1f);
    }

    // ------------------------------------------------------------------ attachments

    // ------------------------------------------------------------------ quick attachment menu

    /** Ticks it takes to fit an attachment by hand, and to take one off. */
    public static final int ATTACH_TICKS = 26, DETACH_TICKS = 18;

    /** True while the hands are fitting or taking off an attachment (for the tests). */
    public static boolean attaching(ServerPlayer sp) {
        return state(sp).attaching();
    }

    /**
     * Fit an attachment from the inventory to the gun in hand (whatever is in that slot comes off into the inventory),
     * or take one off. Takes a moment of hand work, during which the gun cannot fire; "*" takes all of them off at once.
     */
    public static void attachOrder(ServerPlayer sp, String id, boolean install) {
        ShooterState s = state(sp);
        ItemStack stack = sp.getMainHandItem();
        GunStats st = GunHelper.stats(stack);
        if (st == null || s.attaching() || sp.isSpectator()) return;
        if (sp.getVehicle() instanceof de.modernarms.vehicle.VehicleEntity v && v.getControllingPassenger() == sp) return;
        if ("*".equals(id)) {
            stripAttachments(sp, s, stack, st);
            return;
        }
        AttachmentType t = null;
        for (AttachmentType a : AttachmentType.values()) if (a.id().equals(id)) t = a;
        if (t == null || !t.fits(st)) return;
        GunData d = GunHelper.data(stack);
        if (install ? d.has(t) || !carries(sp, t) : !d.has(t)) return;
        if (s.reloading()) cancelReload(sp, s);
        s.attachLeft = install ? ATTACH_TICKS : DETACH_TICKS;
        s.attachType = t;
        s.attachInstall = install;
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), ModSounds.ATTACH.get(), SoundSource.PLAYERS, 0.35f, 0.7f);
        de.modernarms.network.ModNetwork.sendTo(sp, new de.modernarms.network.AttachPayloads.Work(s.attachLeft, t.id(), install));
    }

    private static boolean carries(ServerPlayer sp, AttachmentType t) {
        if (sp.getAbilities().instabuild) return true;
        for (ItemStack it : sp.getInventory().items) if (it.getItem() instanceof AttachmentItem a && a.type() == t) return true;
        return false;
    }

    private static void cancelAttach(ServerPlayer sp, ShooterState s) {
        s.attachLeft = 0;
        s.attachType = null;
        de.modernarms.network.ModNetwork.sendTo(sp, new de.modernarms.network.AttachPayloads.Work(0, "", false));
    }

    private static void finishAttach(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st) {
        AttachmentType t = s.attachType;
        s.attachType = null;
        if (t == null) return;
        GunData d = GunHelper.data(stack);
        GunData nd;
        if (s.attachInstall) {
            if (d.has(t) || !carries(sp, t)) return;
            if (!sp.getAbilities().instabuild) {
                for (ItemStack it : sp.getInventory().items) {
                    if (it.getItem() instanceof AttachmentItem a && a.type() == t) {
                        it.shrink(1);
                        break;
                    }
                }
            }
            AttachmentType old = d.inSlot(t.slot());
            if (old != null) give(sp, new ItemStack(ModItems.ATTACHMENTS.get(old).get()));
            nd = d.withAttachment(t);
        } else {
            if (!d.has(t)) return;
            nd = d.withoutAttachments();
            for (AttachmentType a : d.attachments()) if (a != t) nd = nd.withAttachment(a);
            give(sp, new ItemStack(ModItems.ATTACHMENTS.get(t).get()));
        }
        int cap = GunHelper.capacity(st, nd);
        if (nd.ammo() > cap) {
            int excess = nd.ammo() - cap;
            nd = nd.withAmmo(cap);
            if (!infiniteAmmo(sp)) give(sp, new ItemStack(ModItems.ammo(st.caliber(), d.ammoKind()), excess));
        }
        GunHelper.setData(stack, nd);
        play(sp, ModSounds.ATTACH.get());
    }

    private static void give(ServerPlayer sp, ItemStack st) {
        if (!sp.getInventory().add(st)) sp.drop(st, false);
    }

    private static void stripAttachments(ServerPlayer sp, ShooterState s, ItemStack stack, GunStats st) {
        GunData d = GunHelper.data(stack);
        if (d.attachments().isEmpty()) return;
        if (s.reloading()) cancelReload(sp, s);
        for (AttachmentType t : d.attachments()) {
            ItemStack give = new ItemStack(ModItems.ATTACHMENTS.get(t).get());
            if (!sp.getInventory().add(give)) sp.drop(give, false);
        }
        GunData nd = d.withoutAttachments();
        int cap = GunHelper.capacity(st, nd);
        if (nd.ammo() > cap) {
            int excess = nd.ammo() - cap;
            nd = nd.withAmmo(cap);
            if (!infiniteAmmo(sp)) {
                ItemStack rounds = new ItemStack(ModItems.ammo(st.caliber(), d.ammoKind()), excess);
                if (!sp.getInventory().add(rounds)) sp.drop(rounds, false);
            }
        }
        GunHelper.setData(stack, nd);
        play(sp, ModSounds.ATTACH.get());
    }

    // ------------------------------------------------------------------ misc events

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource() instanceof BulletDamageSource bullet && bullet.armorPenetration() > 0) {
            float pen = Mth.clamp(bullet.armorPenetration(), 0f, 1f);
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> reduction * (1f - pen));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }
}
