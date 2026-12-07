package de.modernarms.fob;

import de.modernarms.ModernArms;
import de.modernarms.network.ModNetwork;
import de.modernarms.registry.ModBlocks;
import de.modernarms.registry.ModEntities;
import de.modernarms.registry.ModItems;
import de.modernarms.vehicle.VehicleEntity;
import de.modernarms.vehicle.VehicleType;
import de.modernarms.vehicle.VehicleUpgrade;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The vehicle terminal of the motor pool. Builds ground vehicles straight into a free bay of the hall - for the same
 * parts their crafting recipe asks for, heavy ones (tracked or very tough) only once the hall is extended - and fits
 * upgrade kits to the vehicles standing in the bays, for the kit or the parts of the kit.
 */
public final class VehicleWorkshop {
    private static final double REACH = 8.0;

    private VehicleWorkshop() {}

    /** One line of a bill of materials: any of the ingredient's items, n of them. */
    public record Cost(Ingredient ingredient, int n) {}

    // ------------------------------------------------------------------ payloads

    /** Server to client: open (or refresh) the terminal. */
    public record Open(BlockPos pos, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModernArms.id("workshop_open"));
        public static final StreamCodec<ByteBuf, Open> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Open::pos, ByteBufCodecs.COMPOUND_TAG, Open::data, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: 0 = build vehicle type {@code id}; 1 = fit upgrade {@code upgrade} to vehicle {@code entity}. */
    public record Action(BlockPos pos, int action, String id, int entity, int upgrade) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ModernArms.id("workshop_action"));
        public static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Action::pos, ByteBufCodecs.VAR_INT, Action::action, ByteBufCodecs.STRING_UTF8, Action::id,
                ByteBufCodecs.VAR_INT, Action::entity, ByteBufCodecs.VAR_INT, Action::upgrade, Action::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ------------------------------------------------------------------ rules

    /** 0: no motor pool; 1: the hall; 2: the extended hall. */
    public static int hallLevel(ServerLevel level) {
        var st = FobManager.stages(level);
        return st.contains("motor_pool_2") ? 2 : st.contains("motor_pool_1") ? 1 : 0;
    }

    /** Ground vehicles and amphibians come out of the hall; aircraft, boats and emplacements do not. */
    public static boolean buildsHere(VehicleType t) {
        return !t.aircraft && !t.emplacement && !t.handheld && !(t.draft > 0 && !t.tracked);
    }

    /** Hall level a vehicle needs: tracked or heavy ones need the extended hall with its crane. */
    public static int levelFor(VehicleType t) {
        return t.tracked || t.maxHealth >= 200 ? 2 : 1;
    }

    /** The bill of materials of an item: its crafting recipe's ingredients, alike ones counted together. */
    public static List<Cost> costOf(ServerLevel level, Item result) {
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!holder.value().getResultItem(level.registryAccess()).is(result)) continue;
            Map<String, Cost> m = new LinkedHashMap<>();
            for (Ingredient ing : holder.value().getIngredients()) {
                if (ing.isEmpty()) continue;
                String key = String.join(",", Arrays.stream(ing.getItems())
                        .map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()).sorted().toList());
                Cost c = m.get(key);
                m.put(key, new Cost(ing, c == null ? 1 : c.n() + 1));
            }
            return new ArrayList<>(m.values());
        }
        return List.of();
    }

    private static int count(ServerPlayer p, Ingredient ing) {
        int n = 0;
        for (ItemStack st : p.getInventory().items) if (ing.test(st)) n += st.getCount();
        return n;
    }

    private static boolean pay(ServerPlayer p, List<Cost> cost) {
        if (p.getAbilities().instabuild) return true;
        for (Cost c : cost) if (count(p, c.ingredient()) < c.n()) return false;
        for (Cost c : cost) {
            int n = c.n();
            for (ItemStack st : p.getInventory().items) {
                if (n <= 0) break;
                if (!c.ingredient().test(st)) continue;
                int k = Math.min(n, st.getCount());
                st.shrink(k);
                n -= k;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ the hall in the world

    /** The bays of the hall as built, in the world (empty without a motor pool). */
    public static List<AABB> bays(ServerLevel level) {
        int lv = hallLevel(level);
        List<AABB> out = new ArrayList<>();
        if (lv == 0) return out;
        for (int[] b : FobPlan.get(level.getServer()).bays.getOrDefault("motor_pool_" + lv, List.of())) {
            BlockPos a = FobManager.world(level, b[0], 0, b[1]), c = FobManager.world(level, b[2], 0, b[3]);
            out.add(new AABB(Math.min(a.getX(), c.getX()), a.getY(), Math.min(a.getZ(), c.getZ()),
                    Math.max(a.getX(), c.getX()) + 1, a.getY() + 7, Math.max(a.getZ(), c.getZ()) + 1));
        }
        return out;
    }

    /** The vehicles standing in the bays, bay by bay. */
    public static List<VehicleEntity> vehiclesInHall(ServerLevel level) {
        List<VehicleEntity> out = new ArrayList<>();
        for (AABB bay : bays(level))
            for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, bay))
                if (bay.contains(v.position().add(0, 0.5, 0)) && !out.contains(v)) out.add(v);
        return out;
    }

    private static int bayOf(List<AABB> bays, VehicleEntity v) {
        for (int i = 0; i < bays.size(); i++) if (bays.get(i).contains(v.position().add(0, 0.5, 0))) return i;
        return -1;
    }

    /** Rolls a new vehicle out into the first empty bay, nose to the door; false if every bay is taken. */
    @Nullable
    public static VehicleEntity rollOut(ServerLevel level, VehicleType type) {
        FobPlan plan = FobPlan.get(level.getServer());
        List<int[]> planBays = plan.bays.getOrDefault("motor_pool_" + hallLevel(level), List.of());
        List<AABB> bays = bays(level);
        for (int i = 0; i < bays.size(); i++) {
            if (!level.getEntitiesOfClass(VehicleEntity.class, bays.get(i)).isEmpty()) continue;
            int[] b = planBays.get(i);
            int cx = (b[0] + b[2]) / 2, cz = (b[1] + b[3]) / 2;
            BlockPos c = FobManager.world(level, cx, 0, cz), door = FobManager.world(level, cx, 0, b[3]);
            double dx = door.getX() - c.getX(), dz = door.getZ() - c.getZ();
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(level);
            if (v == null) return null;
            v.moveTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, yaw, 0f);
            v.turretYaw = v.prevTurretYaw = yaw;
            if (!level.noCollision(v, v.fullBounds().deflate(0.1))) continue;
            v.initNew();
            level.addFreshEntity(v);
            return v;
        }
        return null;
    }

    // ------------------------------------------------------------------ menu

    private static boolean atTerminal(ServerPlayer p, BlockPos pos) {
        return p.serverLevel().getBlockState(pos).is(ModBlocks.VEHICLE_TERMINAL.get())
                && p.position().distanceToSqr(Vec3.atCenterOf(pos)) <= REACH * REACH;
    }

    private static ListTag costTag(List<Cost> cost) {
        ListTag l = new ListTag();
        for (Cost c : cost) {
            CompoundTag t = new CompoundTag();
            ListTag items = new ListTag();
            for (ItemStack s : c.ingredient().getItems()) items.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
            t.put("items", items);
            t.putInt("n", c.n());
            l.add(t);
        }
        return l;
    }

    public static void open(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        int lv = hallLevel(level);
        if (lv == 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.workshop.no_hall").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        CompoundTag t = new CompoundTag();
        t.putInt("level", lv);
        ListTag build = new ListTag();
        for (VehicleType type : VehicleType.values()) {
            if (!buildsHere(type) || !ModItems.VEHICLES.containsKey(type)) continue;
            Item item = ModItems.VEHICLES.get(type).get();
            List<Cost> cost = costOf(level, item);
            if (cost.isEmpty()) continue;
            CompoundTag e = new CompoundTag();
            e.putString("type", type.id);
            e.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
            e.putInt("need", levelFor(type));
            e.put("cost", costTag(cost));
            build.add(e);
        }
        t.put("build", build);
        ListTag veh = new ListTag();
        List<AABB> bays = bays(level);
        for (VehicleEntity v : vehiclesInHall(level)) {
            CompoundTag e = new CompoundTag();
            e.putInt("eid", v.getId());
            e.putString("item", BuiltInRegistries.ITEM.getKey(ModItems.VEHICLES.get(v.type).get()).toString());
            e.putInt("bay", bayOf(bays, v) + 1);
            ListTag ups = new ListTag();
            for (VehicleUpgrade u : VehicleUpgrade.values()) {
                if (u.type != v.type) continue;
                CompoundTag ut = new CompoundTag();
                ut.putInt("u", u.ordinal());
                ut.putString("kit", BuiltInRegistries.ITEM.getKey(u.item()).toString());
                ut.putBoolean("has", v.has(u));
                ut.put("cost", costTag(costOf(level, u.item())));
                ups.add(ut);
            }
            e.put("upg", ups);
            veh.add(e);
        }
        t.put("veh", veh);
        ModNetwork.sendTo(p, new Open(pos, t));
    }

    public static void handle(ServerPlayer p, Action a) {
        if (!atTerminal(p, a.pos())) return;
        ServerLevel level = p.serverLevel();
        if (a.action() == 0) {
            VehicleType type = null;
            for (VehicleType t : VehicleType.values()) if (t.id.equals(a.id())) type = t;
            if (type == null || !buildsHere(type) || !ModItems.VEHICLES.containsKey(type)) return;
            if (hallLevel(level) < levelFor(type)) {
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.needs_level").withStyle(ChatFormatting.RED), true);
                return;
            }
            List<Cost> cost = costOf(level, ModItems.VEHICLES.get(type).get());
            boolean free = bays(level).stream().anyMatch(b -> level.getEntitiesOfClass(VehicleEntity.class, b).isEmpty());
            if (cost.isEmpty() || !free) {
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.full").withStyle(ChatFormatting.RED), true);
                return;
            }
            if (!pay(p, cost)) {
                p.displayClientMessage(Component.translatable("message.modernarms.fob.too_poor").withStyle(ChatFormatting.RED), true);
                return;
            }
            VehicleEntity v = rollOut(level, type);
            if (v == null) {
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.full").withStyle(ChatFormatting.RED), true);
                return;
            }
            level.playSound(null, v.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 0.7f);
            p.displayClientMessage(Component.translatable("message.modernarms.workshop.built",
                    Component.translatable(ModItems.VEHICLES.get(type).get().getDescriptionId())).withStyle(ChatFormatting.GREEN), true);
        } else if (a.action() == 1) {
            if (a.upgrade() < 0 || a.upgrade() >= VehicleUpgrade.values().length) return;
            VehicleUpgrade u = VehicleUpgrade.values()[a.upgrade()];
            VehicleEntity v = null;
            for (VehicleEntity x : vehiclesInHall(level)) if (x.getId() == a.entity()) v = x;
            if (v == null || u.type != v.type || v.has(u)) return;
            // the kit itself if it is in the bag, otherwise its parts
            boolean paid = false;
            if (!p.getAbilities().instabuild) {
                for (ItemStack st : p.getInventory().items) {
                    if (st.is(u.item())) {
                        st.shrink(1);
                        paid = true;
                        break;
                    }
                }
            }
            if (!paid && !pay(p, costOf(level, u.item()))) {
                p.displayClientMessage(Component.translatable("message.modernarms.fob.too_poor").withStyle(ChatFormatting.RED), true);
                return;
            }
            v.fitUpgrade(u);
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.upgrade_installed",
                    Component.translatable(u.item().getDescriptionId())).withStyle(ChatFormatting.GREEN), true);
        }
        open(p, a.pos());
    }
}
