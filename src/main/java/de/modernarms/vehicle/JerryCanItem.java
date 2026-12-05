package de.modernarms.vehicle;

import de.modernarms.registry.ModComponents;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** 20 litre diesel can: filled at a refinery, emptied into vehicles by right-clicking them. */
public class JerryCanItem extends Item {
    public static final int CAPACITY = 20;

    public JerryCanItem(Properties p) {
        super(p);
    }

    public static int fuel(ItemStack st) {
        return st.getOrDefault(ModComponents.FUEL.get(), 0);
    }

    public static void setFuel(ItemStack st, int litres) {
        st.set(ModComponents.FUEL.get(), Mth.clamp(litres, 0, CAPACITY));
    }

    public static ItemStack full() {
        ItemStack st = new ItemStack(ModItems.JERRY_CAN.get());
        setFuel(st, CAPACITY);
        return st;
    }

    @Override
    public boolean isBarVisible(ItemStack st) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack st) {
        return Math.round(13f * fuel(st) / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack st) {
        return 0xE0A030;
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.jerry_can", fuel(st), CAPACITY).withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("tooltip.modernarms.jerry_can.hint").withStyle(ChatFormatting.GRAY));
    }
}
