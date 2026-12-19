package ua.starter;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;

/**
 * Боронитель (Warden): його удари завдають на 25% менше шкоди і більше не ламають броню.
 * Спосіб: оригінальний удар скасовується і той самий удар завдається знову зі зменшеною шкодою,
 * а міцність броні на момент удару тимчасово обнуляється і потім повертається як була.
 */
final class WardenGuard {

    /** Скільки шкоди прибираємо (0.25 = мінус 25%). */
    static final float REDUCE = 0.25F;

    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static boolean inside;

    static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (inside) return true;
            if (!(entity instanceof ServerPlayer p)) return true;
            if (!(source.getEntity() instanceof Warden)) return true;

            ItemStack[] stacks = new ItemStack[ARMOR.length];
            int[] saved = new int[ARMOR.length];
            for (int i = 0; i < ARMOR.length; i++) {
                ItemStack s = p.getItemBySlot(ARMOR[i]);
                if (s != null && !s.isEmpty() && s.isDamageableItem()) {
                    stacks[i] = s;
                    saved[i] = s.getDamageValue();
                    s.setDamageValue(0);          // щоб предмет не міг зламатись під час удару
                }
            }
            inside = true;
            try {
                p.hurtServer((ServerLevel) p.level(), source, amount * (1.0F - REDUCE));
            } finally {
                inside = false;
                for (int i = 0; i < ARMOR.length; i++) {
                    if (stacks[i] != null) stacks[i].setDamageValue(saved[i]);
                }
            }
            return false;                          // оригінальний удар скасовано
        });
    }
}
