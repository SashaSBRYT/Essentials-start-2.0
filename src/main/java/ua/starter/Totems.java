package ua.starter;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Тотем тіні: в будь-якій руці (права або ліва) дає невидимість і швидкість.
 * Рятує від смерті, але витрачається лише якщо немає звичайного тотема:
 * спочатку завжди йде звичайний (де б він не лежав в інвентарі).
 */
final class Totems {

    static boolean shadow(ItemStack s) {
        if (s == null || s.isEmpty() || !s.is(Items.TOTEM_OF_UNDYING)) return false;
        CustomData cd = s.get(DataComponents.CUSTOM_DATA);
        return cd != null && cd.copyTag().contains("ess_totem");
    }

    private static boolean matches(ItemStack s, boolean wantShadow) {
        return s != null && !s.isEmpty() && s.is(Items.TOTEM_OF_UNDYING) && shadow(s) == wantShadow;
    }

    private static ItemStack find(ServerPlayer p, boolean wantShadow) {
        ItemStack off = p.getOffhandItem();
        if (matches(off, wantShadow)) return off;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (matches(s, wantShadow)) return s;
        }
        return null;
    }

    static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p)) return true;
            ItemStack use = find(p, false);          // звичайний тотем має пріоритет
            if (use == null) use = find(p, true);    // інакше тотем тіні
            if (use == null) return true;            // тотемів немає, смерть
            use.shrink(1);
            revive(p);
            return false;
        });
    }

    private static void revive(ServerPlayer p) {
        p.setHealth(1.0F);
        MinecraftServer s = ((ServerLevel) p.level()).getServer();
        String n = p.getName().getString();
        Store.cmd(s, "effect clear " + n);
        Store.cmd(s, "effect give " + n + " regeneration 45 1");
        Store.cmd(s, "effect give " + n + " absorption 5 1");
        Store.cmd(s, "effect give " + n + " fire_resistance 40 0");
        Store.cmd(s, "execute at " + n + " run particle totem_of_undying ~ ~1 ~ 0.4 0.6 0.4 0.3 60");
        Store.cmd(s, "execute at " + n + " run playsound item.totem.use player @a ~ ~ ~ 1 1");
    }

    /** Викликається щосекунди. */
    static void tickHolder(MinecraftServer s, ServerPlayer p) {
        if (shadow(p.getMainHandItem()) || shadow(p.getOffhandItem())) {
            String n = p.getName().getString();
            Store.cmd(s, "effect give " + n + " invisibility 3 0 true");
            Store.cmd(s, "effect give " + n + " speed 3 1 true");
        }
    }
}
