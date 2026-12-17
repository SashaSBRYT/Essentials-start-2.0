package ua.starter;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Особливі списи та булава гіпер-кіта (розпізнаються за custom_data):
 *  ess_spear : удар у падінні (спис у руці) підкидає на ~20 блоків; стоячи: двічі Shift, раз на 25 с,
 *              спис може лежати де завгодно в інвентарі (удари рукою/іншою зброєю НЕ підкидають); на елітрах: підйом ~20 блоків + 100 блоків/с.
 *  ess_swap  : без перезарядки атаки; голод майже не знижується (і ще 60 с після того, як прибрав).
 *  ess_mace  : підкидає лише коли б'єш у падінні (смеш-удар), ~16 блоків.
 *  Shadow Totem в руці: ще +10 сердець (макс. здоров'я).
 *  Після будь-якого підльоту приземлення без шкоди.
 */
final class Weapons {

    static final double SPEAR_RISE = 1.999;   // початкова швидкість вгору (блоків/тік) ≈ 20 блоків
    static final double MACE_RISE = 1.757;    // ≈ 16 блоків
    static final double BOOST_SPEED = 5.0;    // 5 блоків/тік = 100 блоків/с
    static final int RISE_TICKS = 10;         // 10 тіків × 2 блоки = 20 блоків підйому на елітрах
    static final int BOOST_TICKS = 60;        // 3 секунди прискорення
    static final int PROTECT_TICKS = 20 * 40; // максимум захисту від падіння
    static final int PROTECT_GRACE = 10;      // скільки тіків ігнорувати «на землі» після старту
    static final int HIT_COOLDOWN = 8;
    static final int STAND_COOLDOWN = 20 * 25;   // підліт стоячи: раз на 25 секунд
    static final int SWAP_AFTERGLOW = 20 * 60;   // скільки ще діє «ситість» після свап-списа
    static final double SMASH_FALL = 1.5;        // мінімальна висота падіння для удару в падінні

    static long now;
    static final Map<UUID, Integer> PENDING = new HashMap<>();   // 1 = спис, 2 = булава
    static final Map<UUID, Integer> BOOST = new HashMap<>();     // скільки тіків вже прискорюємо
    static final Map<UUID, long[]> PROTECT = new HashMap<>();    // {старт, кінець}
    static final Map<UUID, Long> LAST = new HashMap<>();
    static final Set<UUID> SWAP = new HashSet<>();
    static final Map<UUID, Boolean> SNEAK = new HashMap<>();
    static final Map<UUID, Long> SNEAK_AT = new HashMap<>();
    static final Set<UUID> HEARTS = new HashSet<>();
    static final int DOUBLE_SNEAK_TICKS = 10;    // два натискання Shift швидше ніж за 0.5 с
    static final int BONUS_HP = 20;              // +10 сердець від Shadow Totem
    static final Map<UUID, Long> STAND = new HashMap<>();        // коли востаннє підлітав стоячи
    static final Map<UUID, Long> SWAP_UNTIL = new HashMap<>();   // до якого тіка діє ситість

    static boolean carries(ServerPlayer p, String key) {
        if (has(p.getOffhandItem(), key)) return true;
        for (int i = 0; i < 36; i++) {
            if (has(p.getInventory().getItem(i), key)) return true;
        }
        return false;
    }

    static boolean has(ItemStack s, String key) {
        if (s == null || s.isEmpty()) return false;
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.copyTag().contains(key);
    }

    static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer v && PROTECT.containsKey(v.getUUID())
                    && (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.FLY_INTO_WALL))) {
                return false;
            }
            if (source.getEntity() instanceof ServerPlayer p && source.getDirectEntity() == p && entity != p) {
                ItemStack w = p.getMainHandItem();
                boolean falling = p.fallDistance > SMASH_FALL && !p.isFallFlying();
                if (has(w, "ess_mace")) {
                    if (falling) queue(p, 2);
                } else if (has(w, "ess_spear") && (falling || p.isFallFlying())) {
                    queue(p, 1);
                               }
            }
            return true;
        });
        // Прибрати залишковий модифікатор швидкості атаки, якщо гравець вийшов зі свопом у руці.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.getPlayer();
            SWAP.remove(p.getUUID());
            quiet(server, "attribute " + p.getName().getString() + " minecraft:attack_speed modifier remove kitcore:swap");
            HEARTS.remove(p.getUUID());
            quiet(server, "attribute " + p.getName().getString() + " minecraft:max_health modifier remove kitcore:totem_hearts");
        });
        // Після смерті атрибути скидаються: забути, що модифікатори були додані
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            SWAP.remove(newPlayer.getUUID());
            HEARTS.remove(newPlayer.getUUID());
        });
    }

    /** Підліт стоячи: раз на 25 секунд, спис може бути будь-де в інвентарі. */
    private static void standing(ServerPlayer p) {
        Long last = STAND.get(p.getUUID());
        if (last != null && now - last < STAND_COOLDOWN) {
            long left = (STAND_COOLDOWN - (now - last) + 19) / 20;
            MinecraftServer s = ((ServerLevel) p.level()).getServer();
            quiet(s, "title " + p.getName().getString() + " actionbar {\"text\":\"Launch Spear ready in " + left + "s\",\"color\":\"red\"}");
            return;
        }
        STAND.put(p.getUUID(), now);
        queue(p, 1);
    }

    private static void queue(ServerPlayer p, int kind) {
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < HIT_COOLDOWN) return;
        LAST.put(p.getUUID(), now);
        PENDING.put(p.getUUID(), kind);
    }

    private static void quiet(MinecraftServer s, String c) {
        try {
            s.getCommands().getDispatcher().execute(c, s.createCommandSourceStack().withSuppressedOutput());
        } catch (Exception ignored) {
        }
    }

    private static void send(ServerPlayer p, Vec3 v) {
        p.setDeltaMovement(v);
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    private static void apply(ServerPlayer p, int kind) {
        PROTECT.put(p.getUUID(), new long[]{now, now + PROTECT_TICKS, 0});
        p.fallDistance = 0;
        if (kind == 1 && p.isFallFlying()) {
            BOOST.put(p.getUUID(), 0);
            boost(p, 0);
            BOOST.put(p.getUUID(), 1);
        } else {
            Vec3 m = p.getDeltaMovement();
            send(p, new Vec3(m.x, kind == 1 ? SPEAR_RISE : MACE_RISE, m.z));
        }
    }

    private static void boost(ServerPlayer p, int elapsed) {
        Vec3 look = p.getLookAngle();
        if (elapsed < RISE_TICKS) {
            double len = Math.sqrt(look.x * look.x + look.z * look.z);
            double hx = len < 1e-4 ? 0 : look.x / len * BOOST_SPEED;
            double hz = len < 1e-4 ? 0 : look.z / len * BOOST_SPEED;
            send(p, new Vec3(hx, SPEAR_RISE, hz));
        } else {
            send(p, look.normalize().scale(BOOST_SPEED));
        }
    }

    /** Кожен тік сервера. */
    static void tick(MinecraftServer server) {
        now++;

        // Підліт стоячи: двічі швидко натисни Shift (спис будь-де в інвентарі), раз на 25 с
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            boolean sn = p.isShiftKeyDown();
            boolean was = SNEAK.getOrDefault(id, false);
            SNEAK.put(id, sn);
            if (sn && !was) {
                Long at = SNEAK_AT.get(id);
                if (at != null && now - at <= DOUBLE_SNEAK_TICKS) {
                    SNEAK_AT.remove(id);
                    if (p.onGround() && !p.isFallFlying() && carries(p, "ess_spear")) standing(p);
                } else {
                    SNEAK_AT.put(id, now);
                }
            }
        }

        if (!PENDING.isEmpty()) {
            for (Map.Entry<UUID, Integer> e : PENDING.entrySet()) {
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null) apply(p, e.getValue());
            }
            PENDING.clear();
        }

        if (!BOOST.isEmpty()) {
            Iterator<Map.Entry<UUID, Integer>> it = BOOST.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Integer> e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                int n = e.getValue();
                if (p == null || !p.isFallFlying() || n >= BOOST_TICKS) {
                    it.remove();
                    continue;
                }
                boost(p, n);
                e.setValue(n + 1);
            }
        }

        if (!PROTECT.isEmpty()) {
            Iterator<Map.Entry<UUID, long[]>> it = PROTECT.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, long[]> e = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                long[] t = e.getValue();
                boolean landed = p != null && now > t[0] + PROTECT_GRACE && p.onGround()
                        && !BOOST.containsKey(e.getKey());
                if (landed && t[2] == 0) {          // після приземлення захист ще 1 секунду
                    t[2] = 1;
                    t[1] = Math.min(t[1], now + 20);
                }
                if (p == null || now > t[1]) {
                    it.remove();
                } else {
                    p.fallDistance = 0;
                }
            }
        }

        // Спис для свапу: без перезарядки і без втрати голоду
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean holding = has(p.getMainHandItem(), "ess_swap");
            UUID id = p.getUUID();
            String n = p.getName().getString();
            if (holding) {
                if (SWAP.add(id)) {
                    quiet(server, "attribute " + n + " minecraft:attack_speed modifier add kitcore:swap 1000 add_value");
                }
                SWAP_UNTIL.put(id, now + SWAP_AFTERGLOW);
            } else if (SWAP.remove(id)) {
                quiet(server, "attribute " + n + " minecraft:attack_speed modifier remove kitcore:swap");
            }
            boolean totem = Totems.shadow(p.getMainHandItem()) || Totems.shadow(p.getOffhandItem());
            if (totem) {
                if (HEARTS.add(id)) {
                    quiet(server, "attribute " + n + " minecraft:max_health modifier add kitcore:totem_hearts " + BONUS_HP + " add_value");
                }
            } else if (HEARTS.remove(id)) {
                quiet(server, "attribute " + n + " minecraft:max_health modifier remove kitcore:totem_hearts");
            }
            Long until = SWAP_UNTIL.get(id);
            if (until != null) {
                if (until <= now) SWAP_UNTIL.remove(id);
                else if (now % 20 == 0) quiet(server, "effect give " + n + " saturation 2 0 true");
            }
        }
    }
}
