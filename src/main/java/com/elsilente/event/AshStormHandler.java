package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.entity.ElSilenteEntity;
import com.elsilente.registry.ModEntities;
import com.elsilente.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * TORMENTA DE CENIZA (§16 de MEJORAS.md): evento del reino de las sombras.
 *
 * Cada cierto tiempo la ceniza se levanta sobre el jugador: se oscurece la
 * vista, suena el lamento del desierto y un Silente Verdadero aparece a cazar.
 * La frecuencia y la dureza escalan con la DISTANCIA a la Grieta de vuelta
 * (idea 4): pegado al portal apenas pasa nada; adentrado en la ceniza, las
 * tormentas se encadenan y de vez en cuando despiertan a un Rey Silente.
 *
 * El reloj es por jugador, asi que varios exploradores no comparten el ritmo.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class AshStormHandler {

    /** Proximo instante de tormenta por jugador. */
    private static final Map<UUID, Long> NEXT_STORM = new HashMap<>();

    /** Probabilidad (por tormenta) de que, ya lejos, surja un Rey Silente. */
    private static final float BOSS_CHANCE = 0.18F;

    private AshStormHandler() {
    }

    /** Descarta el reloj de tormenta de un jugador al cerrar sesion. */
    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        NEXT_STORM.remove(event.getEntity().getUUID());
    }

    /** Vacia los relojes de tormenta al parar el servidor. */
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        NEXT_STORM.clear();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!ElSilenteConfig.COMMON.realmAshStorm.get()) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel reino = server.getLevel(ReinoHandler.REINO);
        if (reino == null) {
            return;
        }
        long base = ElSilenteConfig.COMMON.realmAshStormPeriodTicks.get().longValue();
        int pressureRadius = ElSilenteConfig.COMMON.realmPressureRadius.get();
        long now = reino.getGameTime();

        for (ServerPlayer player : reino.players()) {
            if (player.isSpectator() || player.isCreative()) {
                continue;
            }
            // El incienso de calma aduerme tambien la ceniza.
            if (IncenseHandler.isCalm(player)) {
                continue;
            }
            long next = NEXT_STORM.computeIfAbsent(player.getUUID(),
                    k -> now + base / 2L + player.getRandom().nextInt((int) Math.max(1L, base)));
            if (now < next) {
                continue;
            }

            // Presion por distancia: 0 junto a la Grieta, 1 a partir del umbral.
            float pressure = pressure(player, pressureRadius);
            // Cuanto mas lejos, mas seguido: del 100 % (cerca) al 35 % (lejos).
            long period = (long) (base * (1.0D - 0.65D * pressure));
            NEXT_STORM.put(player.getUUID(),
                    now + period + player.getRandom().nextInt((int) Math.max(1L, period / 2L)));

            unleash(reino, player, pressure);
        }
    }

    /** Distancia normalizada a la Grieta de vuelta (0 = encima, 1 = en el limite). */
    private static float pressure(ServerPlayer player, int radius) {
        BlockPos portal = ReinoHandler.realmPortalPos(player);
        if (portal == null) {
            // Sin portal conocido se asume que esta adentrado: aprieta.
            return 1.0F;
        }
        double dist = Math.sqrt(player.distanceToSqr(portal.getX() + 0.5D, portal.getY() + 0.5D, portal.getZ() + 0.5D));
        return (float) Math.max(0.0D, Math.min(1.0D, dist / radius));
    }

    /** Lanza la tormenta sobre un jugador con la presion dada. */
    private static void unleash(ServerLevel level, ServerPlayer player, float pressure) {
        // 1. La ceniza ciega: velo de oscuridad breve.
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 140, 0, false, false, false));

        level.playSound(null, player.blockPosition(), ModSounds.CAVE_DREAD.get(), SoundSource.AMBIENT, 1.1F, 0.7F);
        level.playSound(null, player.blockPosition(), ModSounds.CLAWS.get(), SoundSource.HOSTILE, 0.8F, 1.2F);
        level.sendParticles(ParticleTypes.ASH, player.getX(), player.getY() + 1.2D, player.getZ(),
                80, 6.0D, 1.5D, 6.0D, 0.02D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0D, player.getZ(),
                24, 4.0D, 1.0D, 4.0D, 0.01D);
        player.displayClientMessage(Component.translatable("elsilente.message.ashstorm")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), true);

        BlockPos pos = findStormSpot(level, player);
        if (pos == null) {
            return;
        }

        // 2. Lejos y con suerte: el jefe sale de la ceniza.
        boolean wantBoss = pressure >= 0.75F
                && player.getRandom().nextFloat() < BOSS_CHANCE * pressure
                && !ReySilenteHandler.bossNearby(level, pos);
        if (wantBoss) {
            ReySilenteHandler.spawnBoss(level, pos, player);
            return;
        }

        // 3. Lo normal: un Silente Verdadero a la caza.
        ElSilenteEntity hunter = ModEntities.SILENTE_VERDADERO.get().create(level);
        if (hunter == null) {
            return;
        }
        hunter.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D,
                player.getYRot(), 0.0F);
        level.addFreshEntity(hunter);
        hunter.startChase(player);
        level.playSound(null, pos, ModSounds.SCREAM.get(), SoundSource.HOSTILE, 1.3F, 0.9F);
    }

    /** Punto solido y libre cerca del jugador; ignora la luz (la tormenta ya esconde). */
    private static BlockPos findStormSpot(ServerLevel level, ServerPlayer player) {
        for (int i = 0; i < 40; i++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2.0D;
            int dist = 12 + level.getRandom().nextInt(11);
            int dx = (int) Math.round(Math.cos(angle) * dist);
            int dz = (int) Math.round(Math.sin(angle) * dist);
            BlockPos surface = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                    player.blockPosition().offset(dx, 0, dz));
            if (level.getBlockState(surface).isAir()
                    && level.getBlockState(surface.above()).isAir()
                    && level.getBlockState(surface.below()).isSolid()) {
                return surface;
            }
        }
        return null;
    }
}
