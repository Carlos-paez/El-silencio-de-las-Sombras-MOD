package com.elsilente.block;

import com.elsilente.ElSilenteMod;
import com.elsilente.entity.SombraDebilEntity;
import com.elsilente.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Trofeo del Umbral: bloque-trofeo que emite particulas negras y repele
 * (disipa) cualquier Sombra Debil en un radio de 20 bloques.
 *
 * Ademas registra sus posiciones para la ZONA SEGURA (§14): El Silente no
 * entra en un radio de 12 bloques alrededor de un trofeo (ver
 * {@link #findNearby}).
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public class TrofeoUmbralBlockEntity extends BlockEntity {

    private static final int PERIODO = 20;

    /** Posiciones de trofeo por dimension, indexadas por chunk (zona segura). */
    private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> TROPHIES = new HashMap<>();

    private int pulseTimer = PERIODO;

    public TrofeoUmbralBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TROFEO_UMBRAL.get(), pos, state);
    }

    // -------------------------------------------------------------------------
    // Zona segura: registro de trofeos (hooks onPlace/onRemove del bloque).
    // -------------------------------------------------------------------------

    private static long chunkKey(BlockPos pos) {
        return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static Map<Long, Set<BlockPos>> byChunk(Level level) {
        return TROPHIES.computeIfAbsent(level.dimension(), k -> new HashMap<>());
    }

    public static void track(Level level, BlockPos pos) {
        BlockPos imm = pos.immutable();
        byChunk(level).computeIfAbsent(chunkKey(imm), k -> new HashSet<>()).add(imm);
    }

    public static void untrack(Level level, BlockPos pos) {
        Map<Long, Set<BlockPos>> chunks = TROPHIES.get(level.dimension());
        if (chunks == null) {
            return;
        }
        long key = chunkKey(pos);
        Set<BlockPos> set = chunks.get(key);
        if (set != null) {
            set.remove(pos);
            if (set.isEmpty()) {
                chunks.remove(key);
            }
        }
    }

    /**
     * Trofeo vivo mas cercano a {@code origin} dentro de {@code radius}, o
     * null. Entradas obsoletas (trofeo destruido) se purgan con pereza.
     * Indexado por chunk para evitar escanear todos los trofeos de la dimension.
     */
    public static BlockPos findNearby(Level level, BlockPos origin, double radius) {
        Map<Long, Set<BlockPos>> chunks = TROPHIES.get(level.dimension());
        if (chunks == null || chunks.isEmpty()) {
            return null;
        }
        double r2 = radius * radius;
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        int minCx = (origin.getX() - (int) Math.ceil(radius)) >> 4;
        int maxCx = (origin.getX() + (int) Math.ceil(radius)) >> 4;
        int minCz = (origin.getZ() - (int) Math.ceil(radius)) >> 4;
        int maxCz = (origin.getZ() + (int) Math.ceil(radius)) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                Set<BlockPos> set = chunks.get(ChunkPos.asLong(cx, cz));
                if (set == null || set.isEmpty()) {
                    continue;
                }
                Iterator<BlockPos> iterator = set.iterator();
                while (iterator.hasNext()) {
                    BlockPos trophy = iterator.next();
                    if (!level.isLoaded(trophy)) {
                        continue;
                    }
                    if (!(level.getBlockState(trophy).getBlock() instanceof TrofeoUmbralBlock)) {
                        iterator.remove();
                        continue;
                    }
                    double dist = origin.distSqr(trophy);
                    if (dist <= r2 && dist < bestDist) {
                        bestDist = dist;
                        best = trophy;
                    }
                }
                if (set.isEmpty()) {
                    chunks.remove(ChunkPos.asLong(cx, cz));
                }
            }
        }
        return best;
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        TROPHIES.clear();
    }

    /**
     * Reconstruye el registro al cargar un chunk: los trofeos ya existentes
     * (partida recargada, chunks que vuelven a entrar en rango) no disparan
     * onPlace, por lo que su zona segura se restaura aqui. Sin esto, un trofeo
     * dejaba de proteger al recargar el mundo (Bug 3 de REVISION.md).
     */
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (blockEntity instanceof TrofeoUmbralBlockEntity) {
                track(level, blockEntity.getBlockPos());
            }
        }
    }

    /** Retira el registro de un chunk que se descarga (evita entradas huerfanas). */
    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Map<Long, Set<BlockPos>> chunks = TROPHIES.get(level.dimension());
        if (chunks == null || chunks.isEmpty()) {
            return;
        }
        ChunkPos chunk = event.getChunk().getPos();
        chunks.remove(chunk.toLong());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TrofeoUmbralBlockEntity be) {
        if (--be.pulseTimer > 0) {
            return;
        }
        be.pulseTimer = PERIODO;

        if (level instanceof ServerLevel server) {
            // Particulas negras alrededor del trofeo.
            server.sendParticles(ParticleTypes.ASH, pos.getX() + 0.5D, pos.getY() + 0.8D,
                    pos.getZ() + 0.5D, 6, 0.35D, 0.35D, 0.35D, 0.0D);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5D, pos.getY() + 0.6D,
                    pos.getZ() + 0.5D, 2, 0.2D, 0.2D, 0.2D, 0.01D);

            // Ninguna Sombra Debil puede vivir cerca del trofeo.
            int radius = com.elsilente.config.ElSilenteConfig.COMMON.trophyRepelRadius.get();
            for (SombraDebilEntity sombra : server.getEntitiesOfClass(SombraDebilEntity.class,
                    new net.minecraft.world.phys.AABB(pos).inflate(radius))) {
                sombra.dissipate();
            }
        }
    }
}
