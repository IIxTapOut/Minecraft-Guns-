package de.modernarms.client.map;

import de.modernarms.ModernArms;
import de.modernarms.client.ModKeys;
import de.modernarms.map.MapMarker;
import de.modernarms.network.MapPayloads;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Client side of the military map: surveys chunks as they arrive, keeps the markers, the map key, the target HUD. */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class MapClient {
    private MapClient() {}

    private static final ArrayDeque<Long> QUEUE = new ArrayDeque<>();
    private static final Set<Long> QUEUED = new HashSet<>();
    private static List<MapMarker> markers = List.of();
    private static int ticks;

    public static List<MapMarker> markers() {
        return markers;
    }

    /** What a marker is called: its own name ("key|suffix") or the name of its kind. */
    public static Component name(MapMarker m) {
        if (m.label() == null || m.label().isEmpty())
            return Component.translatable("map.modernarms." + m.kind().name().toLowerCase(java.util.Locale.ROOT));
        int bar = m.label().indexOf('|');
        return bar < 0 ? Component.translatable(m.label())
                : Component.translatable(m.label().substring(0, bar), m.label().substring(bar + 1));
    }

    public static void intel(List<MapMarker> m) {
        markers = List.copyOf(m);
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        request(0, 0, 0);
        mc.setScreen(new MilitaryMapScreen());
    }

    public static void request(int action, int x, int z) {
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new MapPayloads.Request(action, x, z));
    }

    @SubscribeEvent
    public static void onChunk(ChunkEvent.Load e) {
        if (e.getLevel().isClientSide()) queue(e.getChunk().getPos());
    }

    private static void queue(ChunkPos p) {
        if (QUEUED.add(p.toLong())) QUEUE.add(p.toLong());
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ticks++;
        // the land: a few chunks a tick, so a burst of new chunks does not stall a frame
        for (int i = 0; i < 24 && !QUEUE.isEmpty(); i++) {
            long k = QUEUE.poll();
            QUEUED.remove(k);
            LevelChunk c = mc.level.getChunkSource().getChunk(ChunkPos.getX(k), ChunkPos.getZ(k), false);
            if (c != null) MapTiles.survey(mc.level, c);
        }
        // what changed near the player and the camera (craters, new walls) gets redrawn now and then
        if (ticks % 60 == 0) {
            var cam = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
            for (var at : new net.minecraft.world.entity.Entity[]{mc.player, cam}) {
                ChunkPos c = at.chunkPosition();
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) queue(new ChunkPos(c.x + dx, c.z + dz));
            }
        }
        if (ticks % 2400 == 0) MapTiles.saveAll();
        boolean carries = MapPayloads.carriesMap(mc.player);
        if (mc.screen instanceof MilitaryMapScreen) {
            if (ticks % 20 == 0) request(0, 0, 0);
        } else if (carries && ticks % 100 == 0) {
            request(0, 0, 0); // keeps the target for the HUD fresh
        }
        while (ModKeys.MAP.consumeClick()) {
            if (carries && mc.screen == null) open();
            else if (!carries) mc.player.displayClientMessage(Component.translatable("message.modernarms.map.none"), true);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        MapTiles.saveAll();
        MapTiles.clear();
        QUEUE.clear();
        QUEUED.clear();
        markers = List.of();
    }

    /** Top of the screen: where the map target lies, while the map is carried. */
    public static void renderHud(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null || !MapPayloads.carriesMap(mc.player)) return;
        MapMarker t = null;
        for (MapMarker m : markers) if (m.kind() == MapMarker.Kind.TARGET) t = m;
        if (t == null) return;
        double dx = t.x() + 0.5 - mc.player.getX(), dz = t.z() + 0.5 - mc.player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        float bearing = (float) Math.toDegrees(Math.atan2(-dx, dz)); // MC yaw of the direction to the target
        float rel = Mth.wrapDegrees(bearing - mc.player.getYRot());
        int w = g.guiWidth(), cx = w / 2, half = 90;
        int x = cx + Math.round(Mth.clamp(rel, -60f, 60f) / 60f * half);
        int y = 4;
        g.fill(cx - half, y + 9, cx + half, y + 10, 0x60FFFFFF);
        int col = Math.abs(rel) < 4 ? 0xFF7CFF6A : 0xFFFF5040;
        g.fill(x - 1, y + 4, x + 2, y + 15, col);
        String label = Component.translatable("hud.modernarms.map.target", Math.round(dist),
                String.format("%03d", Math.floorMod(Math.round(bearing + 180f), 360))).getString();
        if (!t.label().isEmpty()) label = name(t).getString() + " · " + label;
        g.drawString(mc.font, label, cx - mc.font.width(label) / 2, y + 17, 0xFFE8E2C8, true);
    }
}
