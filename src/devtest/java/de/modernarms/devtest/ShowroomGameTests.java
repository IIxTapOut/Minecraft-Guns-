package de.modernarms.devtest;

import de.modernarms.ModernArms;
import de.modernarms.attachment.AttachmentType;
import de.modernarms.fob.FobManager;
import de.modernarms.fob.FobPayloads;
import de.modernarms.fob.FobPiece;
import de.modernarms.gun.GunData;
import de.modernarms.gun.GunHelper;
import de.modernarms.gun.GunServerHandler;
import de.modernarms.gun.Guns;
import de.modernarms.network.GunActionPayload;
import de.modernarms.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The build preview's block list and the quick attachment menu's hand work. */
@GameTestHolder(ModernArms.MODID)
@PrefixGameTestTemplate(false)
public class ShowroomGameTests {
    private static final String RANGE = "range";

    /**
     * The preview lists what of a building is not standing yet: every block of the plan that differs from the world,
     * none of the air, none buried inside; a block set in the world drops out of it.
     */
    @GameTest(template = RANGE, timeoutTicks = 40)
    public static void buildPreviewShowsWhatIsMissing(GameTestHelper h) {
        var level = h.getLevel();
        FobPiece piece = FobPiece.get(level.getServer(), "power_1");
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, solid = 0;
        for (int i = 0; i < piece.size(); i++) {
            minX = Math.min(minX, piece.blocks[i * 4]);
            minZ = Math.min(minZ, piece.blocks[i * 4 + 2]);
            if (!piece.palette[piece.blocks[i * 4 + 3]].isAir()) solid++;
        }
        BlockPos corner = h.absolutePos(new BlockPos(1, 2, 1));
        BlockPos origin = corner.offset(-minX, 0, -minZ);
        int baseY = corner.getY() - 1;
        FobPayloads.Preview pv = FobManager.preview(level, corner, "power_1", origin, Rotation.NONE, baseY);
        h.assertTrue(pv != null, "a preview for the generator house");
        int n = pv.blocks().length / 2;
        h.assertTrue(n > 0 && n <= solid, "between one block and all " + solid + " solid ones: " + n);
        for (int i = 0; i < pv.blocks().length; i += 2)
            h.assertTrue(!Block.stateById(pv.blocks()[i + 1]).isAir(), "no air in the hologram");
        // set the first listed block in the world: it is not missing any more
        int p = pv.blocks()[0];
        BlockPos at = pv.min().offset(p & 1023, p >> 10 & 1023, p >> 20 & 1023);
        var was = level.getBlockState(at);
        level.setBlock(at, Block.stateById(pv.blocks()[1]), 2);
        FobPayloads.Preview after = FobManager.preview(level, corner, "power_1", origin, Rotation.NONE, baseY);
        level.setBlock(at, was, 2);
        h.assertTrue(after.blocks().length / 2 == n - 1, "one fewer once it stands: " + n + " -> " + after.blocks().length / 2);
        h.assertTrue(FobManager.preview(level, corner, "no_such_building", origin, Rotation.NONE, baseY) == null, "unknown building: none");
        h.succeed();
    }

    /**
     * Quick attachment menu: fitting takes its ticks (the gun does not fire meanwhile), uses the attachment from the
     * inventory and gives back the one it replaces; taking one off gives it back; changing weapons stops the work.
     */
    @GameTest(template = RANGE, timeoutTicks = 200)
    public static void quickAttachTakesTime(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2.0, 1.5));
        p.moveTo(pos.x, pos.y, pos.z, 180f, -60f);
        p.getInventory().selected = 0;
        ItemStack gun = ModItems.GUNS.get(Guns.M4A1.id()).get().createFull();
        GunHelper.setData(gun, GunHelper.data(gun).withoutAttachments().withAttachment(AttachmentType.RED_DOT));
        p.getInventory().setItem(0, gun);
        p.getInventory().setItem(5, new ItemStack(ModItems.ATTACHMENTS.get(AttachmentType.ACOG).get()));
        p.getInventory().setItem(6, new ItemStack(ModItems.ATTACHMENTS.get(AttachmentType.GRIP).get()));
        int full = GunHelper.data(gun).ammo();
        int[] tick = {0};
        h.onEachTick(() -> {
            tick[0]++;
            int t = tick[0];
            GunServerHandler.onPlayerTick(new PlayerTickEvent.Post(p));
            if (t == 12) {
                GunServerHandler.attachOrder(p, "acog", true);
                h.assertTrue(GunServerHandler.attaching(p), "the hands are at it");
                GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, true);
            }
            if (t == 13) GunServerHandler.handleAction(p, GunActionPayload.Action.TRIGGER, false);
            if (t == 12 + GunServerHandler.ATTACH_TICKS / 2) {
                GunData d = GunHelper.data(p.getMainHandItem());
                h.assertTrue(d.ammo() == full, "no shot while fitting");
                h.assertTrue(d.has(AttachmentType.RED_DOT) && !d.has(AttachmentType.ACOG), "not on yet");
            }
            if (t == 14 + GunServerHandler.ATTACH_TICKS) {
                GunData d = GunHelper.data(p.getMainHandItem());
                h.assertTrue(d.has(AttachmentType.ACOG) && !d.has(AttachmentType.RED_DOT), "the ACOG replaced the red dot: " + d.attachments());
                h.assertTrue(p.getInventory().countItem(ModItems.ATTACHMENTS.get(AttachmentType.ACOG).get()) == 0, "the ACOG was used");
                h.assertTrue(p.getInventory().countItem(ModItems.ATTACHMENTS.get(AttachmentType.RED_DOT).get()) == 1, "the red dot came back");
                GunServerHandler.attachOrder(p, "acog", false);
            }
            if (t == 16 + GunServerHandler.ATTACH_TICKS + GunServerHandler.DETACH_TICKS) {
                GunData d = GunHelper.data(p.getMainHandItem());
                h.assertTrue(!d.has(AttachmentType.ACOG), "taken off again");
                h.assertTrue(p.getInventory().countItem(ModItems.ATTACHMENTS.get(AttachmentType.ACOG).get()) == 1, "the ACOG is back in the bag");
                // a grip, but the player switches weapons half way: nothing happens
                GunServerHandler.attachOrder(p, "grip", true);
                h.assertTrue(GunServerHandler.attaching(p), "fitting the grip");
            }
            if (t == 20 + GunServerHandler.ATTACH_TICKS + GunServerHandler.DETACH_TICKS) p.getInventory().selected = 1;
            if (t == 24 + GunServerHandler.ATTACH_TICKS + GunServerHandler.DETACH_TICKS) p.getInventory().selected = 0;
            if (t == 30 + 2 * GunServerHandler.ATTACH_TICKS + GunServerHandler.DETACH_TICKS) {
                h.assertTrue(!GunServerHandler.attaching(p), "stopped by the weapon change");
                h.assertTrue(!GunHelper.data(p.getMainHandItem()).has(AttachmentType.GRIP), "no grip");
                h.assertTrue(p.getInventory().countItem(ModItems.ATTACHMENTS.get(AttachmentType.GRIP).get()) == 1, "the grip still in the bag");
                // nothing to fit: an attachment the player does not carry is refused
                GunServerHandler.attachOrder(p, "suppressor", true);
                h.assertTrue(!GunServerHandler.attaching(p), "no suppressor in the bag: refused");
                p.discard();
                h.succeed();
            }
        });
    }
}
