package ua.starter;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static ua.starter.Store.*;

/** Бокова панель (sidebar) для кожного гравця окремо, без модів на клієнті. */
final class Hud {

    static final String OBJ = "ess_hud";
    static final Set<UUID> INIT = new HashSet<>();

    private static Component line(String label, String value, ChatFormatting valueColor) {
        return Component.literal(label).withStyle(ChatFormatting.GRAY)
                .append(Component.literal(value).withStyle(valueColor));
    }

    private static String kit(ServerPlayer p, PD d, long last, long period) {
        long left = last + period - d.playSeconds;
        return left <= 0 ? tr(p, "hud.ready") : dur(left);
    }

    static void update(MinecraftServer server, ServerPlayer p) {
        PD d = pd(p);
        UUID id = p.getUUID();

        if (!INIT.contains(id) || p.tickCount < 60) {
            Objective obj = new Objective(server.getScoreboard(), OBJ, ObjectiveCriteria.DUMMY,
                    txt(Cfg.hudTitle, ChatFormatting.AQUA).withStyle(ChatFormatting.BOLD),
                    ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
            p.connection.send(new ClientboundSetObjectivePacket(obj, 1));
            p.connection.send(new ClientboundSetObjectivePacket(obj, 0));
            p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, obj));
            INIT.add(id);
        }

        boolean dReady = d.playSeconds >= d.diamondLast + StarterMod.DIAMOND_PERIOD;
        boolean nReady = d.playSeconds >= d.nethLast + StarterMod.NETHER_PERIOD;

        List<Component> lines = new ArrayList<>();
        lines.add(line(tr(p, "hud.nick") + " ", p.getName().getString(), ChatFormatting.AQUA));
        lines.add(line(tr(p, "hud.time") + " ", dur(d.playSeconds), ChatFormatting.WHITE));
        lines.add(Component.literal(" "));
        lines.add(line(tr(p, "hud.diamond") + " ", kit(p, d, d.diamondLast, StarterMod.DIAMOND_PERIOD),
                dReady ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        lines.add(line(tr(p, "hud.nether") + " ", kit(p, d, d.nethLast, StarterMod.NETHER_PERIOD),
                nReady ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        lines.add(Component.literal("  "));
        lines.add(line(tr(p, "hud.coins") + " ", money(d.coins), ChatFormatting.GOLD));
        lines.add(line(tr(p, "hud.total") + " ", money(d.totalEarned), ChatFormatting.GOLD));
        lines.add(line(tr(p, "hud.income") + " ", rate(p), ChatFormatting.GREEN));

        int n = lines.size();
        for (int i = 0; i < n; i++) {
            p.connection.send(new ClientboundSetScorePacket("ess" + i, OBJ, n - i,
                    Optional.of(lines.get(i)), Optional.<NumberFormat>of(BlankFormat.INSTANCE)));
        }
    }
}
