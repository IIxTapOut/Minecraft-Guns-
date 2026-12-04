package de.modernarms.client.model;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunClass;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.EnumMap;
import java.util.Map;

@EventBusSubscriber(modid = ModernArms.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GunModels {
    private GunModels() {}

    public static boolean supports(GunStats s, AttachmentType t) {
        if (!s.slots().contains(t.slot())) return false;
        return t != AttachmentType.ACOG || (s.gunClass() != GunClass.PISTOL && s.gunClass() != GunClass.SHOTGUN);
    }

    private static ModelResourceLocation attachmentModel(GunStats s, AttachmentType t) {
        return ModelResourceLocation.standalone(ModernArms.id("item/attachment/" + s.id() + "_" + t.id()));
    }

    @SubscribeEvent
    public static void registerAdditional(ModelEvent.RegisterAdditional e) {
        for (GunStats s : Guns.ALL.values())
            for (AttachmentType t : AttachmentType.values())
                if (supports(s, t)) e.register(attachmentModel(s, t));
    }

    @SubscribeEvent
    public static void modify(ModelEvent.ModifyBakingResult e) {
        Map<ModelResourceLocation, BakedModel> models = e.getModels();
        for (GunStats s : Guns.ALL.values()) {
            ModelResourceLocation key = ModelResourceLocation.inventory(ModernArms.id(s.id()));
            BakedModel base = models.get(key);
            if (base == null) continue;
            EnumMap<AttachmentType, BakedModel> atts = new EnumMap<>(AttachmentType.class);
            for (AttachmentType t : AttachmentType.values()) {
                if (!supports(s, t)) continue;
                BakedModel m = models.get(attachmentModel(s, t));
                if (m != null) atts.put(t, m);
            }
            models.put(key, new GunBakedModel(base, atts));
        }
    }
}
