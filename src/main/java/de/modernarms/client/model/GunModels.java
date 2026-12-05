package de.modernarms.client.model;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunStats;
import de.modernarms.gun.Guns;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

@EventBusSubscriber(modid = ModernArms.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GunModels {
    /** Gun split into body and magazine (+ its attachment models) for the first person reload animation. */
    public record Parts(BakedModel body, BakedModel mag, Map<AttachmentType, BakedModel> attachments) {}

    private static final Map<String, Parts> PARTS = new HashMap<>();

    private GunModels() {}

    public static Parts parts(String gunId) {
        return PARTS.get(gunId);
    }

    private static ModelResourceLocation partModel(GunStats s, String part) {
        return ModelResourceLocation.standalone(ModernArms.id("item/gunpart/" + s.id() + "_" + part));
    }

    public static boolean supports(GunStats s, AttachmentType t) {
        return t.fits(s);
    }

    private static ModelResourceLocation attachmentModel(GunStats s, AttachmentType t) {
        return ModelResourceLocation.standalone(ModernArms.id("item/attachment/" + s.id() + "_" + t.id()));
    }

    @SubscribeEvent
    public static void registerAdditional(ModelEvent.RegisterAdditional e) {
        for (GunStats s : Guns.ALL.values())
            for (AttachmentType t : AttachmentType.values())
                if (supports(s, t)) e.register(attachmentModel(s, t));
        for (GunStats s : Guns.ALL.values()) {
            e.register(partModel(s, "body"));
            e.register(partModel(s, "mag"));
        }
    }

    @SubscribeEvent
    public static void modify(ModelEvent.ModifyBakingResult e) {
        Map<ModelResourceLocation, BakedModel> models = e.getModels();
        PARTS.clear();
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
            BakedModel body = models.get(partModel(s, "body")), mag = models.get(partModel(s, "mag"));
            if (body != null && mag != null) PARTS.put(s.id(), new Parts(body, mag, atts));
        }
    }
}
