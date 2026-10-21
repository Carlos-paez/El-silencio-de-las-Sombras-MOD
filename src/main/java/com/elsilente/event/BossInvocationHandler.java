package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.entity.CeladorEntity;
import com.elsilente.entity.MadreCenizasEntity;
import com.elsilente.registry.ModEntities;
import com.elsilente.registry.ModItems;
import com.elsilente.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * JEFES DEL REINO (§17 de MEJORAS.md): El Celador y La Madre de Cenizas.
 *
 * Aparicion (D1): invocacion de respaldo en el reino, con Corazon Silente en
 * la mano sobre un bloque tematico:
 *  - El Celador        -> Arena de almas (soul_sand).
 *  - La Madre de Cenizas -> Bloque de magma (ceniza incandescente).
 *
 * No aparecen jamas de forma natural (spawn placement anti-NATURAL). El
 * Corazon Silente se consume al invocar (salvo en creativo).
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class BossInvocationHandler {

    /** Distancia a la que no se permite invocar si ya hay un jefe del reino cerca. */
    private static final double BOSS_NEARBY_RADIUS = 96.0D;

    private BossInvocationHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (level.isClientSide || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(level instanceof ServerLevel server) || server.dimension() != ReinoHandler.REINO) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.getItemInHand(InteractionHand.MAIN_HAND).is(ModItems.CORAZON_SILENTE.get())) {
            return;
        }

        BlockPos clicked = event.getPos();
        boolean isSoul = server.getBlockState(clicked).is(Blocks.SOUL_SAND)
                || server.getBlockState(clicked).is(Blocks.SOUL_SOIL);
        boolean isMagma = server.getBlockState(clicked).is(Blocks.MAGMA_BLOCK);
        if (!isSoul && !isMagma) {
            return;
        }

        if (!ElSilenteConfig.COMMON.realmBossesEnabled.get()) {
            return;
        }

        if (bossNearby(server, clicked)) {
            player.displayClientMessage(Component.translatable("elsilente.message.reinoboss.already")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
            event.setCanceled(true);
            return;
        }

        Mob boss;
        String summonKey;
        if (isSoul) {
            boss = ModEntities.CELADOR.get().create(server);
            summonKey = "elsilente.message.reinoboss.celador";
        } else {
            boss = ModEntities.MADRE_CENIZAS.get().create(server);
            summonKey = "elsilente.message.reinoboss.madre";
        }
        if (boss == null) {
            return;
        }

        BlockPos spawnPos = findBossSpot(server, clicked, player);
        boss.moveTo(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D,
                server.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.setPersistenceRequired();
        // Escalado de dificultad via config (realmBossesHealthScale).
        double healthScale = ElSilenteConfig.COMMON.realmBossesHealthScale.get();
        if (healthScale != 1.0D && boss.getAttribute(Attributes.MAX_HEALTH) != null) {
            boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(
                    boss.getAttribute(Attributes.MAX_HEALTH).getBaseValue() * healthScale);
            boss.setHealth(boss.getMaxHealth());
        }
        server.addFreshEntity(boss);
        // Fija al jugador como objetivo inicial.
        if (boss instanceof CeladorEntity celador) {
            celador.setTarget(player);
        } else if (boss instanceof MadreCenizasEntity madre) {
            madre.setTarget(player);
        }

        server.playSound(null, spawnPos, isSoul ? ModSounds.CELADOR_ROAR.get() : ModSounds.MADRE_ROAR.get(),
                SoundSource.HOSTILE, 1.5F, 0.7F);
        server.sendParticles(ParticleTypes.LARGE_SMOKE, spawnPos.getX() + 0.5D, spawnPos.getY() + 1.0D,
                spawnPos.getZ() + 0.5D, 40, 0.6D, 1.0D, 0.6D, 0.03D);
        server.sendParticles(ParticleTypes.SOUL, spawnPos.getX() + 0.5D, spawnPos.getY() + 1.2D,
                spawnPos.getZ() + 0.5D, 30, 0.5D, 0.9D, 0.5D, 0.02D);
        Component summonMessage = Component.translatable(summonKey)
                .withStyle(ChatFormatting.DARK_PURPLE);
        for (ServerPlayer nearby : server.players()) {
            if (nearby.distanceToSqr(spawnPos.getX() + 0.5D, spawnPos.getY(), spawnPos.getZ() + 0.5D)
                    < 96.0D * 96.0D) {
                nearby.displayClientMessage(summonMessage, false);
            }
        }

        if (!player.getAbilities().invulnerable) {
            player.getItemInHand(InteractionHand.MAIN_HAND).shrink(1);
        }
        ElSilenteMod.LOGGER.info("[El Silente] Jefe del reino invocado en {} ({})", spawnPos,
                isSoul ? "celador" : "madre_cenizas");
        event.setCanceled(true);
    }

    /** ¿Hay ya un jefe del reino vivo cerca de esta posicion? */
    private static boolean bossNearby(ServerLevel level, BlockPos pos) {
        boolean celador = !level.getEntitiesOfClass(CeladorEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(BOSS_NEARBY_RADIUS)).isEmpty();
        boolean madre = !level.getEntitiesOfClass(MadreCenizasEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(BOSS_NEARBY_RADIUS)).isEmpty();
        return celador || madre;
    }

    /**
     * Columna solida y libre mas cercana al altar, empezando por el propio
     * altar (el jefe nace en el centro de la arena). Se descartan las columnas
     * pegadas al jugador para no materializarlo encima de el.
     */
    private static BlockPos findBossSpot(ServerLevel level, BlockPos origin, ServerPlayer player) {
        for (int radius = 0; radius <= 3; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    BlockPos surface = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                            origin.offset(dx, 0, dz));
                    if (!level.getBlockState(surface).isAir()
                            || !level.getBlockState(surface.above()).isAir()
                            || !level.getBlockState(surface.below()).isSolid()) {
                        continue;
                    }
                    double dxToPlayer = player.getX() - (surface.getX() + 0.5D);
                    double dzToPlayer = player.getZ() - (surface.getZ() + 0.5D);
                    if (dxToPlayer * dxToPlayer + dzToPlayer * dzToPlayer < 2.25D) {
                        continue;
                    }
                    return surface;
                }
            }
        }
        return origin.above();
    }
}
