package com.elsilente.block;

import com.elsilente.entity.SombraDebilEntity;
import com.elsilente.item.LinternaSombrasItem;
import com.elsilente.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Guarda las cargas de la Linterna de Sombras cuando esta colocada en el suelo
 * y disipa Sombras Debiles que se acerquen, con la misma regla del haz:
 * si hay 2 o menos cerca se disipan (1 carga cada una); si hay 3 o mas, no.
 */
public class LinternaSombrasBlockEntity extends BlockEntity {

    private static final String TAG_CHARGES = "LinternaCargas";
    private static final int DISPEL_PERIOD = 20;
    private static final double DISPEL_RADIUS = 5.0D;
    private static final double COUNT_RADIUS = 8.0D;

    private int charges = LinternaSombrasItem.maxCharges();
    private int particleTimer = 40;
    private int dispelTimer = DISPEL_PERIOD;

    public LinternaSombrasBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LINTERNA_SOMBRAS.get(), pos, state);
    }

    public int getCharges() {
        return charges;
    }

    public void setCharges(int value) {
        this.charges = Math.max(0, Math.min(LinternaSombrasItem.maxCharges(), value));
        this.setChanged();
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(TAG_CHARGES)) {
            this.charges = Math.max(0, Math.min(LinternaSombrasItem.maxCharges(), tag.getInt(TAG_CHARGES)));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt(TAG_CHARGES, this.charges);
    }

    /** Humo tenue de brasa y disipacion de Sombras Debiles cercanas. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, LinternaSombrasBlockEntity be) {
        be.updateLitState();

        if (--be.particleTimer <= 0) {
            be.particleTimer = 40;
            if (be.charges > 0 && level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5D, pos.getY() + 0.8D,
                        pos.getZ() + 0.5D, 1, 0.05D, 0.05D, 0.05D, 0.005D);
            }
        }

        if (--be.dispelTimer <= 0) {
            be.dispelTimer = DISPEL_PERIOD;
            be.dispelNearbyShadows();
        }
    }

    /** Apaga la luz cuando se agotan las cargas. */
    private void updateLitState() {
        if (this.level == null) {
            return;
        }
        boolean lit = this.charges > 0;
        if (this.getBlockState().getValue(LinternaSombrasBlock.ENCENDIDA) != lit) {
            this.level.setBlock(this.worldPosition,
                    this.getBlockState().setValue(LinternaSombrasBlock.ENCENDIDA, lit), 3);
        }
    }

    private void dispelNearbyShadows() {
        if (this.charges <= 0 || !(this.level instanceof ServerLevel server)) {
            return;
        }
        List<SombraDebilEntity> nearby = server.getEntitiesOfClass(SombraDebilEntity.class,
                new AABB(this.worldPosition).inflate(COUNT_RADIUS),
                s -> s.isAlive() && !s.isMadreAdd());
        if (nearby.isEmpty()) {
            return;
        }
        List<SombraDebilEntity> close = server.getEntitiesOfClass(SombraDebilEntity.class,
                new AABB(this.worldPosition).inflate(DISPEL_RADIUS),
                s -> s.isAlive() && !s.isMadreAdd());
        if (close.isEmpty()) {
            return;
        }

        if (nearby.size() > 2) {
            // Demasiadas sombras: la luz debil no basta para disiparlas.
            if (server.getGameTime() % 60 == 0L) {
                server.playSound(null, this.worldPosition, SoundEvents.CANDLE_EXTINGUISH,
                        SoundSource.HOSTILE, 0.5F, 0.7F);
                server.sendParticles(ParticleTypes.SMOKE, this.worldPosition.getX() + 0.5D,
                        this.worldPosition.getY() + 0.8D, this.worldPosition.getZ() + 0.5D,
                        4, 0.2D, 0.2D, 0.2D, 0.01D);
            }
            return;
        }

        for (SombraDebilEntity sombra : close) {
            if (this.charges <= 0) {
                break;
            }
            sombra.dissipate();
            server.sendParticles(ParticleTypes.SOUL, sombra.getX(), sombra.getY() + 0.6D, sombra.getZ(),
                    6, 0.2D, 0.3D, 0.2D, 0.02D);
            this.setCharges(this.charges - 1);
        }
        server.playSound(null, this.worldPosition, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.HOSTILE, 0.6F, 1.6F);
    }
}
