package de.modernarms.vehicle;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** A vehicle modification kit; installed by right-clicking a vehicle it fits. */
public class UpgradeItem extends Item {
    public final String kitId;

    public UpgradeItem(Properties p, String kitId) {
        super(p);
        this.kitId = kitId;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        MutableComponent fits = null;
        for (VehicleUpgrade u : VehicleUpgrade.forKit(kitId)) {
            Component name = Component.translatable("item.modernarms." + u.type.itemId());
            fits = fits == null ? name.copy() : fits.append(", ").append(name);
        }
        if (fits != null) tip.add(Component.translatable("tooltip.modernarms.upgrade.for", fits).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("tooltip.modernarms.upgrade." + kitId).withStyle(ChatFormatting.DARK_GREEN));
    }
}
