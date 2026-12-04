package de.modernarms.item;

import de.modernarms.attachment.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class AttachmentItem extends Item {
    private final AttachmentType type;

    public AttachmentItem(Properties props, AttachmentType type) {
        super(props);
        this.type = type;
    }

    public AttachmentType type() {
        return type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.modernarms.attachment." + type.id()).withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.translatable("tooltip.modernarms.slot." + type.slot().name().toLowerCase()).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.modernarms.attach_hint").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
