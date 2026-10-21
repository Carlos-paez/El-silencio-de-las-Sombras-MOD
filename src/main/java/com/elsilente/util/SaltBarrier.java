package com.elsilente.util;

import com.elsilente.block.LineaSalBlock;
import com.elsilente.config.ElSilenteConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Radio de proteccion de la Linea de sal (§7 de MEJORAS.md).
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
public final class SaltBarrier {

    /** Desvio vertical maximo: la sal protege su planta y una mas arriba/abajo. */
    private static final double VERTICAL = 10.0D;

    private SaltBarrier() {
    }

    public static void add(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        SaltBarrierData data = dataOrNull(level);
        if (data != null && data.add(pos)) {
            data.setDirty();
        }
    }

    public static void remove(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        SaltBarrierData data = dataOrNull(level);
        if (data != null && data.remove(pos)) {
            data.setDirty();
        }
    }

    /** Consagra una sal (Circulo de sal) para que proteja mas radio. */
    public static boolean consecrate(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return false;
        }
        SaltBarrierData data = dataOrNull(level);
        if (data != null && data.consecrate(pos)) {
            data.setDirty();
            return true;
        }
        return false;
    }

    /** ¿Esta consagrada ya esta posicion de sal? */
    public static boolean isConsecrated(Level level, BlockPos pos) {
        SaltBarrierData data = dataOrNull(level);
        return data != null && data.isConsecrated(pos);
    }

    /**
     * ¿Está {@code pos} bajo el efecto de una Linea de sal viva?
     * Entradas obsoletas (bloque destruido) se purgan aquí.
     */
    public static boolean isProtected(Level level, BlockPos pos) {
        if (!ElSilenteConfig.COMMON.saltEnabled.get()) {
            return false;
        }
        SaltBarrierData data = dataOrNull(level);
        if (data == null || data.positions().isEmpty()) {
            return false;
        }
        double baseRadius = ElSilenteConfig.COMMON.saltRadius.get();
        double circleRadius = ElSilenteConfig.COMMON.saltCircleRadius.get();
        double px = pos.getX() + 0.5D;
        double py = pos.getY() + 0.5D;
        double pz = pos.getZ() + 0.5D;
        // Radio maximo posible (consagrada o no): sirve de filtro barato antes
        // de tocar el nivel, que es lo caro por cada intento de spawn.
        double maxRadiusSq = Math.max(baseRadius, circleRadius);
        maxRadiusSq *= maxRadiusSq;

        List<BlockPos> stale = null;
        for (BlockPos salt : data.positions()) {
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
                // El bloque ya no es sal: la entrada caduco.
                if (stale == null) {
                    stale = new ArrayList<>();
                }
                stale.add(salt);
                continue;
            }
            // 3) Comprobacion precisa con el radio real de esta sal.
            double radius = data.isConsecrated(salt) ? circleRadius : baseRadius;
            if (distSq <= radius * radius) {
                purgeAll(data, stale);
                return true;
            }
        }
        purgeAll(data, stale);
        return false;
    }

    private static void purgeAll(SaltBarrierData data, List<BlockPos> stale) {
        if (stale == null) {
            return;
        }
        for (BlockPos pos : stale) {
            data.purge(pos);
        }
        data.setDirty();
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
