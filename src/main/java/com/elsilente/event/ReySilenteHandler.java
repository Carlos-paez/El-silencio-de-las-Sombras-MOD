package com.elsilente.event;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.ElSilenteEntity;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * REY SILENTE (§16 de MEJORAS.md): el jefe del reino de las sombras.
 *
 * No es un mob nuevo: es un Silente Verdadero realzado (mas vida, dano y
 * velocidad; barra de jefe y nombre propio) para no duplicar modelo ni
 * animaciones de GeckoLib. Se invoca con un ritual in-game: en el reino,
 * clic derecho sobre una obsidiana llorona con un Corazon Silente en la mano.
 * Tambien puede surgir, rara vez, cuando la ceniza aprieta lejos de la Grieta
 * (ver {@link AshStormHandler}).
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class ReySilenteHandler {

    /** Distancia a la que no se permite invocar otro Rey si ya hay uno cerca. */
    private static final double BOSS_NEARBY_RADIUS = 128.0D;

    private ReySilenteHandler() {
    }

    /**
     * Ritual de invocacion: obsidiana llorona + Corazon Silente en el reino.
     * El Corazon se consume (salvo en creativo) y despierta al jefe.
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (level.isClientSide || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(level instanceof ServerLevel server) || server.dimension() != ReinoHandler.REINO) {
            return;
        }
        if (!event.getEntity().getItemInHand(InteractionHand.MAIN_HAND).is(ModItems.CORAZON_SILENTE.get())) {
            return;
        }
        if (!server.getBlockState(event.getPos()).is(Blocks.CRYING_OBSIDIAN)) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        if (bossNearby(server, event.getPos())) {
            player.displayClientMessage(Component.translatable("elsilente.message.boss.already")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
            event.setCanceled(true);
            return;
        }

        BlockPos spawnPos = findBossSpot(server, event.getPos());
        ElSilenteEntity boss = spawnBoss(server, spawnPos, player);
        if (boss == null) {
            return;
        }
        if (!player.getAbilities().invulnerable) {
            player.getItemInHand(InteractionHand.MAIN_HAND).shrink(1);
        }
        event.setCanceled(true);
    }

    /**
     * Crea y coloca al Rey Silente en {@code pos} persiguiendo a {@code target}.
     * Lo usa tanto el ritual como las tormentas de ceniza. Devuelve null si el
     * tipo de entidad no se pudo instanciar.
     */
    public static ElSilenteEntity spawnBoss(ServerLevel level, BlockPos pos, ServerPlayer target) {
        ElSilenteEntity boss = ModEntities.SILENTE_VERDADERO.get().create(level);
        if (boss == null) {
            return null;
        }
        boss.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        boss.setBoss(true);
        level.addFreshEntity(boss);
        if (target != null) {
            boss.startChase(target);
        }
        level.playSound(null, pos, ModSounds.UMBRAL_ROAR.get(), SoundSource.HOSTILE, 1.6F, 0.6F);
        level.playSound(null, pos, ModSounds.SCREAM.get(), SoundSource.HOSTILE, 1.4F, 0.8F);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5D, pos.getY() + 1.2D,
                pos.getZ() + 0.5D, 40, 0.6D, 1.0D, 0.6D, 0.03D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5D, pos.getY() + 1.0D,
                pos.getZ() + 0.5D, 30, 0.5D, 0.9D, 0.5D, 0.02D);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D) < 96.0D * 96.0D) {
                player.displayClientMessage(Component.translatable("elsilente.message.boss.summoned")
                        .withStyle(ChatFormatting.DARK_PURPLE), false);
            }
        }
        ElSilenteMod.LOGGER.info("[El Silente] Rey Silente despierta en {} (reino de sombras)", pos);
        return boss;
    }

    /** ¿Hay ya un Rey Silente vivo cerca de esta posicion? */
    public static boolean bossNearby(ServerLevel level, BlockPos pos) {
        List<ElSilenteEntity> nearby = level.getEntitiesOfClass(ElSilenteEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(BOSS_NEARBY_RADIUS));
        for (ElSilenteEntity entity : nearby) {
            if (entity.isBoss() && entity.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /** Columna solida y libre sobre la obsidiana, o la superficie mas cercana. */
    private static BlockPos findBossSpot(ServerLevel level, BlockPos origin) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos surface = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE,
                        origin.offset(dx, 0, dz));
                if (level.getBlockState(surface).isAir()
                        && level.getBlockState(surface.above()).isAir()
                        && level.getBlockState(surface.below()).isSolid()) {
                    return surface;
                }
            }
        }
        return origin.above();
    }
}
