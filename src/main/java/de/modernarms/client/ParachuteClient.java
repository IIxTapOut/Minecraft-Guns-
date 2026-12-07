package de.modernarms.client;

import com.mojang.math.Axis;
import de.modernarms.ModernArms;
import de.modernarms.gear.Parachute;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Opening the parachute with the jump key, the state of other people's canopies, and drawing them. */
@EventBusSubscriber(modid = ModernArms.MODID, value = Dist.CLIENT)
public final class ParachuteClient {
    private ParachuteClient() {}

    private static boolean jumpWasDown;

    public static void synced(Parachute.Sync p) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(p.entity()) instanceof LivingEntity e) Parachute.setLocal(e, p.open());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        boolean down = mc.options.keyJump.isDown();
        if (p != null && mc.screen == null && down && !jumpWasDown && p.fallDistance > 1.5f && Parachute.canOpen(p)
                && !Parachute.carried(p).isEmpty() && !p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            Parachute.setLocal(p, true);
            PacketDistributor.sendToServer(new Parachute.Request());
        }
        jumpWasDown = down;
    }

    @SubscribeEvent
    public static void render(RenderLivingEvent.Post<?, ?> e) {
        LivingEntity le = e.getEntity();
        if (!Parachute.isOpen(le)) return;
        var pose = e.getPoseStack();
        float t = le.tickCount + e.getPartialTick();
        pose.pushPose();
        // the canopy turns with the body and swings gently over the wearer
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(e.getPartialTick(), le.yBodyRotO, le.yBodyRot)));
        pose.translate(0, 1.5, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.06f) * 4f));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(t * 0.05f) * 3f - 5f));
        pose.translate(0, -1.5, 0);
        float h = le.getBbHeight();
        Canopy.render(pose, e.getMultiBufferSource(), e.getPackedLight(), t, 2.3f, h + 2.4f,
                new Vec3(0.32, h * 0.78, 0), new Vec3(-0.32, h * 0.78, 0));
        pose.popPose();
    }
}
