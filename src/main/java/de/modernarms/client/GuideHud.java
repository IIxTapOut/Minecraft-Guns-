package de.modernarms.client;

import de.modernarms.ModernArms;
import de.modernarms.record.RecordPayloads;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The guide's goal at hand, in the top left corner: "GUIDE 3/10", what to do and a hint how. Hidden from the record
 * book (key U), which also opens with that key.
 */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class GuideHud {
    private GuideHud() {}

    private static CompoundTag guide = new CompoundTag();
    /** When the goal changed (for a short highlight). */
    private static long changed;

    public static void sync(CompoundTag data) {
        if (data.getInt("step") != guide.getInt("step")) changed = net.minecraft.Util.getMillis();
        guide = data;
    }

    public static CompoundTag guide() {
        return guide;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        while (ModKeys.RECORD.consumeClick())
            if (mc.screen == null) PacketDistributor.sendToServer(new RecordPayloads.Request("open"));
    }

    public static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || !guide.getBoolean("on") || guide.getBoolean("hidden") || !guide.contains("id")) return;
        if (mc.getDebugOverlay().showDebugScreen()) return;
        var font = mc.font;
        String id = guide.getString("id");
        Component head = Component.translatable("hud.modernarms.guide", guide.getInt("step") + 1, guide.getInt("total"));
        Component goal = Component.translatable("guide.modernarms." + id);
        var hint = font.split(Component.translatable("guide.modernarms." + id + ".hint"), 170);
        int w = 180, h = 26 + hint.size() * 9;
        int x = 4, y = 4;
        boolean fresh = net.minecraft.Util.getMillis() - changed < 3000 && (net.minecraft.Util.getMillis() / 250) % 2 == 0;
        g.fill(x, y, x + w, y + h, 0x90000000);
        g.fill(x, y, x + 2, y + h, fresh ? 0xFFFFE070 : 0xFFE8B030);
        g.drawString(font, head, x + 6, y + 3, 0xFFE8B030, false);
        g.drawString(font, goal, x + 6, y + 13, 0xFFFFFFFF, false);
        int ly = y + 24;
        for (var l : hint) {
            g.drawString(font, l, x + 6, ly, 0xFFAAAAAA, false);
            ly += 9;
        }
    }
}
