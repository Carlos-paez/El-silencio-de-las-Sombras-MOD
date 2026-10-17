package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.ElSilenteEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * SISTEMA DE NEMESIS (§ nuevo): El Silente recuerda al jugador entre sesiones.
 *
 * Un medidor de "rencor" (0-100) por jugador, guardado en su persistentData
 * (sobrevive a reinicios y viaja con el mundo), sube cuando El Silente te caza
 * y baja cuando lo derrotas:
 *
 *  - Te mata y te roba el botin   +15
 *  - Te embosca                   +5
 *  - Despiertas con una pesadilla +5
 *  - Derrotas a El Silente        -20
 *  - Derrótalo en su reino        -40 (Silente Verdadero)
 *
 * Efectos: mas probabilidad de emboscada (hasta +50 %) y, a partir de
 * {@link #MARK_THRESHOLD}, El Silente aparece "marcado": mas rapido e
 * insensible a la mirada (solo la luz, el agua o la distancia lo retiran).
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class NemesisHandler {

    public static final int MAX = 100;
    /** A partir de este rencor El Silente acecha "marcado". */
    public static final int MARK_THRESHOLD = 75;

    private static final String TAG_GRUDGE = "ElSilenteRencor";

    private NemesisHandler() {
    }

    /** Rencor actual (0-100) del jugador. */
    public static int getGrudge(Player player) {
        CompoundTag data = player.getPersistentData();
        return Math.max(0, Math.min(MAX, data.getInt(TAG_GRUDGE)));
    }

    /** Fraccion 0..1, para modular probabilidades. */
    public static float fraction(Player player) {
        return getGrudge(player) / (float) MAX;
    }

    /** ¿El Silente ha marcado ya a este jugador? */
    public static boolean isMarked(Player player) {
        return getGrudge(player) >= MARK_THRESHOLD;
    }

    /** Sube el rencor; avisa una sola vez al cruzar el umbral de marca. */
    public static void raise(Player player, int amount) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        int before = getGrudge(player);
        int after = Math.min(MAX, before + amount);
        if (after == before) {
            return;
        }
        serverPlayer.getPersistentData().putInt(TAG_GRUDGE, after);
        if (before < MARK_THRESHOLD && after >= MARK_THRESHOLD) {
            serverPlayer.displayClientMessage(
                    Component.translatable("elsilente.message.nemesis.marked")
                            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC),
                    false);
        }
    }

    /** Baja el rencor (derrotar a El Silente lo calma). */
    public static void lower(Player player, int amount) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        int value = Math.max(0, getGrudge(player) - amount);
        serverPlayer.getPersistentData().putInt(TAG_GRUDGE, value);
    }

    /** Derrotar a El Silente (o al Verdadero del reino) calma su rencor. */
    @SubscribeEvent
    public static void onElSilenteDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ElSilenteEntity silente)) {
            return;
        }
        Entity killer = event.getSource().getEntity();
        if (killer instanceof ServerPlayer player) {
            lower(player, silente.isRealmVariant() ? 40 : 20);
        }
    }
}
