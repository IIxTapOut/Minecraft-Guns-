package de.modernarms.network;

import de.modernarms.client.ClientPacketHandler;
import de.modernarms.gun.GunServerHandler;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {}

    /** Sends a payload only if the client negotiated our channel (safe for fake/mock players). */
    public static void sendTo(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload)) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, payload);
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(GunActionPayload.TYPE, GunActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) {
                GunServerHandler.handleAction(sp, p.action(), p.state());
            }
        });
        r.playToServer(AttachPayloads.Order.TYPE, AttachPayloads.Order.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) GunServerHandler.attachOrder(sp, p.attachment(), p.install());
        });
        r.playToClient(AttachPayloads.Work.TYPE, AttachPayloads.Work.CODEC, (p, ctx) -> ClientPacketHandler.attachWork(p));
        r.playToServer(VehicleActionPayload.TYPE, VehicleActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) VehicleActionPayload.handle(sp, p);
        });
        r.playToServer(de.modernarms.soldier.RecruitPayload.TYPE, de.modernarms.soldier.RecruitPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.soldier.RecruitPayload.handle(sp, p);
        });
        r.playToServer(VehicleTargetPayload.TYPE, VehicleTargetPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) VehicleTargetPayload.handle(sp, p);
        });
        r.playToServer(GearActionPayload.TYPE, GearActionPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) GearActionPayload.handle(sp, p);
        });
        r.playToServer(de.modernarms.infantry.StancePayload.TYPE, de.modernarms.infantry.StancePayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.infantry.Infantry.request(sp, p.prone(), p.lean());
        });
        r.playToClient(de.modernarms.infantry.StanceSyncPayload.TYPE, de.modernarms.infantry.StanceSyncPayload.CODEC,
                (p, ctx) -> de.modernarms.client.InfantryClient.synced(p));
        r.playToServer(de.modernarms.gear.Parachute.Request.TYPE, de.modernarms.gear.Parachute.Request.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.gear.Parachute.requestOpen(sp);
        });
        r.playToClient(de.modernarms.gear.Parachute.Sync.TYPE, de.modernarms.gear.Parachute.Sync.CODEC,
                (p, ctx) -> de.modernarms.client.ParachuteClient.synced(p));
        r.playToServer(CrewOrderPayload.TYPE, CrewOrderPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) CrewOrderPayload.handle(sp, p);
        });
        r.playToServer(DroneInputPayload.TYPE, DroneInputPayload.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) DroneInputPayload.handle(sp, p);
        });
        r.playToServer(NationPayloads.Act.TYPE, NationPayloads.Act.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.nation.Diplomacy.handle(sp, p);
        });
        r.playToClient(NationPayloads.View.TYPE, NationPayloads.View.CODEC, (p, ctx) -> de.modernarms.client.DiplomacyScreen.view(p));
        r.playToServer(de.modernarms.settings.Settings.Request.TYPE, de.modernarms.settings.Settings.Request.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.settings.Settings.requested(sp);
        });
        r.playToServer(de.modernarms.settings.Settings.Save.TYPE, de.modernarms.settings.Settings.Save.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.settings.Settings.saved(sp, p.values());
        });
        r.playToClient(de.modernarms.settings.Settings.View.TYPE, de.modernarms.settings.Settings.View.CODEC,
                (p, ctx) -> de.modernarms.client.SettingsScreen.view(p));
        r.playToServer(MapPayloads.Request.TYPE, MapPayloads.Request.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) MapPayloads.Request.handle(sp, p);
        });
        r.playToServer(de.modernarms.fob.FobPayloads.Build.TYPE, de.modernarms.fob.FobPayloads.Build.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.fob.FobManager.buildRequested(sp, p.table(), p.id());
        });
        r.playToServer(de.modernarms.fob.FobPayloads.PreviewRequest.TYPE, de.modernarms.fob.FobPayloads.PreviewRequest.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.fob.FobManager.previewRequested(sp, p.table(), p.id());
        });
        r.playToClient(de.modernarms.fob.FobPayloads.Preview.TYPE, de.modernarms.fob.FobPayloads.Preview.CODEC,
                (p, ctx) -> de.modernarms.client.ui.BuildPreviewScreen.received(p));
        r.playToServer(de.modernarms.fob.VehicleWorkshop.Action.TYPE, de.modernarms.fob.VehicleWorkshop.Action.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.fob.VehicleWorkshop.handle(sp, p);
        });
        r.playToClient(de.modernarms.fob.VehicleWorkshop.Open.TYPE, de.modernarms.fob.VehicleWorkshop.Open.CODEC,
                (p, ctx) -> de.modernarms.client.WorkshopScreen.open(p.pos(), p.data()));
        r.playToServer(de.modernarms.silo.SiloPayloads.Order.TYPE, de.modernarms.silo.SiloPayloads.Order.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.silo.SiloPayloads.handle(sp, p);
        });
        r.playToClient(de.modernarms.silo.SiloPayloads.State.TYPE, de.modernarms.silo.SiloPayloads.State.CODEC,
                (p, ctx) -> de.modernarms.client.SiloScreen.open(p.console(), p.data()));
        r.playToClient(de.modernarms.fob.FobPayloads.Menu.TYPE, de.modernarms.fob.FobPayloads.Menu.CODEC,
                (p, ctx) -> de.modernarms.client.FobScreen.open(p.table(), p.data()));
        r.playToServer(de.modernarms.record.RecordPayloads.Request.TYPE, de.modernarms.record.RecordPayloads.Request.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.record.RecordPayloads.handle(sp, p);
        });
        r.playToClient(de.modernarms.record.RecordPayloads.View.TYPE, de.modernarms.record.RecordPayloads.View.CODEC,
                (p, ctx) -> de.modernarms.client.RecordScreen.open(p.data()));
        r.playToClient(de.modernarms.world.Wildlife.Birds.TYPE, de.modernarms.world.Wildlife.Birds.CODEC,
                (p, ctx) -> de.modernarms.client.TracesClient.birds(p.from()));
        r.playToClient(de.modernarms.record.RecordPayloads.GuideSync.TYPE, de.modernarms.record.RecordPayloads.GuideSync.CODEC,
                (p, ctx) -> de.modernarms.client.GuideHud.sync(p.data()));
        r.playToClient(de.modernarms.map.Recon.TilePayload.TYPE, de.modernarms.map.Recon.TilePayload.CODEC,
                (p, ctx) -> de.modernarms.client.map.MapTiles.recon(p.tx(), p.tz(), p.data()));
        r.playToServer(de.modernarms.fob.OutpostPayloads.Action.TYPE, de.modernarms.fob.OutpostPayloads.Action.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) de.modernarms.fob.OutpostPayloads.handle(sp, p);
        });
        r.playToClient(de.modernarms.fob.OutpostPayloads.Open.TYPE, de.modernarms.fob.OutpostPayloads.Open.CODEC,
                (p, ctx) -> de.modernarms.client.RadioScreen.open(p.radio(), p.data()));
        r.playToClient(MapPayloads.Intel.TYPE, MapPayloads.Intel.CODEC, (p, ctx) -> de.modernarms.client.map.MapClient.intel(p.markers()));
        r.playToClient(DroneLinkPayload.TYPE, DroneLinkPayload.CODEC, (p, ctx) -> de.modernarms.client.vehicle.DroneClient.link(p.drone()));
        r.playToClient(de.modernarms.gun.Blueprints.Sync.TYPE, de.modernarms.gun.Blueprints.Sync.CODEC,
                (p, ctx) -> de.modernarms.gun.Blueprints.received(p.ids()));
        r.playToClient(RecoilPayload.TYPE, RecoilPayload.CODEC, (p, ctx) -> ClientPacketHandler.recoil(p));
        r.playToClient(HitMarkerPayload.TYPE, HitMarkerPayload.CODEC, (p, ctx) -> ClientPacketHandler.hitMarker(p));
        r.playToClient(ImpactPayload.TYPE, ImpactPayload.CODEC, (p, ctx) -> ClientPacketHandler.impact(p));
        r.playToClient(GunStatsPayload.TYPE, GunStatsPayload.CODEC, (p, ctx) -> de.modernarms.gun.GunStatsManager.load(p.json()));
        r.playToClient(ExplosionFxPayload.TYPE, ExplosionFxPayload.CODEC, (p, ctx) -> de.modernarms.client.fx.ExplosionFx.spawn(p.x(), p.y(), p.z(), p.size()));
        r.playToClient(FlashPayload.TYPE, FlashPayload.CODEC, (p, ctx) -> de.modernarms.client.FlashOverlay.flash(p.strength()));
        r.playToClient(ReloadStatePayload.TYPE, ReloadStatePayload.CODEC, (p, ctx) -> ClientPacketHandler.reload(p));
    }
}
