package com.elsilente.util;

import com.elsilente.ElSilenteMod;
import com.elsilente.block.LineaSalBlock;
import com.elsilente.config.ElSilenteConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Radio de proteccion de la Linea de sal (��7 de MEJORAS.md).
 *
 * Un bloque de Linea de sal protege un radio de 12 bloques frente al spawn
 * NATURAL de Sombras (no detiene emboscadas, invocaciones ni huevos). Las
 * posiciones se registran desde los hooks onPlace/onRemove del propio bloque y
 * se guardan en un {@link SaltBarrierData} persistente por dimension: asi la
 * proteccion sobrevive a recargas de mundo y reinicios (Bug 3 de REVISION.md).
 *
 * CIRCULO DE SAL (defensa nueva): una sal CONSAGRADA (clic derecho con un
 * Corazon Silente, ver {@code SaltCircleHandler}) protege un radio mayor
 * ({@code defenses.saltCircleRadius}). Las entradas caducas (bloque destruido)
 * se purgan con pereza en cada consulta.
 */
@Mod.EventBusSubscriber(modid = ElSilenteMod.MODID)
public final class SaltBarrier {

    /** Desvio vertical maximo: la sal protege su planta y una mas arriba/abajo. */
    private static final double VERTICAL = 10.0D;

    /**
     * Indice espacial transitorio por dimension (chunk -> posiciones). Se deriva
     * de SaltBarrierData y se mantiene en sincronía en add/remove/purge.
     */
    private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> INDEX = new HashMap<>();
    private static final Map<ResourceKey<Level>, Integer> INDEX_SIZE = new HashMap<>();

    private SaltBarrier() {
    }

    private static long chunkKey(BlockPos pos) {
        return ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static Map<Long, Set<BlockPos>> indexFor(ServerLevel level, SaltBarrierData data) {
        ResourceKey<Level> dim = level.dimension();
        Map<Long, Set<BlockPos>> idx = INDEX.get(dim);
        Integer known = INDEX_SIZE.get(dim);
        if (idx == null || known == null || known != data.positions().size()) {
            idx = new HashMap<>();
            for (BlockPos pos : data.positions()) {
                idx.computeIfAbsent(chunkKey(pos), k -> new HashSet<>()).add(pos);
            }
            INDEX.put(dim, idx);
            INDEX_SIZE.put(dim, data.positions().size());
        }
        return idx;
    }

    private static void indexAdd(ServerLevel level, BlockPos pos) {
        Map<Long, Set<BlockPos>> idx = INDEX.get(level.dimension());
        if (idx != null) {
            idx.computeIfAbsent(chunkKey(pos), k -> new HashSet<>()).add(pos.immutable());
            INDEX_SIZE.put(level.dimension(), INDEX_SIZE.getOrDefault(level.dimension(), 0) + 1);
        } else {
            // Sin indice construido: se reconstruira en el proximo acceso.
            INDEX_SIZE.remove(level.dimension());
        }
    }

    private static void indexRemove(ServerLevel level, BlockPos pos) {
        Map<Long, Set<BlockPos>> idx = INDEX.get(level.dimension());
        if (idx != null) {
            long key = chunkKey(pos);
            Set<BlockPos> set = idx.get(key);
            if (set != null) {
                set.remove(pos);
                if (set.isEmpty()) {
                    idx.remove(key);
                }
            }
            INDEX_SIZE.put(level.dimension(), Math.max(0, INDEX_SIZE.getOrDefault(level.dimension(), 1) - 1));
        } else {
            INDEX_SIZE.remove(level.dimension());
        }
    }

    public static void add(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        SaltBarrierData data = dataOrNull(server);
        if (data != null && data.add(pos)) {
            indexAdd(server, pos.immutable());
            data.setDirty();
        }
    }

    public static void remove(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        SaltBarrierData data = dataOrNull(server);
        if (data != null && data.remove(pos)) {
            indexRemove(server, pos);
            data.setDirty();
        }
    }

    /** Consagra una sal (Circulo de sal) para que proteja mas radio. */
    public static boolean consecrate(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        SaltBarrierData data = dataOrNull(server);
        if (data != null && data.consecrate(pos)) {
            data.setDirty();
            return true;
        }
        return false;
    }

    /** ��Esta consagrada ya esta posicion de sal? */
    public static boolean isConsecrated(Level level, BlockPos pos) {
        SaltBarrierData data = dataOrNull(level);
        return data != null && data.isConsecrated(pos);
    }

    /**
     * ��Esta {@code pos} bajo el efecto de una Linea de sal viva?
     * Entradas obsoletas (bloque destruido) se purgan aqui.
     */
    public static boolean isProtected(Level level, BlockPos pos) {
        if (!ElSilenteConfig.COMMON.saltEnabled.get()) {
            return false;
        }
        if (!(level instanceof ServerLevel server)) {
            return false;
        }
        SaltBarrierData data = dataOrNull(server);
        if (data == null || data.positions().isEmpty()) {
            return false;
        }
        double baseRadius = ElSilenteConfig.COMMON.saltRadius.get();
        double circleRadius = ElSilenteConfig.COMMON.saltCircleRadius.get();
        double px = pos.getX() + 0.5D;
        double py = pos.getY() + 0.5D;
        double pz = pos.getZ() + 0.5D;
        double maxRadius = Math.max(baseRadius, circleRadius);
        double maxRadiusSq = maxRadius * maxRadius;

        int minCx = (pos.getX() - (int) Math.ceil(maxRadius)) >> 4;
        int maxCx = (pos.getX() + (int) Math.ceil(maxRadius)) >> 4;
        int minCz = (pos.getZ() - (int) Math.ceil(maxRadius)) >> 4;
        int maxCz = (pos.getZ() + (int) Math.ceil(maxRadius)) >> 4;

        Map<Long, Set<BlockPos>> idx = indexFor(server, data);
        List<BlockPos> stale = null;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                Set<BlockPos> set = idx.get(ChunkPos.asLong(cx, cz));
                if (set == null || set.isEmpty()) {
                    continue;
                }
                for (BlockPos salt : set) {
                    // 1) Filtro barato: distancia de plano y vertical, sin leer el nivel.
                    double dy = Math.abs(py - (salt.getY() + 0.5D));
                    if (dy > VERTICAL) {
                        continue;
                    }
                    double dx = px - (salt.getX() + 0.5D);
                    double dz = pz - (salt.getZ() + 0.5D);
                    double distSq = dx * dx + dz * dz;
                    if (distSq > maxRadiusSq) {
                        continue;
                    }
                    // 2) Solo quien supera el filtro paga el lookup de chunk y bloque.
                    if (!level.isLoaded(salt)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(salt);
                    if (!(state.getBlock() instanceof LineaSalBlock)) {
                        if (stale == null) {
                            stale = new ArrayList<>();
                        }
                        stale.add(salt);
                        continue;
                    }
                    // 3) Comprobacion precisa con el radio real de esta sal.
                    double radius = data.isConsecrated(salt) ? circleRadius : baseRadius;
                    if (distSq <= radius * radius) {
                        purgeAll(data, stale, server);
                        return true;
                    }
                }
            }
        }
        purgeAll(data, stale, server);
        return false;
    }

    private static void purgeAll(SaltBarrierData data, List<BlockPos> stale, ServerLevel level) {
        if (stale == null) {
            return;
        }
        for (BlockPos pos : stale) {
            data.purge(pos);
            indexRemove(level, pos);
        }
        data.setDirty();
    }

    /** Limpia el indice transitorio (parada de servidor/cambio de mundo). */
    public static void clearIndex() {
        INDEX.clear();
        INDEX_SIZE.clear();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        clearIndex();
    }

    /** Datos persistentes de la dimension, o null en el lado cliente. */
    private static SaltBarrierData dataOrNull(Level level) {
        if (!(level instanceof ServerLevel server)) {
            return null;
        }
        return server.getDataStorage().computeIfAbsent(
                SaltBarrierData::load, SaltBarrierData::new, SaltBarrierData.DATA_NAME);
    }
}
