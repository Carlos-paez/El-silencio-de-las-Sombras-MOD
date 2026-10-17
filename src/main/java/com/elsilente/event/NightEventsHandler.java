package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * EVENTOS DE NOCHE: da ritmo a la escalada del terror con dos noches especiales
 * recurrentes, anunciadas de forma sutil al caer la noche.
 *
 *  - NOCHE DE VIGILIA (cada luna llena): el velo se adelgaza. Las emboscadas son
 *    el doble de probables y todo susurra un poco mas.
 *  - NOCHE DE COSECHA (cada {@code events.harvestNightPeriodDays} dias): El
 *    Silente cobra con hambre. Emboscadas x3 y el robo se lleva DOS objetos.
 *
 * El evento es por dimension y se anuncia una sola vez por noche. Desactivable
 * con {@code events.nightEventsEnabled}.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class NightEventsHandler {

    /** Noches especiales. */
    public enum Night {
        NONE,
        VIGILIA,
        COSECHA
    }

    /** Ultimo dia anunciado por dimension (para no repetir el aviso). */
    private static final Map<ResourceKey<Level>, Long> ANNOUNCED = new HashMap<>();

    /** Multiplicador de probabilidad de emboscada durante una Noche de Vigilia. */
    public static final float VIGILIA_AMBUSH_MULT = 2.0F;
    /** Multiplicador de probabilidad de emboscada durante una Noche de Cosecha. */
    public static final float COSECHA_AMBUSH_MULT = 3.0F;

    private NightEventsHandler() {
    }

    /** Noche especial activa en este nivel (o {@link Night#NONE}). */
    public static Night current(Level level) {
        if (!ElSilenteConfig.COMMON.nightEventsEnabled.get() || !level.isNight()) {
            return Night.NONE;
        }
        long day = level.getDayTime() / 24000L;
        // La primera noche (dia 0) queda tranquila para el arranque de partida.
        if (day <= 0L) {
            return Night.NONE;
        }
        // Luna llena (fase 0) -> Vigilia.
        if (level.getMoonPhase() == 0) {
            return Night.VIGILIA;
        }
        long period = Math.max(1, ElSilenteConfig.COMMON.harvestNightPeriodDays.get());
        if (day % period == 0L) {
            return Night.COSECHA;
        }
        return Night.NONE;
    }

    /** Multiplicador de emboscada segun la noche activa. */
    public static float ambushMultiplier(Level level) {
        return switch (current(level)) {
            case VIGILIA -> VIGILIA_AMBUSH_MULT;
            case COSECHA -> COSECHA_AMBUSH_MULT;
            default -> 1.0F;
        };
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !ElSilenteConfig.COMMON.nightEventsEnabled.get()) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (!level.isNight()) {
                continue;
            }
            Night night = current(level);
            if (night == Night.NONE) {
                continue;
            }
            long day = level.getDayTime() / 24000L;
            Long last = ANNOUNCED.get(level.dimension());
            if (last != null && last == day) {
                continue;
            }
            ANNOUNCED.put(level.dimension(), day);
            announce(level, night);
        }
    }

    /** Limpia los avisos al parar el servidor (evita estado entre mundos). */
    @SubscribeEvent
    public static void onServerStopping(net.minecraftforge.event.server.ServerStoppingEvent event) {
        ANNOUNCED.clear();
    }

    private static void announce(ServerLevel level, Night night) {
        boolean vigilia = night == Night.VIGILIA;
        Component message = Component.translatable(vigilia
                        ? "elsilente.night.vigilia"
                        : "elsilente.night.cosecha")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC);
        for (ServerPlayer player : level.players()) {
            player.displayClientMessage(message, false);
            player.playNotifySound(vigilia ? ModSounds.WHISPER.get() : ModSounds.NIGHTMARE.get(),
                    SoundSource.AMBIENT, 0.6F, vigilia ? 0.8F : 0.6F);
        }
    }
}
