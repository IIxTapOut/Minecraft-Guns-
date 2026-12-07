package de.modernarms.client;

import de.modernarms.entity.SoldierRole;
import de.modernarms.soldier.RecruitPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client side of the soldiers: the barracks screen. */
public final class SoldierClient {
    private SoldierClient() {}

    public static void openBarracks(BlockPos pos) {
        Minecraft.getInstance().setScreen(new BarracksScreen(pos));
    }

    /** One row per role: what it does, what it costs, a button to hire it. */
    public static class BarracksScreen extends Screen {
        private final BlockPos pos;
        private static final int ROW = 38;

        public BarracksScreen(BlockPos pos) {
            super(Component.translatable("screen.modernarms.barracks"));
            this.pos = pos;
        }

        private int top() {
            return Math.max(34, height / 2 - (SoldierRole.values().length * ROW) / 2 + 8);
        }

        @Override
        protected void init() {
            int left = width / 2 - 170;
            for (SoldierRole r : SoldierRole.values()) {
                int y = top() + r.ordinal() * ROW;
                addRenderableWidget(Button.builder(Component.translatable("screen.modernarms.barracks.hire", r.cost),
                        b -> PacketDistributor.sendToServer(new RecruitPayload(pos, r.ordinal()))).bounds(left + 250, y + 6, 90, 20).build());
            }
        }

        private int emeralds() {
            var p = Minecraft.getInstance().player;
            int n = 0;
            if (p != null) for (ItemStack st : p.getInventory().items) if (st.is(Items.EMERALD)) n += st.getCount();
            return n;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            super.render(g, mx, my, pt);
            int left = width / 2 - 170;
            g.drawCenteredString(font, title, width / 2, top() - 30, 0xFFE8C547);
            g.drawCenteredString(font, Component.translatable("screen.modernarms.barracks.emeralds", emeralds()), width / 2, top() - 17, 0xFF7FDF7F);
            for (SoldierRole r : SoldierRole.values()) {
                int y = top() + r.ordinal() * ROW;
                g.fill(left - 4, y - 2, left + 344, y + ROW - 3, 0x80000000);
                g.renderItem(new ItemStack(de.modernarms.registry.ModItems.GUNS.get(r.guns.get(0)).get()), left, y + 8);
                g.drawString(font, Component.translatable("soldier_role.modernarms." + r.id()), left + 22, y + 2, 0xFFFFFFFF);
                g.drawWordWrap(font, Component.translatable("soldier_role.modernarms." + r.id() + ".desc"), left + 22, y + 14, 222, 0xFFAAAAAA);
            }
            g.drawCenteredString(font, Component.translatable("screen.modernarms.barracks.help"), width / 2,
                    top() + SoldierRole.values().length * ROW + 2, 0xFF999999);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
