package de.modernarms.fob;

import de.modernarms.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

/**
 * Radio calls: the messages of the base, the outposts and the missions come in over the radio - a line in the chat
 * with "[Funk]" in front, and a short radio call in the player's ear (only they hear it): an urgent one for contact
 * and losses, an ordinary one for the rest.
 */
public final class RadioCalls {
    private RadioCalls() {}

    public enum Kind {
        /** Contact, attack, losses: red, the urgent call. */
        CONTACT(ChatFormatting.RED),
        /** Something done, something arrived: green. */
        GOOD(ChatFormatting.GREEN),
        /** News: gold. */
        INFO(ChatFormatting.GOLD);

        final ChatFormatting colour;

        Kind(ChatFormatting colour) {
            this.colour = colour;
        }
    }

    /** One call to one player. */
    public static void say(ServerPlayer p, Component what, Kind kind) {
        if (!de.modernarms.Config.RADIO_CALLS.get()) {
            p.displayClientMessage(what.copy().withStyle(kind.colour), false);
            return;
        }
        MutableComponent line = Component.translatable("message.modernarms.radio.prefix").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(" ")).append(what.getStyle().getColor() == null ? what.copy().withStyle(kind.colour) : what);
        p.displayClientMessage(line, false);
        p.playNotifySound(kind == Kind.CONTACT ? ModSounds.RADIO_ALERT.get() : ModSounds.RADIO_SHORT.get(), SoundSource.PLAYERS, 0.8f, 1f);
    }

    /** The same call to every player in the level. */
    public static void all(ServerLevel level, Component what, Kind kind) {
        for (ServerPlayer p : level.players()) say(p, what, kind);
    }
}
