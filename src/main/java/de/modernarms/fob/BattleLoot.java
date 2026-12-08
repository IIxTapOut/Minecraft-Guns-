package de.modernarms.fob;

import de.modernarms.entity.MercenaryEntity;
import de.modernarms.entity.MercenaryRaids;
import de.modernarms.gun.Caliber;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Spoils of a beaten attack on the base. Fallen attackers drop their rifles far more often than ordinary mercenaries,
 * and when the last of them is down, what they brought along is left in a crate where they fell: their ammunition,
 * grenades, spare parts, the pay chest and now and then a blueprint. Captured vehicles are part of the spoils too
 * (a hostile vehicle without a crew can be taken over).
 */
public final class BattleLoot {
    /** Chance that a fallen attacker's rifle survives to be picked up. */
    public static final float GUN_DROP = 0.4f;

    private BattleLoot() {}

    /** The base attack the mercenary belongs to, or null. */
    public static MercenaryRaids.Raid baseAttackOf(MercenaryEntity m) {
        for (MercenaryRaids.Raid r : MercenaryRaids.active())
            if (r.onBase && !r.finished && r.members.contains(m.getUUID())) return r;
        return null;
    }

    /** A base attacker has fallen: drops its rifle (sometimes) and is counted for the crate. */
    public static void fallen(MercenaryEntity m, MercenaryRaids.Raid raid, RandomSource rnd) {
        raid.fallen.add(m.blockPosition());
        var st = m.gun();
        if (st != null) raid.calibers.add(st.caliber());
        if (!m.getMainHandItem().isEmpty() && rnd.nextFloat() < GUN_DROP) {
            m.spawnAtLocation(m.getMainHandItem().copy());
            m.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }

    /** The attack is beaten: leaves the crate amid the fallen and tells the defenders where. */
    public static BlockPos leaveCrate(MercenaryRaids.Raid raid) {
        if (raid.fallen.isEmpty()) return null;
        ServerLevel level = raid.level;
        // the spot among the fallen that lies closest to all the others
        BlockPos best = raid.fallen.get(0);
        double bestSum = Double.MAX_VALUE;
        for (BlockPos a : raid.fallen) {
            double sum = 0;
            for (BlockPos b : raid.fallen) sum += Math.sqrt(a.distSqr(b));
            if (sum < bestSum) {
                bestSum = sum;
                best = a;
            }
        }
        BlockPos at = spot(level, best);
        if (at == null) return null;
        level.setBlockAndUpdate(at, ModBlocks.SUPPLY_CRATE.get().defaultBlockState());
        if (level.getBlockEntity(at) instanceof de.modernarms.supply.SupplyCrateBlockEntity be) {
            List<ItemStack> loot = contents(raid, level.random);
            for (int i = 0; i < loot.size() && i < be.getContainerSize(); i++) be.setItem(i, loot.get(i));
            be.startSmoke();
        }
        for (ServerPlayer p : raid.bar.getPlayers())
            p.displayClientMessage(Component.translatable("event.modernarms.base_attack.loot", at.getX(), at.getY(), at.getZ())
                    .withStyle(ChatFormatting.GOLD), false);
        return at;
    }

    /** What the crate holds: grows with the size of the attack. */
    public static List<ItemStack> contents(MercenaryRaids.Raid raid, RandomSource rnd) {
        List<ItemStack> out = new ArrayList<>();
        int n = raid.fallen.size();
        List<Caliber> cals = raid.calibers.isEmpty() ? List.of(Caliber.C556) : raid.calibers;
        for (int i = 0; i < n; i++) add(out, new ItemStack(ModItems.AMMO.get(cals.get(rnd.nextInt(cals.size()))).get(), 10 + rnd.nextInt(15)));
        add(out, new ItemStack(ModItems.FRAG_GRENADE.get(), 1 + n / 3));
        if (n >= 4) add(out, new ItemStack(ModItems.SMOKE_GRENADE.get(), 1 + rnd.nextInt(2)));
        for (int i = 0; i < 1 + n / 2; i++) add(out, new ItemStack(ModItems.PARTS.get(rnd.nextInt(ModItems.PARTS.size())).get()));
        add(out, new ItemStack(Items.EMERALD, 2 + n + rnd.nextInt(3)));
        add(out, new ItemStack(ModItems.BANDAGE.get(), 2 + rnd.nextInt(3)));
        if (n >= 6 || rnd.nextFloat() < 0.3f) {
            var all = de.modernarms.gun.Blueprint.values();
            add(out, new ItemStack(ModItems.BLUEPRINTS.get(all[rnd.nextInt(all.length)]).get()));
        }
        return out;
    }

    /** Puts a stack in, topping up a matching one first. */
    private static void add(List<ItemStack> out, ItemStack st) {
        for (ItemStack o : out) {
            if (!ItemStack.isSameItemSameComponents(o, st)) continue;
            int move = Math.min(st.getCount(), o.getMaxStackSize() - o.getCount());
            o.grow(move);
            st.shrink(move);
            if (st.isEmpty()) return;
        }
        if (!st.isEmpty()) out.add(st);
    }

    /** Free ground at or near {@code near}: an air block on solid ground, close in height to where they fell. */
    private static BlockPos spot(ServerLevel level, BlockPos near) {
        for (int r = 0; r <= 4; r++)
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy = 2; dy >= -4; dy--) {
                        BlockPos p = near.offset(dx, dy, dz);
                        if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                                && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)
                                && level.getFluidState(p.below()).isEmpty())
                            return p;
                    }
                }
        return null;
    }
}
