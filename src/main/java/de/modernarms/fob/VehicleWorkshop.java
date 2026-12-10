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
 * The vehicle terminals of the base. Where a terminal stands decides what it builds: in the motor pool ground
 * vehicles (heavy ones - tracked or very tough - once the hall is extended), at the helipads helicopters, in the
 * airfield's tower aeroplanes and the V-22. A vehicle is built for the same parts its crafting recipe asks for and
 * stands at once on the first free place it fits: a hall bay, a landing pad or a shelter, otherwise outside on the
 * lot or a stand for the big aircraft. Upgrade kits are fitted to the vehicles standing there, for the kit or its parts.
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

    /** The facility a terminal at this position serves (motor pool, helipads, airfield), or null. */
    @Nullable
    public static FobPlan.Facility facilityAt(ServerLevel level, BlockPos pos) {
        int[] pp = FobManager.toPlan(level, pos);
        for (FobPlan.Facility f : FobPlan.get(level.getServer()).facilities.values())
            if (f.contains(pp[0], pp[1])) return f;
        return null;
    }

    @Nullable
    public static FobPlan.Facility facility(ServerLevel level, String id) {
        return FobPlan.get(level.getServer()).facilities.get(id);
    }

    /** 0: not built; otherwise how far it is built up (1, 2 ...). */
    public static int levelOf(ServerLevel level, @Nullable FobPlan.Facility f) {
        if (f == null) return 0;
        var st = FobManager.stages(level);
        for (int i = f.stages().size() - 1; i >= 0; i--) if (st.contains(f.stages().get(i))) return i + 1;
        return 0;
    }

    /** 0: no motor pool; 1: the hall; 2: the extended hall. */
    public static int hallLevel(ServerLevel level) {
        return levelOf(level, facility(level, "motor"));
    }

    /** Ground vehicles and amphibians come out of the hall; aircraft, boats and emplacements do not. */
    public static boolean buildsHere(VehicleType t) {
        return !t.aircraft && !t.emplacement && !t.handheld && !(t.draft > 0 && !t.tracked);
    }

    /**
     * Boats: the motor pool builds them too, but hands them over loaded up (as the item) to be put on any water -
     * a base need not lie by the water.
     */
    public static boolean crated(VehicleType t) {
        return t.draft > 0 && !t.tracked && !t.aircraft && !t.handheld && !t.emplacement;
    }

    /** Whether a facility of this kind builds the vehicle: ground vehicles, helicopters or aeroplanes (and the V-22). */
    public static boolean builds(String kind, VehicleType t) {
        return switch (kind) {
            case "ground" -> buildsHere(t) || crated(t);
            case "rotor" -> t.aircraft && !t.fixedWing && !t.tiltrotor && !t.remote && !t.handheld;
            case "fixed" -> (t.fixedWing || t.tiltrotor) && !t.handheld;
            default -> false;
        };
    }

    /** Hall level a vehicle needs: tracked or heavy ones need the extended hall with its crane. */
    public static int levelFor(VehicleType t) {
        return buildsHere(t) && (t.tracked && t.maxHealth >= 150 || t.maxHealth >= 200) ? 2 : 1;
    }

    /** Room a vehicle takes: along its nose, across, and up. Rotors and wings count, not just the fuselage. */
    public static double[] footprint(VehicleType t) {
        if (!t.aircraft) return new double[]{t.length, t.width, t.height};
        if (t.fixedWing || t.tiltrotor) return new double[]{t.length, Math.max(t.width, t.span), t.height};
        return new double[]{Math.max(t.length, t.span), Math.max(t.width, t.span), t.height};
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
            List<Cost> out = new ArrayList<>();
            double f = de.modernarms.Config.BUILD_COST.get();
            for (Cost c : m.values()) {
                int n = de.modernarms.Config.scaled(c.n(), f);
                if (n > 0) out.add(new Cost(c.ingredient(), n));
            }
            return out;
        }
        return List.of();
    }

    /** The blueprint an item's recipe is guarded by, if any. */
    @javax.annotation.Nullable
    public static de.modernarms.gun.Blueprint blueprintOf(ServerLevel level, Item result) {
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING))
            if (holder.value() instanceof de.modernarms.recipe.BlueprintRecipe br && br.getResultItem(level.registryAccess()).is(result))
                return br.blueprint();
        return null;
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

    // ------------------------------------------------------------------ the places in the world

    /**
     * A place a terminal puts vehicles: its area in the world, the way a vehicle there faces, the room it has. Kinds:
     * 0 lot, 1 hall bay, 2 landing pad, 3 aircraft shelter, 4 stand for the big aircraft.
     */
    public record Spot(AABB box, float yaw, double along, double across, double maxHeight, int kind, int number) {
        /** Whether a vehicle of this type fits, nose the way the spot points (out in the open a little overhang is fine). */
        public boolean fits(VehicleType t) {
            double[] f = footprint(t);
            double slack = maxHeight <= 0 ? 1.0 : -0.1;
            return f[0] <= along + slack && f[1] <= across + slack && (maxHeight <= 0 || f[2] <= maxHeight);
        }

        public boolean holds(VehicleEntity v) {
            return box.contains(v.position().add(0, 0.5, 0));
        }
    }

    /** The places of a facility as built, in the world, in the order they are filled. */
    public static List<Spot> spots(ServerLevel level, @Nullable FobPlan.Facility f) {
        int lv = levelOf(level, f);
        List<Spot> out = new ArrayList<>();
        if (lv == 0) return out;
        int[] counts = new int[8];
        FobPlan plan = FobPlan.get(level.getServer());
        var built = FobManager.stages(level);
        List<int[]> all = new ArrayList<>(plan.spots.getOrDefault(f.stages().get(lv - 1), List.of()));
        for (String extra : f.extras()) if (built.contains(extra)) all.addAll(plan.spots.getOrDefault(extra, List.of()));
        for (int[] s : all) {
            BlockPos a = FobManager.world(level, s[0], 0, s[1]), c = FobManager.world(level, s[2], 0, s[3]);
            double h = s[6] > 0 ? s[6] / 10.0 : 0;
            AABB box = new AABB(Math.min(a.getX(), c.getX()), a.getY(), Math.min(a.getZ(), c.getZ()),
                    Math.max(a.getX(), c.getX()) + 1, a.getY() + (h > 0 ? 7 : 16), Math.max(a.getZ(), c.getZ()) + 1);
            // the nose direction, turned into the world the same way as the plan
            BlockPos o = FobManager.world(level, 0, 0, 0), d = FobManager.world(level, s[4], 0, s[5]);
            float yaw = (float) Math.toDegrees(Math.atan2(-(d.getX() - o.getX()), d.getZ() - o.getZ()));
            int sx = s[2] - s[0] + 1, sz = s[3] - s[1] + 1;
            double along = s[5] != 0 ? sz : sx, across = s[5] != 0 ? sx : sz;
            int kind = Math.max(0, Math.min(7, s[7]));
            out.add(new Spot(box, yaw, along, across, h, kind, ++counts[kind]));
        }
        return out;
    }

    /** The places of the motor pool (for tests and the old callers). */
    public static List<Spot> spots(ServerLevel level) {
        return spots(level, facility(level, "motor"));
    }

    /** The vehicles standing on the places of a facility, place by place. */
    public static List<VehicleEntity> vehiclesAt(ServerLevel level, @Nullable FobPlan.Facility f) {
        List<VehicleEntity> out = new ArrayList<>();
        for (Spot s : spots(level, f))
            for (VehicleEntity v : level.getEntitiesOfClass(VehicleEntity.class, s.box()))
                if (s.holds(v) && !out.contains(v)) out.add(v);
        return out;
    }

    @Nullable
    private static Spot spotOf(List<Spot> spots, VehicleEntity v) {
        for (Spot s : spots) if (s.holds(v)) return s;
        return null;
    }

    private static boolean free(ServerLevel level, Spot s) {
        return level.getEntitiesOfClass(VehicleEntity.class, s.box()).isEmpty();
    }

    /** Whether there is a free place this vehicle fits on. */
    public static boolean roomFor(ServerLevel level, @Nullable FobPlan.Facility f, VehicleType type) {
        for (Spot s : spots(level, f)) if (s.fits(type) && free(level, s)) return true;
        return false;
    }

    /** Whether any place of the facility would ever take this vehicle (free or not). */
    public static boolean everFits(ServerLevel level, @Nullable FobPlan.Facility f, VehicleType type) {
        for (Spot s : spots(level, f)) if (s.fits(type)) return true;
        return false;
    }

    /**
     * Rolls a new vehicle out onto the first free place it fits - a hall bay or a shelter if there is one, otherwise
     * a place outside - nose the way the place points; null if there is none.
     */
    @Nullable
    public static VehicleEntity rollOut(ServerLevel level, @Nullable FobPlan.Facility f, VehicleType type) {
        for (Spot s : spots(level, f)) {
            if (!s.fits(type) || !free(level, s)) continue;
            Vec3 c = s.box().getBottomCenter();
            VehicleEntity v = ModEntities.VEHICLES.get(type).get().create(level);
            if (v == null) return null;
            v.moveTo(c.x, c.y, c.z, s.yaw(), 0f);
            v.turretYaw = v.prevTurretYaw = s.yaw();
            if (!level.noCollision(v, v.fullBounds().deflate(0.1))) continue;
            v.initNew();
            level.addFreshEntity(v);
            return v;
        }
        return null;
    }

    /** For tests: rolls out at the motor pool. */
    @Nullable
    public static VehicleEntity rollOut(ServerLevel level, VehicleType type) {
        return rollOut(level, facility(level, "motor"), type);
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
        FobPlan.Facility f = facilityAt(level, pos);
        int lv = levelOf(level, f);
        if (f == null || lv == 0) {
            p.displayClientMessage(Component.translatable("message.modernarms.workshop.no_hall").withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        CompoundTag t = new CompoundTag();
        t.putString("fac", f.id());
        t.putInt("level", lv);
        ListTag build = new ListTag();
        for (VehicleType type : VehicleType.values()) {
            if (!builds(f.kind(), type) || !ModItems.VEHICLES.containsKey(type)) continue;
            Item item = ModItems.VEHICLES.get(type).get();
            List<Cost> cost = costOf(level, item);
            if (cost.isEmpty()) continue;
            CompoundTag e = new CompoundTag();
            e.putString("type", type.id);
            e.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
            e.putInt("need", f.kind().equals("ground") ? levelFor(type) : 1);
            e.putBoolean("fits", crated(type) || everFits(level, f, type));
            e.putBoolean("crate", crated(type));
            e.put("cost", costTag(cost));
            build.add(e);
        }
        t.put("build", build);
        ListTag veh = new ListTag();
        List<Spot> spots = spots(level, f);
        for (VehicleEntity v : vehiclesAt(level, f)) {
            if (!ModItems.VEHICLES.containsKey(v.type)) continue;
            CompoundTag e = new CompoundTag();
            e.putInt("eid", v.getId());
            e.putString("item", BuiltInRegistries.ITEM.getKey(ModItems.VEHICLES.get(v.type).get()).toString());
            Spot at = spotOf(spots, v);
            e.putInt("bay", at == null ? 0 : at.number());
            e.putInt("kind", at == null ? 0 : at.kind());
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
            e.putBoolean("paintable", v.paintable());
            e.putInt("camo", v.camo().ordinal());
            veh.add(e);
        }
        t.put("veh", veh);
        ModNetwork.sendTo(p, new Open(pos, t));
    }

    public static void handle(ServerPlayer p, Action a) {
        if (!atTerminal(p, a.pos())) return;
        ServerLevel level = p.serverLevel();
        FobPlan.Facility f = facilityAt(level, a.pos());
        int lv = levelOf(level, f);
        if (f == null || lv == 0) return;
        if (a.action() == 0) {
            VehicleType type = null;
            for (VehicleType t : VehicleType.values()) if (t.id.equals(a.id())) type = t;
            if (type == null || !builds(f.kind(), type) || !ModItems.VEHICLES.containsKey(type)) return;
            if (f.kind().equals("ground") && lv < levelFor(type)) {
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.needs_level").withStyle(ChatFormatting.RED), true);
                return;
            }
            List<Cost> cost = costOf(level, ModItems.VEHICLES.get(type).get());
            de.modernarms.gun.Blueprint bp = blueprintOf(level, ModItems.VEHICLES.get(type).get());
            if (bp != null && !p.getAbilities().instabuild && !de.modernarms.gun.Blueprints.known(p, bp)) {
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.needs_blueprint",
                        Component.translatable("item.modernarms." + bp.itemId())).withStyle(ChatFormatting.RED), true);
                return;
            }
            if (crated(type) && !cost.isEmpty()) {
                if (!pay(p, cost)) {
                    p.displayClientMessage(Component.translatable("message.modernarms.fob.too_poor").withStyle(ChatFormatting.RED), true);
                    return;
                }
                ItemStack boat = new ItemStack(ModItems.VEHICLES.get(type).get());
                if (!p.getInventory().add(boat)) p.drop(boat, false);
                level.playSound(null, a.pos(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 0.7f);
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.crated",
                        Component.translatable(ModItems.VEHICLES.get(type).get().getDescriptionId())).withStyle(ChatFormatting.GREEN), true);
                open(p, a.pos());
                return;
            }
            if (cost.isEmpty() || !roomFor(level, f, type)) {
                p.displayClientMessage(Component.translatable(everFits(level, f, type) ? "message.modernarms.workshop.full"
                        : "message.modernarms.workshop.too_big").withStyle(ChatFormatting.RED), true);
                return;
            }
            if (!pay(p, cost)) {
                p.displayClientMessage(Component.translatable("message.modernarms.fob.too_poor").withStyle(ChatFormatting.RED), true);
                return;
            }
            VehicleEntity v = rollOut(level, f, type);
            if (v == null) {
                p.displayClientMessage(Component.translatable("message.modernarms.workshop.full").withStyle(ChatFormatting.RED), true);
                return;
            }
            level.playSound(null, v.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 0.7f);
            Spot at = spotOf(spots(level, f), v);
            p.displayClientMessage(Component.translatable("message.modernarms.workshop.built",
                    Component.translatable(ModItems.VEHICLES.get(type).get().getDescriptionId()),
                    Component.translatable("screen.modernarms.workshop.spot" + (at == null ? 0 : at.kind()), at == null ? 0 : at.number()))
                    .withStyle(ChatFormatting.GREEN), true);
        } else if (a.action() == 1) {
            if (a.upgrade() < 0 || a.upgrade() >= VehicleUpgrade.values().length) return;
            VehicleUpgrade u = VehicleUpgrade.values()[a.upgrade()];
            VehicleEntity v = null;
            for (VehicleEntity x : vehiclesAt(level, f)) if (x.getId() == a.entity()) v = x;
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
        } else if (a.action() == 2) {
            de.modernarms.vehicle.Camo c = de.modernarms.vehicle.Camo.of(a.upgrade());
            VehicleEntity v = null;
            for (VehicleEntity x : vehiclesAt(level, f)) if (x.getId() == a.entity()) v = x;
            if (v == null || !v.paintable() || v.camo() == c) return;
            if (c.dye != null && !p.getAbilities().instabuild) {
                if (p.getInventory().countItem(c.dye) < de.modernarms.vehicle.Camo.DYES) {
                    p.displayClientMessage(Component.translatable("message.modernarms.fob.too_poor").withStyle(ChatFormatting.RED), true);
                    return;
                }
                net.minecraft.world.ContainerHelper.clearOrCountMatchingItems(p.getInventory(), st -> st.is(c.dye), de.modernarms.vehicle.Camo.DYES, false);
            }
            v.setCamo(c);
            level.playSound(null, v.blockPosition(), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8f, 1.2f);
            p.displayClientMessage(Component.translatable("message.modernarms.vehicle.painted", Component.translatable(c.key()))
                    .withStyle(ChatFormatting.GREEN), true);
        }
        open(p, a.pos());
    }
}
