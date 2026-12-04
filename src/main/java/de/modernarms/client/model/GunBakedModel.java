package de.modernarms.client.model;

import de.modernarms.attachment.AttachmentType;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Gun item model that renders installed attachments as part of the weapon. */
public class GunBakedModel extends BakedModelWrapper<BakedModel> {
    private final Map<AttachmentType, BakedModel> attachmentModels;
    private final Map<List<AttachmentType>, BakedModel> cache = new HashMap<>();
    private final ItemOverrides overrides = new ItemOverrides() {
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity, int seed) {
            GunData data = GunHelper.data(stack);
            if (data.attachments().isEmpty()) return originalModel;
            return cache.computeIfAbsent(data.attachments(), list -> {
                List<BakedModel> extras = new ArrayList<>();
                for (AttachmentType t : list) {
                    BakedModel m = attachmentModels.get(t);
                    if (m != null) extras.add(m);
                }
                return extras.isEmpty() ? originalModel : new CompositeGunModel(originalModel, extras);
            });
        }
    };

    public GunBakedModel(BakedModel original, EnumMap<AttachmentType, BakedModel> attachmentModels) {
        super(original);
        this.attachmentModels = attachmentModels;
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }
}
