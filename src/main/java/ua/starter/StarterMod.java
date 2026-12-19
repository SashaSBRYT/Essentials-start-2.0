package ua.starter;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.CropBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static ua.starter.Store.*;

public class StarterMod implements ModInitializer {

    static final long START_COOLDOWN_MS = Cfg.startCooldownMs;
    static final long DIAMOND_PERIOD = Cfg.diamondSeconds;
    static final long NETHER_PERIOD = Cfg.netherSeconds;
    static final int TP_DELAY_TICKS = Cfg.tpDelayTicks;

    static class Pending {
        UUID targetPlayer;               // для /tpa
        String dim;                      // для /home
        double x, y, z;
        float yaw, pitch;
        double sx, sy, sz;
        float lastHp;
        long endTick;
    }

    static final Map<UUID, Pending> PENDING = new HashMap<>();
    static List<Item> allItems;

    @Override
    public void onInitialize() {
        load();
        Totems.register();
        Weapons.register();
        WardenGuard.register();

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            Cmds.register(dispatcher);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tick++;
            Weapons.tick(server);
            if (tick % 5 == 0) tickTeleports(server);
            if (tick % 20 == 0) secondTick(server);
            if (tick % 600 == 0) save();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> save());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> save());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> save());

        // Видобуток блоків і збір врожаю
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer p) || p.isCreative()) return;
            if (state.getBlock() instanceof CropBlock crop) {
                if (crop.isMaxAge(state)) {
                    roll(p, Cfg.crop);          // макс 0.50, шанс 50%
                    quest(p, "crop", 1);
                }
                return;
            }
            roll(p, Cfg.mine);                  // макс 0.25, шанс 50%
            quest(p, "mine", 1);
        });

        // Вбивства
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(source.getEntity() instanceof ServerPlayer killer)) return;
            if (entity instanceof ServerPlayer victim) {
                if (victim != killer) roll(killer, Cfg.pvp);   // макс 25, шанс 100%
            } else if (entity instanceof Mob) {
                roll(killer, Cfg.mob);                            // макс 2.5, шанс 75%
                quest(killer, "mob", 1);
            }
        });
    }

    // ================= Щосекундна логіка =================

    static void secondTick(MinecraftServer server) {
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            online.add(p.getUUID());
            PD d = pd(p);
            Rt r = rt(p);
            d.playSeconds++;
            explore(p, d, r);
            pollStats(p, d);
            if (!r.notifiedD && d.playSeconds >= d.diamondLast + DIAMOND_PERIOD) {
                r.notifiedD = true;
                msg(p, tr(p, "kit.ready.diamond"), ChatFormatting.AQUA);
            }
            if (!r.notifiedN && d.playSeconds >= d.nethLast + NETHER_PERIOD) {
                r.notifiedN = true;
                msg(p, tr(p, "kit.ready.nether"), ChatFormatting.LIGHT_PURPLE);
            }
            Totems.tickHolder(server, p);
            Hud.update(server, p);
        }
        RT.keySet().retainAll(online);
        Hud.INIT.retainAll(online);
    }

    /** Кожні 1000 пройдених блоків: до 10 монет, шанс 100%. */
    static void explore(ServerPlayer p, PD d, Rt r) {
        String dim = ((ServerLevel) p.level()).dimension().toString();
        if (r.haveLast && dim.equals(r.ldim)) {
            double dx = p.getX() - r.lx, dz = p.getZ() - r.lz;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < 64) d.explore += dist;   // телепорти не рахуються
        }
        r.lx = p.getX();
        r.lz = p.getZ();
        r.ldim = dim;
        r.haveLast = true;
        while (d.explore >= Cfg.exploreBlocks) {
            d.explore -= Cfg.exploreBlocks;
            roll(p, Cfg.explore);
        }
    }

    /** Риболовля, торгівля, крафт беруться зі статистики гравця. */
    static void pollStats(ServerPlayer p, PD d) {
        long fish = p.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
        if (d.fishBase < 0) {
            d.fishBase = fish;
        } else if (fish > d.fishBase) {
            long n = fish - d.fishBase;
            d.fishBase = fish;
            for (long i = 0; i < n && i < 20; i++) {
                roll(p, Cfg.fish);        // макс 2, шанс 100%
                quest(p, "fish", 1);
            }
        }

        long trade = p.getStats().getValue(Stats.CUSTOM.get(Stats.TRADED_WITH_VILLAGER));
        if (d.tradeBase < 0) {
            d.tradeBase = trade;
        } else if (trade > d.tradeBase) {
            long n = trade - d.tradeBase;
            d.tradeBase = trade;
            for (long i = 0; i < n && i < 20; i++) roll(p, Cfg.trade);   // макс 5, шанс 25%
        }

        if (allItems == null) {
            allItems = new ArrayList<>();
            for (Item it : BuiltInRegistries.ITEM) allItems.add(it);
        }
        long crafted = 0;
        for (Item it : allItems) crafted += p.getStats().getValue(Stats.ITEM_CRAFTED.get(it));
        if (d.craftBase < 0) {
            d.craftBase = crafted;
        } else if (crafted > d.craftBase) {
            long n = crafted - d.craftBase;
            d.craftBase = crafted;
            for (long i = 0; i < n && i < 20; i++) roll(p, Cfg.craft);   // макс 1, шанс 25%
        }
    }

    // ================= Телепорти із затримкою 5 с =================

    static void schedule(ServerPlayer p, Pending t, CommandSourceStack src) {
        t.sx = p.getX();
        t.sy = p.getY();
        t.sz = p.getZ();
        t.lastHp = p.getHealth();
        t.endTick = tick + TP_DELAY_TICKS;
        PENDING.put(p.getUUID(), t);
        src.sendSuccess(() -> txt(tr(p, "tp.start", TP_DELAY_TICKS / 20), ChatFormatting.YELLOW), false);
    }

    static void tickTeleports(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> e = it.next();
            Pending t = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            if (p.distanceToSqr(t.sx, t.sy, t.sz) > 0.3 || p.getHealth() < t.lastHp) {
                it.remove();
                p.displayClientMessage(txt(tr(p, "tp.cancel"), ChatFormatting.RED), true);
                continue;
            }
            t.lastHp = p.getHealth();
            if (tick >= t.endTick) {
                it.remove();
                perform(server, p, t);
                continue;
            }
            if (tick % 20 == 0) {
                int sec = (int) Math.ceil((t.endTick - tick) / 20.0);
                p.displayClientMessage(txt(tr(p, "tp.left", sec), ChatFormatting.YELLOW), true);
            }
        }
    }

    static void perform(MinecraftServer server, ServerPlayer p, Pending t) {
        if (t.targetPlayer != null) {
            ServerPlayer tg = server.getPlayerList().getPlayer(t.targetPlayer);
            if (tg == null) {
                msg(p, tr(p, "tp.quit"), ChatFormatting.RED);
                return;
            }
            teleport(p, (ServerLevel) tg.level(), tg.getX(), tg.getY(), tg.getZ(), tg.getYRot(), tg.getXRot());
            msg(p, tr(p, "tp.done.player", tg.getName().getString()), ChatFormatting.GREEN);
            return;
        }
        ServerLevel target = null;
        for (ServerLevel l : server.getAllLevels()) {
            if (l.dimension().toString().equals(t.dim)) {
                target = l;
                break;
            }
        }
        if (target == null) {
            msg(p, tr(p, "tp.noworld"), ChatFormatting.RED);
            return;
        }
        teleport(p, target, t.x, t.y, t.z, t.yaw, t.pitch);
        msg(p, tr(p, "tp.done.home"), ChatFormatting.GREEN);
    }

    static void teleport(ServerPlayer p, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        p.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true);
    }

}
