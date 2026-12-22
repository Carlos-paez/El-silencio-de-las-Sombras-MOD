package com.elsilente.entity;

import com.elsilente.config.ElSilenteConfig;
import com.elsilente.network.ModNetwork;
import com.elsilente.network.NightmareFlashPacket;
import com.elsilente.registry.ModEntities;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import com.elsilente.registry.ModItems;
import com.elsilente.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * SOMBRA DEBIL.
 *
 * Entidad NEUTRAL (hereda de Mob, NO de Monster: si fuera Monster bloquearia el
 * sueno del jugador, que es justo lo que la mecanica de pesadilla necesita).
 *
 * Reglas:
 *  - Spawn natural en zonas con luz <= 7, entre 16 y 48 bloques del jugador y
 *    fuera de su cono de mirada; maximo 6 por jugador.
 *  - Solo ataca si el jugador esta a menos de 8 bloques: 1 corazon (2 HP) cada
 *    3 segundos (60 ticks).
 *  - Invulnerable a todo salvo el arma simbolica (elsilente:simbolo_alba) y
 *    el Sabueso de las Sombras, que las caza. Excepcion: las que invoca La
 *    Madre de Cenizas son mortales con cualquier arma y no se disipan por luz.
 *  - Se disipa con una fuente de luz (luz >= 8) cerca de donde pisa.
 *  - Acumula el dano infligido: al llegar a 10 HP evoluciona en un El Silente
 *    que entra directamente en persecucion.
 */
public class SombraDebilEntity extends PathfinderMob {

    private static final EntityDataAccessor<Integer> DATA_DEALT =
            SynchedEntityData.defineId(SombraDebilEntity.class, EntityDataSerializers.INT);

    /** HP que debe acumular sobre el jugador para mutar en El Silente. */
    private static final int DAMAGE_TO_EVOLVE = 10;
    /** Aviso de mutacion: a partir de este acumulado telegrafa la evolucion. */
    private static final int EVOLVE_WARN = 8;
    /** Fase intermedia de evolucion: rastro/susurro y posibilidad de huida. */
    private static final int EVOLVE_WARN_MID = 6;
    /** Enfriamiento entre mordiscos: 1 corazon cada 3 segundos. */
    private static final int ATTACK_COOLDOWN = 60;
    /**
     * Marca de las Sombras invocadas por La Madre de Cenizas: son mortales
     * con cualquier arma para que la pelea no exija el Simbolo del Alba.
     */
    public static final String TAG_MADRE_ADD = "ElSilenteMadreAdd";

    private static final UUID EVOLVE_SPEED_ID =
            UUID.fromString("6c1f0e2b-3a7d-4f5e-9b21-8d4e7a0c5f13");
    private static final UUID CHORUS_SPEED_ID =
            UUID.fromString("2a8e1b44-91d2-4c7e-b6a1-0f3d9c8e1122");

    private int attackCooldown = ATTACK_COOLDOWN;
    private int idleTimer = 200;
    private boolean speedBoosted = false;
    private int decayCooldown = 0;
    private int mimicryCooldown = 200 + this.random.nextInt(200);
    private int lightDrainCooldown = 0;
    private int chorusCooldown = 0;
    private int chorusTicks = 0;

    public SombraDebilEntity(EntityType<? extends SombraDebilEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.22D)
                .add(Attributes.FOLLOW_RANGE, 16.0D)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_DEALT, 0);
    }

    public int getDamageDealt() {
        return this.entityData.get(DATA_DEALT);
    }

    public void setDamageDealt(int value) {
        this.entityData.set(DATA_DEALT, Math.max(0, value));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new HauntGoal(this));
        this.goalSelector.addGoal(6, new RandomStrollGoal(this, 0.6D));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    // ---------------------------------------------------------------------------
    // Invulnerabilidad: solo el arma simbolica la puede dañar.
    // ---------------------------------------------------------------------------

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // /kill y el vacio deben seguir funcionando (limpieza).
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        // Las Sombras que invoca La Madre de Cenizas son mortales con cualquier
        // arma: la pelea no puede depender de llevar el Simbolo del Alba encima.
        if (isMadreAdd()) {
            return false;
        }
        Entity attacker = source.getEntity();
        // El Sabueso de las Sombras las caza: sus garras si pueden herirlas.
        if (attacker instanceof SabuesoTerrorEntity) {
            return false;
        }
        if (attacker instanceof Player player) {
            if (player.getMainHandItem().is(ModItems.SIMBOLO_ALBA.get())
                    || player.getOffhandItem().is(ModItems.SIMBOLO_ALBA.get())) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------
    // Tick: enfriamiento de ataque + disipacion por luz.
    // ---------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }
        if (this.lightDrainCooldown > 0) {
            this.lightDrainCooldown--;
        }
        if (this.chorusCooldown > 0) {
            this.chorusCooldown--;
        }
        tickChorusBuff();

        // Susurro grave de fondo cada 15-30 s (solo si esta a la vista cercana).
        if (--this.idleTimer <= 0) {
            this.idleTimer = 300 + this.getRandom().nextInt(300);
            this.level().playSound(null, this.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                    SoundSource.NEUTRAL, 0.25F, 1.0F);
        }

        maybeMimic();
        maybeLightDrain();
        maybeChorus();

        // Se disipa con luz, salvo las invocadas por La Madre (pelea del reino).
        boolean bright = this.level().getMaxLocalRawBrightness(this.blockPosition()) >= 8;
        if (!isMadreAdd() && bright) {
            dissipate();
            return;
        }

        // Decaimiento de carga de evolucion: si esta iluminada/alejada y no muerde,
        // pierde carga poco a poco (premia escapar/iluminar).
        if (ElSilenteConfig.COMMON.sombraEvolutionDecayEnabled.get() && !isMadreAdd()) {
            tickDecay(bright);
        }

        // Telegrafo de evolucion: almas asomando cuando esta cerca de mutar.
        if (getDamageDealt() >= EVOLVE_WARN && this.tickCount % 10 == 0
                && this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.5D,
                    this.getZ(), 3, 0.3D, 0.4D, 0.3D, 0.01D);
        }
        // Fase intermedia (6): rastro de ceniza y susurro inquieto, mas legible.
        if (getDamageDealt() >= EVOLVE_WARN_MID && getDamageDealt() < EVOLVE_WARN
                && this.tickCount % 20 == 0 && this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 0.2D,
                    this.getZ(), 6, 0.25D, 0.1D, 0.25D, 0.0D);
            server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.2D,
                    this.getZ(), 2, 0.15D, 0.05D, 0.15D, 0.01D);
            if (this.getRandom().nextFloat() < 0.35F) {
                this.level().playSound(null, this.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                        SoundSource.NEUTRAL, 0.35F, 0.6F + this.getRandom().nextFloat() * 0.2F);
            }
        }
    }

    private void tickDecay(boolean brightNow) {
        Player nearest = this.level().getNearestPlayer(this, 20.0D);
        boolean far = nearest == null || this.distanceToSqr(nearest) > 14.0D * 14.0D;
        if (!brightNow && !far) {
            this.decayCooldown = 0;
            return;
        }
        if (++this.decayCooldown >= 200) { // 10s de seguridad/distancia para perder 1 carga
            this.decayCooldown = 0;
            int dealt = getDamageDealt();
            if (dealt > 0) {
                setDamageDealt(dealt - 1);
                if (getDamageDealt() < EVOLVE_WARN && speedBoosted) {
                    removeEvolveBoost();
                }
            }
        }
    }

    private void removeEvolveBoost() {
        speedBoosted = false;
        if (this.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            this.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(EVOLVE_SPEED_ID);
        }
    }

    /** Mimetismo: reproduce sonidos familiares cercanos para desorientar. */
    private void maybeMimic() {
        if (!ElSilenteConfig.COMMON.sombraMimicryEnabled.get() || isMadreAdd()) {
            return;
        }
        if (--this.mimicryCooldown > 0) {
            return;
        }
        this.mimicryCooldown = 500 + this.getRandom().nextInt(500); // 25-50s
        Player player = this.level().getNearestPlayer(this, 16.0D);
        if (player == null) {
            return;
        }
        int pick = this.getRandom().nextInt(4);
        switch (pick) {
            case 0 -> this.level().playSound(null, this.blockPosition(), SoundEvents.CHEST_OPEN,
                    SoundSource.HOSTILE, 0.35F, 0.7F + this.getRandom().nextFloat() * 0.2F);
            case 1 -> this.level().playSound(null, this.blockPosition(), SoundEvents.WOODEN_DOOR_OPEN,
                    SoundSource.HOSTILE, 0.30F, 0.8F + this.getRandom().nextFloat() * 0.2F);
            case 2 -> this.level().playSound(null, this.blockPosition(), SoundEvents.GRAVEL_STEP,
                    SoundSource.HOSTILE, 0.45F, 0.6F + this.getRandom().nextFloat() * 0.3F);
            default -> this.level().playSound(null, this.blockPosition(), ModSounds.WHISPER.get(),
                    SoundSource.HOSTILE, 0.35F, 0.5F + this.getRandom().nextFloat() * 0.2F);
        }
    }

    /** Pulso de oscuridad breve cuando acecha muy cerca de un jugador con luz. */
    private void maybeLightDrain() {
        if (!ElSilenteConfig.COMMON.sombraLightDrainEnabled.get() || isMadreAdd()) {
            return;
        }
        if (this.lightDrainCooldown > 0) {
            return;
        }
        Player player = this.level().getNearestPlayer(this, 6.0D);
        if (!(player instanceof ServerPlayer serverPlayer) || this.distanceToSqr(player) > 5.5D * 5.5D) {
            return;
        }
        if (!isHoldingLight(serverPlayer)) {
            return;
        }
        this.lightDrainCooldown = 300; // 15s
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> serverPlayer),
                new NightmareFlashPacket(12));
        this.level().playSound(null, serverPlayer.blockPosition(), ModSounds.STALK_SILENCE.get(),
                SoundSource.HOSTILE, 0.35F, 1.6F);
    }

    private static boolean isHoldingLight(Player player) {
        return isLightItem(player.getMainHandItem().getItem()) || isLightItem(player.getOffhandItem().getItem());
    }

    private static boolean isLightItem(net.minecraft.world.item.Item item) {
        return item == Items.TORCH || item == Items.SOUL_TORCH
                || item == Items.LANTERN || item == Items.SOUL_LANTERN
                || item == Items.GLOWSTONE || item == Items.JACK_O_LANTERN
                || item == Items.SEA_LANTERN || item == Items.SHROOMLIGHT;
    }

    /** Coro: cuando hay varias sombras cerca, se coordinan y ganan un impulso breve. */
    private void maybeChorus() {
        if (!ElSilenteConfig.COMMON.sombraChorusEnabled.get() || isMadreAdd()) {
            return;
        }
        if (this.chorusCooldown > 0) {
            return;
        }
        List<SombraDebilEntity> nearby = this.level().getEntitiesOfClass(SombraDebilEntity.class,
                this.getBoundingBox().inflate(10.0D), s -> s.isAlive() && !s.isMadreAdd());
        if (nearby.size() < 3) {
            return;
        }
        // Solo el "lider" (id mas bajo) dispara para evitar spam.
        for (SombraDebilEntity other : nearby) {
            if (other.getId() < this.getId()) {
                return;
            }
        }
        this.chorusCooldown = 600; // 30s
        this.level().playSound(null, this.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                SoundSource.HOSTILE, 0.7F, 0.55F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.8D, this.getZ(),
                    10, 0.8D, 0.4D, 0.8D, 0.01D);
        }
        for (SombraDebilEntity other : nearby) {
            other.applyChorusBoost();
        }
    }

    private void applyChorusBoost() {
        this.chorusTicks = 100; // 5s
        if (this.getAttribute(Attributes.MOVEMENT_SPEED) != null
                && this.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(CHORUS_SPEED_ID) == null) {
            this.getAttribute(Attributes.MOVEMENT_SPEED).addTransientModifier(
                    new AttributeModifier(CHORUS_SPEED_ID, "chorus_boost", 0.05D,
                            AttributeModifier.Operation.ADDITION));
        }
    }

    private void tickChorusBuff() {
        if (this.chorusTicks <= 0) {
            return;
        }
        this.chorusTicks--;
        if (this.chorusTicks == 0 && this.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
            this.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(CHORUS_SPEED_ID);
        }
    }

    /** La sombra se deshace (luz, Trofeo del Umbral, etc.). */
    public void dissipate() {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.4D, this.getZ(),
                    12, 0.3D, 0.5D, 0.3D, 0.02D);
            this.level().playSound(null, this.blockPosition(), ModSounds.VANISH.get(),
                    SoundSource.NEUTRAL, 0.5F, 1.4F);
        }
        this.discard();
    }

    /** Es una sombra invocada por La Madre de Cenizas? (mortal y estable) */
    public boolean isMadreAdd() {
        return this.getPersistentData().getBoolean(TAG_MADRE_ADD);
    }

    // ---------------------------------------------------------------------------
    // Ataque: 2 HP cada 3 s y evolucion al llegar a 10 HP.
    // ---------------------------------------------------------------------------

    private void bite(Player player) {
        this.attackCooldown = ATTACK_COOLDOWN;
        this.decayCooldown = 0; // actividad reciente: no decae
        boolean success = player.hurt(this.damageSources().mobAttack(this), 2.0F);
        if (!success) {
            return;
        }
        int dealt = getDamageDealt() + 2;
        setDamageDealt(dealt);
        // Fase intermedia: aviso temprano (humo/sonido) y ligera inquietud.
        if (dealt >= EVOLVE_WARN_MID && dealt < EVOLVE_WARN && this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 0.5D,
                    this.getZ(), 10, 0.25D, 0.3D, 0.25D, 0.01D);
            this.level().playSound(null, this.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                    SoundSource.NEUTRAL, 0.45F, 0.9F);
        }
        if (dealt >= EVOLVE_WARN && !speedBoosted) {
            // Aviso de mutacion: se acelera, susurra agudo y suelta almas.
            speedBoosted = true;
            if (this.getAttribute(Attributes.MOVEMENT_SPEED) != null) {
                this.getAttribute(Attributes.MOVEMENT_SPEED).addTransientModifier(
                        new AttributeModifier(EVOLVE_SPEED_ID, "evolve_boost", 0.08D,
                                AttributeModifier.Operation.ADDITION));
            }
            this.level().playSound(null, this.blockPosition(), ModSounds.SHADOW_IDLE.get(),
                    SoundSource.NEUTRAL, 0.6F, 1.4F);
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.6D,
                        this.getZ(), 16, 0.3D, 0.5D, 0.3D, 0.02D);
            }
        }
        if (dealt >= DAMAGE_TO_EVOLVE) {
            evolve(player);
        }
    }

    /** La sombra madura y da lugar a un El Silente en persecucion directa. */
    private void evolve(Player player) {
        // Reacción cruzada Sombra↔Silente (capada): si ya hay un Silente cerca,
        // la sombra no se multiplica; se disipa en un estallido inquietante.
        if (hasNearbySilente()) {
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SOUL, this.getX(), this.getY() + 0.6D, this.getZ(),
                        18, 0.4D, 0.6D, 0.4D, 0.02D);
                server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.4D, this.getZ(),
                        10, 0.3D, 0.4D, 0.3D, 0.02D);
            }
            this.level().playSound(null, this.blockPosition(), ModSounds.VANISH.get(),
                    SoundSource.HOSTILE, 0.8F, 0.6F);
            this.discard();
            return;
        }
        // Las sombras invocadas por la Madre no evolucionan (evita snowball en boss).
        if (isMadreAdd()) {
            dissipate();
            return;
        }
        ElSilenteEntity silente = ModEntities.EL_SILENTE.get().create(this.level());
        if (silente != null) {
            silente.moveTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), 0.0F);
            this.level().addFreshEntity(silente);
            silente.startChase(player);
        }
        this.discard();
    }

    private boolean hasNearbySilente() {
        return !this.level().getEntitiesOfClass(ElSilenteEntity.class,
                this.getBoundingBox().inflate(24.0D), Entity::isAlive).isEmpty();
    }

    // ---------------------------------------------------------------------------
    // Spawn natural
    // ---------------------------------------------------------------------------

    public static boolean checkSpawnRules(EntityType<SombraDebilEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        // Solo el spawn natural respeta las reglas: huevos y comandos siempre.
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (level.getMaxLocalRawBrightness(pos) > 7) {
            return false;
        }
        Level world = level.getLevel();
        // Linea de sal: barrera anti-spawn que no afecta a emboscadas.
        if (com.elsilente.util.SaltBarrier.isProtected(world, pos)) {
            return false;
        }
        Player nearest = world.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 48.0D, false);
        if (nearest == null) {
            return false;
        }
        double distSqr = nearest.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        // Nunca pegado al jugador (16 b) ni mas lejos del radio buscado (48 b).
        if (distSqr < 16.0D * 16.0D) {
            return false;
        }
        // Fuera del cono de vision del jugador: evita aparecer justo en la mirada directa.
        Vec3 look = nearest.getLookAngle().normalize();
        Vec3 to = Vec3.atCenterOf(pos).subtract(nearest.getEyePosition()).normalize();
        if (look.dot(to) > 0.9D) {
            return false;
        }
        // Cupo por jugador: maximo N sombras alrededor de el (configurable).
        List<SombraDebilEntity> nearby = world.getEntitiesOfClass(SombraDebilEntity.class,
                new AABB(pos).inflate(48.0D));
        if (nearby.size() >= ElSilenteConfig.COMMON.maxShadowsPerPlayer.get()) {
            return false;
        }
        com.elsilente.ElSilenteMod.LOGGER.debug("[El Silente] Spawn de sombra aceptado en {} (luz {})",
                pos, level.getMaxLocalRawBrightness(pos));
        return true;
    }

    @Override
    public int getExperienceReward() {
        return 0;
    }

    // ---------------------------------------------------------------------------
    // NBT
    // ---------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("DamageDealt", getDamageDealt());
        tag.putInt("DecayCooldown", this.decayCooldown);
        tag.putInt("MimicryCooldown", this.mimicryCooldown);
        tag.putInt("LightDrainCooldown", this.lightDrainCooldown);
        tag.putInt("ChorusCooldown", this.chorusCooldown);
        tag.putInt("ChorusTicks", this.chorusTicks);
        tag.putBoolean("SpeedBoosted", this.speedBoosted);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setDamageDealt(tag.getInt("DamageDealt"));
        this.decayCooldown = tag.getInt("DecayCooldown");
        this.mimicryCooldown = tag.getInt("MimicryCooldown");
        this.lightDrainCooldown = tag.getInt("LightDrainCooldown");
        this.chorusCooldown = tag.getInt("ChorusCooldown");
        this.chorusTicks = tag.getInt("ChorusTicks");
        this.speedBoosted = tag.getBoolean("SpeedBoosted");
    }

    /**
     * Persigue al jugador mas cercano solo si esta a menos de 8 bloques y le
     * muerde 1 corazon cada 3 segundos.
     */
    static class HauntGoal extends Goal {
        private final SombraDebilEntity sombra;
        private Player hauntTarget;

        HauntGoal(SombraDebilEntity sombra) {
            this.sombra = sombra;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            Player player = this.sombra.level().getNearestPlayer(this.sombra, 12.0D);
            if (player == null || !player.isAlive()) {
                return false;
            }
            if (this.sombra.distanceTo(player) >= 8.0D) {
                return false;
            }
            this.hauntTarget = player;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return this.hauntTarget != null && this.hauntTarget.isAlive()
                    && this.sombra.distanceTo(this.hauntTarget) < 9.0D;
        }

        @Override
        public void stop() {
            this.hauntTarget = null;
            this.sombra.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (this.hauntTarget == null) {
                return;
            }
            this.sombra.getLookControl().setLookAt(this.hauntTarget, 30.0F, 30.0F);
            if (this.sombra.distanceToSqr(this.hauntTarget) > 4.0D) {
                // Si esta muy cargada (fase intermedia) y hay luz cerca, duda un poco
                // (micro-ventana de contrajuego) pero no se queda tonta.
                boolean brightNearby = this.sombra.level().getMaxLocalRawBrightness(this.sombra.blockPosition()) >= 7;
                double speed = (brightNearby && this.sombra.getDamageDealt() >= EVOLVE_WARN_MID
                        && this.sombra.getDamageDealt() < EVOLVE_WARN) ? 0.85D : 1.0D;
                this.sombra.getNavigation().moveTo(this.hauntTarget, speed);
            } else {
                this.sombra.getNavigation().stop();
                if (this.sombra.attackCooldown <= 0) {
                    this.sombra.bite(this.hauntTarget);
                }
            }
        }
    }
}
