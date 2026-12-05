package de.modernarms.item;

import de.modernarms.gun.AmmoKind;
import de.modernarms.gun.Caliber;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class AmmoItem extends Item {
    private final Caliber caliber;
    private final AmmoKind kind;

    public AmmoItem(Properties props, Caliber caliber, AmmoKind kind) {
        super(props);
        this.caliber = caliber;
        this.kind = kind;
    }

    public AmmoKind kind() {
        return kind;
    }

    public Caliber caliber() {
        return caliber;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.modernarms.caliber", caliber.display()).withStyle(ChatFormatting.GRAY));
        if (kind != AmmoKind.BALL) {
            tooltip.add(Component.translatable("tooltip.modernarms.ammo_kind." + kind.key()).withStyle(ChatFormatting.BLUE));
        }
    }
}
