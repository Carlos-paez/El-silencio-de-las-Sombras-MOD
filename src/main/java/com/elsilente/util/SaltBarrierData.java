package com.elsilente.util;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/**
 * Datos persistentes de la Linea de sal (Bug 3 de REVISION.md).
 *
 * Guarda, por dimension, las posiciones con Linea de sal colocada. Al vivir en
 * el {@code DimensionDataStorage} del {@link net.minecraft.server.level.ServerLevel},
 * la proteccion sobrevive a recargas de mundo y reinicios del servidor: antes
 * se registraba solo en memoria y se perdia (los chunks ya cargados no vuelven
 * a disparar {@code onPlace}).
 */
public class SaltBarrierData extends SavedData {

    /** Nombre del archivo de datos ({@code data/elsilente_salt_barrier.dat}). */
    public static final String DATA_NAME = "elsilente_salt_barrier";

    private static final String TAG_POSITIONS = "positions";

    private final Set<BlockPos> positions = new HashSet<>();

    public SaltBarrierData() {
    }

    public static SaltBarrierData load(CompoundTag tag) {
        SaltBarrierData data = new SaltBarrierData();
        for (long packed : tag.getLongArray(TAG_POSITIONS)) {
            data.positions.add(BlockPos.of(packed));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLongArray(TAG_POSITIONS, this.positions.stream().mapToLong(BlockPos::asLong).toArray());
        return tag;
    }

    /** @return true si la posicion era nueva (y por tanto hay que marcar sucio). */
    public boolean add(BlockPos pos) {
        return this.positions.add(pos.immutable());
    }

    /** @return true si la posicion existia (y por tanto hay que marcar sucio). */
    public boolean remove(BlockPos pos) {
        return this.positions.remove(pos);
    }

    public Set<BlockPos> positions() {
        return this.positions;
    }
}
