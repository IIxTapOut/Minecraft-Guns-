package de.modernarms.item;

import de.modernarms.ModernArms;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.List;

/** The field manual: right-click opens it. Every player gets one the first time they join a world. */
@EventBusSubscriber(modid = ModernArms.MODID)
public class FieldManualItem extends Item {
    /** Chapters in order; title and text come from manual.modernarms.ch.<id>[.text] in the language files. */
    public static final String[] CHAPTERS = {"intro", "controls", "weapons", "workshop", "ammo", "grenades", "gear", "medical",
            "soldiers", "vehicles", "aircraft", "drones", "artillery", "enemies", "bases", "fob", "field", "nations", "flags", "tips"};
    /** Marks a player who has had their copy (in the player's persistent data). */
    public static final String GIVEN = "modernarms_manual_given";

    public FieldManualItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) de.modernarms.client.ManualScreen.open();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.modernarms.field_manual").withStyle(ChatFormatting.GRAY));
    }

    /** Hands the player a manual unless they have had one before. Returns whether it did. */
    public static boolean giveOnce(ServerPlayer p) {
        // under the persisted sub-tag, which survives death and respawn
        CompoundTag root = p.getPersistentData();
        CompoundTag data = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (data.getBoolean(GIVEN)) return false;
        data.putBoolean(GIVEN, true);
        root.put(Player.PERSISTED_NBT_TAG, data);
        ItemStack book = new ItemStack(ModItems.FIELD_MANUAL.get());
        if (!p.getInventory().add(book)) p.drop(book, false);
        p.displayClientMessage(Component.translatable("message.modernarms.manual.given"), false);
        return true;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp && !sp.isSpectator()) giveOnce(sp);
    }
}
