package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * AURA DE CALMA DEL INCIENSO (defensa nueva): mientras dura, El Silente no
 * inicia ni mantiene una persecucion contra el jugador aromatizado y las
 * emboscadas se suspenden. Estado de sesion (no necesita persistir: es un
 * efecto temporal de segundos).
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class IncenseHandler {

    /** Duracion del aura (ticks): 30 s. */
    public static final int DURATION_TICKS = 600;

    private static final Map<UUID, Long> CALM_UNTIL = new HashMap<>();

    private IncenseHandler() {
    }

    /** Aromatiza al jugador durante {@link #DURATION_TICKS}. */
    public static void calm(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        CALM_UNTIL.put(player.getUUID(), level.getGameTime() + DURATION_TICKS);
    }

    /** ¿El jugador esta bajo el aura de calma ahora mismo? */
    public static boolean isCalm(Player player) {
        Long until = CALM_UNTIL.get(player.getUUID());
        if (until == null) {
            return false;
        }
        if (player.level().getGameTime() >= until) {
            CALM_UNTIL.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /** Limpia el aura al cerrar sesion. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        CALM_UNTIL.remove(event.getEntity().getUUID());
    }

    /** Vacia el estado al parar el servidor. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        CALM_UNTIL.clear();
    }
}
