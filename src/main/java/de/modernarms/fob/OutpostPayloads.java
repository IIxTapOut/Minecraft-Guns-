package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.map.Recon;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * The radio of an outpost: its menu (how the outpost stands, its garrison, the reconnaissance round it, what it sends
 * to the base - set here - and whether one comes back in here after dying), and coming back in.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class OutpostPayloads {
    private OutpostPayloads() {}

    /** Where a player chose to come back in after dying: the outpost's id (persistent player data). */
    public static final String RESPAWN_KEY = "modernarms_outpost_respawn";
    /** Player data that survives dying. */
    public static CompoundTag persisted(net.minecraft.world.entity.player.Player p) {
        CompoundTag d = p.getPersistentData();
        if (!d.contains(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, net.minecraft.nbt.Tag.TAG_COMPOUND))
            d.put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, new CompoundTag());
        return d.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
    }

    /** How close one has to stand to the radio to use its menu. */
    private static final double REACH = 8;

    /** Server to client: open (or refresh) the radio menu. */
    public record Open(BlockPos radio, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModernArms.id("outpost_radio"));
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Open::radio, ByteBufCodecs.COMPOUND_TAG, Open::data, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: an order at the radio ("focus:FUEL", "respawn", "refresh"). */
    public record Action(BlockPos radio, String action) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ModernArms.id("outpost_radio_action"));
        public static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Action::radio, ByteBufCodecs.STRING_UTF8, Action::action, Action::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What the menu shows. Public for the tests. */
    public static CompoundTag data(ServerPlayer p, Outposts.Outpost o) {
        ServerLevel level = p.serverLevel();
        CompoundTag t = new CompoundTag();
        t.putString("name", o.label());
        t.putString("state", o.state.name().toLowerCase(java.util.Locale.ROOT));
        t.putString("focus", o.focus.name());
        for (Outposts.Focus f : Outposts.Focus.values()) {
            t.putInt("fuel_" + f.name(), (int) Math.round(f.fuel));
            t.putInt("ammo_" + f.name(), (int) Math.round(f.ammo));
        }
        t.putBoolean("supplyOn", de.modernarms.Config.OUTPOST_SUPPLY.get());
        t.putBoolean("dieselOn", FobFuel.needed());
        t.putBoolean("ammoOn", FobAmmo.needed());
        t.putInt("next", (int) (Outposts.untilRun(level) / 20));
        t.putInt("runs", o.runs);
        t.putInt("fuelSent", (int) Math.round(o.fuelSent));
        t.putInt("ammoSent", (int) Math.round(o.ammoSent));
        boolean def = de.modernarms.Config.OUTPOST_DEFENSE.get();
        t.putBoolean("defense", def);
        t.putInt("guards", def ? OutpostGarrison.garrison(level, o).size() : 0);
        t.putInt("guardsAll", Outposts.GUARDS.length);
        t.putInt("posts", def ? OutpostGarrison.postsUp(level, o) : 0);
        t.putInt("postsAll", Outposts.MG.length);
        t.putInt("replace", o.guardsShort == 0 ? -1
                : (int) Math.max(0, (OutpostGarrison.GUARD_REPLACE - (level.getGameTime() - o.guardsShort)) / 20));
        t.putInt("range", (int) OutpostGarrison.RANGE);
        Recon.Area a = Recon.of(level, o);
        t.putBoolean("reconOn", de.modernarms.Config.RECON.get());
        t.putFloat("recon", a == null ? 0f : Recon.progress(level, a));
        t.putInt("reconRadius", Recon.OUTPOST_RADIUS);
        t.putBoolean("respawn", persisted(p).getInt(RESPAWN_KEY) == o.id);
        t.putBoolean("mayCommand", mayCommand(p, o));
        return t;
    }

    /** The radio right-clicked: its menu. */
    public static void open(ServerPlayer p, BlockPos radio) {
        Outposts.Outpost o = Outposts.at(p.serverLevel(), radio);
        if (o == null) {
            p.displayClientMessage(Component.translatable("message.modernarms.outpost.radio_alone").withStyle(ChatFormatting.GRAY), false);
            return;
        }
        de.modernarms.network.ModNetwork.sendTo(p, new Open(radio, data(p, o)));
    }

    public static void handle(ServerPlayer p, Action a) {
        ServerLevel level = p.serverLevel();
        if (p.position().distanceToSqr(Vec3.atCenterOf(a.radio())) > REACH * REACH) return;
        if (!level.getBlockState(a.radio()).is(de.modernarms.registry.ModBlocks.OUTPOST_RADIO.get())) return;
        Outposts.Outpost o = Outposts.at(level, a.radio());
        if (o == null) return;
        String act = a.action();
        if (act.startsWith("focus:") && !mayCommand(p, o)) {
            p.displayClientMessage(Component.translatable("message.modernarms.outpost.not_yours").withStyle(ChatFormatting.RED), true);
        } else if (act.startsWith("focus:")) {
            for (Outposts.Focus f : Outposts.Focus.values()) {
                if (!f.name().equals(act.substring(6)) || o.focus == f) continue;
                o.focus = f;
                Outposts.data(level).setDirty();
                level.playSound(null, a.radio(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5f, 1.2f);
                p.displayClientMessage(Component.translatable("message.modernarms.outpost.focus", o.name(),
                        Component.translatable("outpost.modernarms.focus." + f.name().toLowerCase(java.util.Locale.ROOT)),
                        Math.round(f.fuel), Math.round(f.ammo)).withStyle(ChatFormatting.GOLD), true);
            }
        } else if ("respawn".equals(act)) {
            boolean here = persisted(p).getInt(RESPAWN_KEY) == o.id;
            if (here) persisted(p).remove(RESPAWN_KEY);
            else persisted(p).putInt(RESPAWN_KEY, o.id);
            p.displayClientMessage(Component.translatable(here ? "message.modernarms.outpost.respawn_off" : "message.modernarms.outpost.respawn_on",
                    o.name()).withStyle(ChatFormatting.GOLD), true);
        }
        de.modernarms.network.ModNetwork.sendTo(p, new Open(a.radio(), data(p, o)));
    }

    /** Who may set what an outpost sends: whoever founded it, an operator, the owner of a single-player world. */
    public static boolean mayCommand(ServerPlayer p, Outposts.Outpost o) {
        return o.owner == null || o.owner.equals(p.getUUID()) || FobManager.maySet(p);
    }

    /** Where one comes back in at an outpost: inside the barracks door. */
    public static Vec3 spawnAt(Outposts.Outpost o) {
        int[] s = Outposts.SPAWN;
        return o.worldVec(s[0] + 0.5, s[1], s[2] + 0.5);
    }

    /** Coming back in after dying: at the outpost one chose at its radio, while it works. */
    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.isEndConquered() || !(e.getEntity() instanceof ServerPlayer sp)) return;
        int id = persisted(sp).getInt(RESPAWN_KEY);
        if (id == 0) return;
        ServerLevel ow = sp.server.overworld();
        Outposts.Outpost o = Outposts.byId(ow, id);
        if (o == null || !o.works()) {
            sp.displayClientMessage(Component.translatable("message.modernarms.outpost.respawn_gone").withStyle(ChatFormatting.RED), false);
            return;
        }
        Vec3 at = spawnAt(o);
        ow.getChunk(BlockPos.containing(at));
        sp.teleportTo(ow, at.x, at.y, at.z, o.yaw(1, 0), 0f);
        sp.displayClientMessage(Component.translatable("message.modernarms.outpost.respawned", o.name()).withStyle(ChatFormatting.GREEN), true);
    }
}
