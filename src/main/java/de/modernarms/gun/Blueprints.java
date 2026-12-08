package de.modernarms.gun;

import com.mojang.serialization.Codec;
import de.modernarms.ModernArms;
import de.modernarms.item.BlueprintItem;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a player has learned: a blueprint, once it has been in the player's bag (or read with a right-click), stays
 * unlocked for good - through death and logging out - and the guns and vehicles it covers can be built without it.
 * The blueprint item itself is kept, so it can be handed on to a friend or copied.
 */
@EventBusSubscriber(modid = ModernArms.MODID)
public final class Blueprints {
    public static final DeferredRegister<AttachmentType<?>> REGISTER = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ModernArms.MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<List<String>>> KNOWN = REGISTER.register("blueprints",
            () -> AttachmentType.<List<String>>builder(() -> new ArrayList<>()).serialize(Codec.STRING.listOf()).copyOnDeath().build());

    /** The client's copy of its own player's blueprints (for tooltips). */
    private static final Set<Blueprint> CLIENT = EnumSet.noneOf(Blueprint.class);

    private Blueprints() {}

    public static boolean known(Player p, Blueprint b) {
        if (p.level().isClientSide) return CLIENT.contains(b);
        return p.getData(KNOWN).contains(b.id());
    }

    /** On the client: whether its own player has learned the blueprint. */
    public static boolean clientKnows(Blueprint b) {
        return CLIENT.contains(b);
    }

    /** Learns a blueprint; true if it was new. */
    public static boolean learn(ServerPlayer p, Blueprint b) {
        List<String> have = p.getData(KNOWN);
        if (have.contains(b.id())) return false;
        List<String> next = new ArrayList<>(have);
        next.add(b.id());
        p.setData(KNOWN, next);
        p.displayClientMessage(Component.translatable("message.modernarms.blueprint.learned",
                Component.translatable("item.modernarms." + b.itemId())).withStyle(ChatFormatting.GREEN), false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
        sync(p);
        return true;
    }

    /** For tests and commands: forget everything. */
    public static void forget(ServerPlayer p) {
        p.setData(KNOWN, new ArrayList<>());
        sync(p);
    }

    /**
     * Whether the player crafting right now may build what this blueprint covers. Crafting with no player behind it
     * (an automatic crafter) cannot build guarded things.
     */
    public static boolean allowed(Blueprint b) {
        Player p = CommonHooks.getCraftingPlayer();
        if (p == null) return false;
        return p.getAbilities().instabuild || known(p, b);
    }

    @Nullable
    public static Blueprint byId(String id) {
        for (Blueprint b : Blueprint.values()) if (b.id().equals(id)) return b;
        return null;
    }

    // ------------------------------------------------------------------ learning and syncing

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        for (ItemStack st : p.getInventory().items)
            if (st.getItem() instanceof BlueprintItem bi) learn(p, bi.blueprint());
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p);
    }

    public static void sync(ServerPlayer p) {
        if (p.connection == null || !p.connection.hasChannel(Sync.TYPE)) return; // test players have no mod channel
        PacketDistributor.sendToPlayer(p, new Sync(new ArrayList<>(p.getData(KNOWN))));
    }

    /** Client side: the player's blueprints arrived. */
    public static void received(List<String> ids) {
        CLIENT.clear();
        for (String id : ids) {
            Blueprint b = byId(id);
            if (b != null) CLIENT.add(b);
        }
    }

    /** Server -> client: the blueprints this player has learned. */
    public record Sync(List<String> ids) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ModernArms.id("blueprints"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Sync::ids, Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    static Set<String> ids(Set<Blueprint> bs) {
        Set<String> s = new HashSet<>();
        for (Blueprint b : bs) s.add(b.id());
        return s;
    }
}
