package com.elsilente.entity;

import com.elsilente.ElSilenteMod;
import com.elsilente.block.TrofeoUmbralBlockEntity;
import com.elsilente.config.ElSilenteConfig;
import com.elsilente.event.AdvancementHandler;
import com.elsilente.event.IncenseHandler;
import com.elsilente.util.SaltBarrier;
import com.elsilente.registry.ModEntities;
import com.elsilente.registry.ModItems;
import com.elsilente.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * EL SILENTE DE LAS SOMBRAS.
 *
 * Dos fases controladas por el flag sincronizado {@code Aggro}:
 *  - STALK (Aggro=false): quieto, observa al jugador mas cercano con ojos blancos.
 *  - CHASE (Aggro=true): persecucion y ataque con ojos rojos.
 */
public class ElSilenteEntity extends Monster implements GeoEntity {

    private static final EntityDataAccessor<Boolean> DATA_AGGRO =
            SynchedEntityData.defineId(ElSilenteEntity.class, EntityDataSerializers.BOOLEAN);

    // Animaciones GeckoLib (§12 de MEJORAS.md): flotación en STALK, acecho
    // encorvado y zarpazo disparado desde doHurtTarget().
    private static final RawAnimation STALK_FLOAT =
            RawAnimation.begin().thenLoop("animation.el_silente.stalk");
    private static final RawAnimation STALK_WALK =
            RawAnimation.begin().thenLoop("animation.el_silente.stalk_walk");
    private static final RawAnimation CHASE_IDLE =
            RawAnimation.begin().thenLoop("animation.el_silente.chase_idle");
    private static final RawAnimation CHASE_WALK =
            RawAnimation.begin().thenLoop("animation.el_silente.chase_walk");
    private static final RawAnimation ATTACK =
            RawAnimation.begin().thenPlay("animation.el_silente.attack");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    /**
     * El Silente "marcado" (sistema de nemesis): mas rapido e insensible a la
     * mirada del jugador. Se activa al emboscar a un jugador con rencor alto.
     */
    private boolean marked;

    /**
     * Rey Silente (§16): jefe del reino. Reutiliza este mob con estadisticas
     * realzadas, barra de jefe y botin propio, para no duplicar modelo/animaciones.
     */
    private boolean boss;
    private ServerBossEvent bossEvent;
    /** Regla alterna del Rey: true = vulnerable solo si lo miras; false = solo si no lo miras. */
    private boolean bossLookRule = true;
    private int bossRuleTicks = 0;

    /**
     * Reaparecimientos diferidos de El Silente (tras un desvanecimiento o por el
     * Corazon Silente). Estado de sesion: encapsulado para limpiarlo al cerrar
     * sesion del jugador o al parar el servidor.
     */
    private static final List<PendingSpawn> PENDING_SPAWNS = new ArrayList<>();
    /** Maximo de reapareciones pendientes por jugador para evitar acumulacion. */
    private static final int MAX_PENDING_PER_PLAYER = 1;

    /** Encola un reaparecimiento diferido de El Silente para un jugador. */
    public static void queuePendingSpawn(UUID playerId, long at) {
        // Dedupe: solo la reaparicion mas proxima por jugador (evita cadenas).
        PENDING_SPAWNS.removeIf(pending -> pending.playerId.equals(playerId));
        PENDING_SPAWNS.add(new PendingSpawn(playerId, at));
    }

    /** Elimina los spawns pendientes de un jugador concreto (cierre de sesion). */
    public static void clearPendingSpawns(UUID playerId) {
        PENDING_SPAWNS.removeIf(pending -> pending.playerId.equals(playerId));
    }

    /** Vacia la cola de spawns pendientes (parada del servidor). */
    public static void clearPendingSpawns() {
        PENDING_SPAWNS.clear();
    }

    /**
     * Iterador sobre los spawns pendientes. Permite {@code remove()} para retirar
     * cada entrada ya procesada; no expone la lista interna.
     */
    public static java.util.Iterator<PendingSpawn> pendingSpawnIterator() {
        return PENDING_SPAWNS.iterator();
    }

    /** Mirada sostenida (ticks) que lo disuelve en STALK; configurable. */
    private static int stareTicksToVanish() {
        return ElSilenteConfig.COMMON.stareTicksToVanish.get();
    }

    /** Radio de la ZONA SEGURA del Trofeo del Umbral; configurable (§14). */
    private static double trophyZone() {
        return ElSilenteConfig.COMMON.trophyZoneRadius.get();
    }

    private int stareTicks;
    private int stareStrikes;
    private int stareCalmTicks;
    private int snuffSearchTimer = 40;
    private int whisperTimer = 200;
    private int chaseSoundTimer = 40;
    private int teleportTimer = 20;
    private int bedTimer = 40;
    private int doorTimer = 40;
    private int trophyRetreatTimer = 0;
    /** Enfriamiento tras cruzar una puerta (evita el taladro de puertas). */
    private int openDoorCooldown = 0;
    /** Temporizador de busqueda de puertas para abrir (barato). */
    private int openDoorSearchTimer = 20;
    /** Cooldown del "robo de sonido" previo al reveal. */
    private int soundStealCooldown = 0;
    /** Veces que este Silente (Verdadero/Rey) fue repelido por espejo (adaptacion). */
    private int mirrorRepelCount = 0;

    public ElSilenteEntity(EntityType<? extends ElSilenteEntity> type, Level level) {
        super(type, level);
    }

    // ---------------------------------------------------------------------------
    // GeckoLib (§12): controladores de animación.
    // ---------------------------------------------------------------------------

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Fase: STALK flota / camina encorvado; CHASE respira hincado / corre.
        controllers.add(new AnimationController<>(this, "phases", 5, this::posePhase));
        // Zarpazo: se dispara con triggerAnim("attacks", "attack") al golpear.
        controllers.add(new AnimationController<>(this, "attacks", 0, state -> PlayState.STOP)
                .triggerableAnim("attack", ATTACK));
    }

    private PlayState posePhase(AnimationState<ElSilenteEntity> state) {
        if (state.isMoving()) {
            state.setAndContinue(this.isAggro() ? CHASE_WALK : STALK_WALK);
        } else {
            state.setAndContinue(this.isAggro() ? CHASE_IDLE : STALK_FLOAT);
        }
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)
                // 0,34: por encima del sprint del jugador, pero alcanzable.
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.ATTACK_DAMAGE, 10.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                // 1.0: no sufre retroceso al recibir golpes.
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    /** Atributos del Silente Verdadero (§13): mas vida, dano y velocidad. */
    public static AttributeSupplier.Builder createRealmAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 120.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.36D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_AGGRO, false);
    }

    public boolean isAggro() {
        return this.entityData.get(DATA_AGGRO);
    }

    public void setAggro(boolean aggro) {
        this.entityData.set(DATA_AGGRO, aggro);
    }

    /** ¿El Silente acecha marcado por el nemesis? */
    public boolean isMarked() {
        return this.marked;
    }

    /**
     * Activa/desactiva el estado marcado. Marcado acelera y aplica la ventaja
     * persistente (se reaplica al cargar). El rencor se controla desde
     * {@code NemesisHandler}.
     */
    public void setMarked(boolean marked) {
        this.marked = marked;
        if (marked) {
            this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.38D);
        }
    }

    /** ¿Es la variante del Reino de las Sombras (Silente Verdadero)? */
    public boolean isRealmVariant() {
        return this.getType() == ModEntities.SILENTE_VERDADERO.get();
    }

    /** ¿Es el Rey Silente (jefe del reino)? */
    public boolean isBoss() {
        return this.boss;
    }

    /**
     * Convierte a este mob en el Rey Silente: sube atributos al maximo, fija el
     * nombre y crea la barra de jefe. Es idempotente y se reaplica al cargar.
     */
    public void setBoss(boolean boss) {
        this.boss = boss;
        if (!boss) {
            return;
        }
        this.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0D);
        this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(18.0D);
        this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.38D);
        this.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(96.0D);
        this.setHealth(this.getMaxHealth());
        this.setPersistenceRequired();
        this.setCustomName(Component.translatable("elsilente.boss.rey"));
        this.setCustomNameVisible(true);
        if (!this.level().isClientSide && this.bossEvent == null) {
            this.bossEvent = new ServerBossEvent(this.getDisplayName(),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            this.bossEvent.setDarkenScreen(true);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        if (this.bossEvent != null) {
            this.bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (this.bossEvent != null) {
            this.bossEvent.removePlayer(player);
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (this.bossEvent != null) {
            this.bossEvent.removeAllPlayers();
            this.bossEvent = null;
        }
        super.remove(reason);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        if (!this.boss) {
            return;
        }
        this.spawnAtLocation(new ItemStack(ModItems.CORAZON_VERDADERO.get()));
        this.spawnAtLocation(new ItemStack(ModItems.CORAZON_SILENTE.get(), 2));
        this.spawnAtLocation(new ItemStack(ModItems.CENIZA_SILENTE.get(), 4 + this.getRandom().nextInt(4)));
        if (source.getEntity() instanceof ServerPlayer killer) {
            AdvancementHandler.award(killer, AdvancementHandler.REY_SILENTE, "rey");
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Aggro", this.isAggro());
        tag.putBoolean("Marked", this.marked);
        tag.putBoolean("Boss", this.boss);
        tag.putBoolean("BossLookRule", this.bossLookRule);
        tag.putInt("BossRuleTicks", this.bossRuleTicks);
        tag.putInt("MirrorRepelCount", this.mirrorRepelCount);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.setAggro(tag.getBoolean("Aggro"));
        if (tag.getBoolean("Marked")) {
            this.setMarked(true);
        }
        if (tag.getBoolean("Boss")) {
            this.setBoss(true);
        }
        this.bossLookRule = tag.contains("BossLookRule") ? tag.getBoolean("BossLookRule") : true;
        this.bossRuleTicks = tag.getInt("BossRuleTicks");
        this.mirrorRepelCount = tag.getInt("MirrorRepelCount");
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new StalkLookGoal(this));
        this.goalSelector.addGoal(2, new SnuffLightGoal(this));
        this.goalSelector.addGoal(3, new OpenDoorGoal(this));
        this.goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0D, false));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false,
                living -> this.isAggro()));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (this.bossEvent != null) {
            this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        }
        if (this.boss) {
            tickBossRule();
        }
        if (this.isAggro()) {
            chaseTick();
        } else {
            stalkTick();
        }
    }

    private void tickBossRule() {
        this.bossRuleTicks++;
        if (this.bossRuleTicks < 400) {
            return;
        }
        this.bossRuleTicks = 0;
        this.bossLookRule = !this.bossLookRule;
        this.level().playSound(null, this.blockPosition(), ModSounds.SCREAM.get(),
                SoundSource.HOSTILE, 1.0F, this.bossLookRule ? 0.7F : 1.4F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(this.bossLookRule ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SMOKE,
                    this.getX(), this.getY() + 1.2D, this.getZ(), 30, 0.6D, 0.8D, 0.6D, 0.02D);
        }
        // Mensaje sutil a jugadores cercanos.
        for (Player p : this.level().getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(24.0D))) {
            if (p instanceof ServerPlayer sp) {
                String key = this.bossLookRule ? "elsilente.message.boss.look" : "elsilente.message.boss.nolook";
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable(key)
                        .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE, net.minecraft.ChatFormatting.ITALIC), true);
            }
        }
    }

    private void stalkTick() {
        Player nearest = this.level().getNearestPlayer(this, 48.0D);
        if (nearest == null) {
            this.stareTicks = 0;
            this.stareCalmTicks++;
            if (this.stareCalmTicks > 200) {
                this.stareStrikes = Math.max(0, this.stareStrikes - 1);
                this.stareCalmTicks = 0;
            }
            return;
        }

        // Aura del Incienso de calma: no inicia ni sostiene persecucion.
        if (IncenseHandler.isCalm(nearest)) {
            this.stareTicks = 0;
            if (this.isAggro()) {
                this.setAggro(false);
                this.setTarget(null);
            }
            return;
        }

        // Zona segura del Trofeo: no acecha dentro; sale andando primero.
        BlockPos trophy = nearbyTrophy();
        if (trophy != null) {
            this.stareTicks = 0;
            retreatFromTrophy(trophy);
            return;
        }
        // Sal/círculo de sal: lo repele; el Verdadero/Rey intenta rodearla.
        if (isSaltProtected(this.blockPosition())) {
            this.stareTicks = 0;
            retreatFromSalt(this.blockPosition(), nearest);
            return;
        }

        if (--this.whisperTimer <= 0) {
            this.whisperTimer = 200 + this.getRandom().nextInt(400);
            float pitch = 1.0F;
            float volume = 0.4F;
            // Firma de nemesis: susurro mas grave/inquietante cuando esta marcado.
            if (ElSilenteConfig.COMMON.silenteNemesisSignatureEnabled.get() && this.marked) {
                pitch = 0.65F + this.getRandom().nextFloat() * 0.1F;
                volume = 0.55F;
            }
            this.level().playSound(null, this.blockPosition(), ModSounds.WHISPER.get(),
                    SoundSource.HOSTILE, volume, pitch);
            if (ElSilenteConfig.COMMON.silenteNemesisSignatureEnabled.get() && this.marked
                    && this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.ASH, this.getX(), this.getY() + 1.2D, this.getZ(),
                        8, 0.4D, 0.5D, 0.4D, 0.01D);
            }
        }

        // Robo de sonido: antes de acercarse demasiado, apaga el ambiente un instante.
        if (ElSilenteConfig.COMMON.silenteSoundStealEnabled.get() && this.soundStealCooldown > 0) {
            this.soundStealCooldown--;
        }
        if (ElSilenteConfig.COMMON.silenteSoundStealEnabled.get() && this.soundStealCooldown <= 0
                && this.distanceTo(nearest) < 12.0D && this.distanceTo(nearest) > 8.5D) {
            this.soundStealCooldown = 400;
            this.level().playSound(null, nearest.blockPosition(), ModSounds.STALK_SILENCE.get(),
                    SoundSource.HOSTILE, 0.6F, 0.8F);
            if (this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SMOKE, nearest.getX(), nearest.getY() + 0.5D,
                        nearest.getZ(), 10, 0.6D, 0.2D, 0.6D, 0.01D);
            }
        }

        // Vigilancia estatica: mientras el jugador duerme se coloca al pie de la cama
        // en lugar de atacarle (el salto de tension llega al despertar).
        if (nearest.isSleeping()) {
            this.stareTicks = 0;
            this.getLookControl().setLookAt(nearest, 30.0F, 30.0F);
            bedVigil(nearest);
            return;
        }

        if (this.distanceTo(nearest) < 8.0D) {
            startChase(nearest);
            return;
        }

        Vec3 look = nearest.getLookAngle().normalize();
        Vec3 to = this.getEyePosition().subtract(nearest.getEyePosition()).normalize();
        boolean stared = look.dot(to) > 0.985D && nearest.hasLineOfSight(this);
        if (stared) {
            this.stareTicks++;
            this.stareCalmTicks = 0;
            // Esquivo: se disuelve al poco de mirarle de frente (solo en STALK).
            // Marcado por el nemesis, sin embargo, sostiene la mirada. Y en su
            // reino (Silente Verdadero) la mirada NO lo disuelve.
            if (!this.marked && !this.isRealmVariant() && this.stareTicks >= stareTicksToVanish()) {
                // Escalada por miradas repetidas: las primeras veces se reposiciona
                // mas cerca en vez de simplemente irse (mas inquietante).
                if (ElSilenteConfig.COMMON.silenteStareEscalationEnabled.get()
                        && this.stareStrikes < 2 && this.getRandom().nextFloat() < 0.65F) {
                    this.stareStrikes++;
                    this.stareTicks = 0;
                    this.teleportTimer = 0; // permite reposicion inmediata
                    this.level().playSound(null, this.blockPosition(), ModSounds.WHISPER.get(),
                            SoundSource.HOSTILE, 0.7F, 0.5F);
                    tryReposition(nearest);
                    return;
                }
                this.stareStrikes = 0;
                vanish();
                return;
            }
        } else {
            this.stareTicks = 0;
            this.stareCalmTicks++;
            if (this.stareCalmTicks > 200) {
                this.stareStrikes = Math.max(0, this.stareStrikes - 1);
                this.stareCalmTicks = 0;
            }
        }

        tryReposition(nearest);
    }

    private void chaseTick() {
        if (--this.chaseSoundTimer <= 0) {
            this.chaseSoundTimer = 60 + this.getRandom().nextInt(21);
            float pitch = 1.0F;
            float volume = 0.9F;
            if (ElSilenteConfig.COMMON.silenteNemesisSignatureEnabled.get() && this.marked) {
                pitch = 0.8F;
                volume = 1.05F;
            }
            this.level().playSound(null, this.blockPosition(), ModSounds.CHASE.get(),
                    SoundSource.HOSTILE, volume, pitch);
        }

        if (this.level().getMaxLocalRawBrightness(this.blockPosition()) >= 8) {
            vanish();
            return;
        }
        if (this.level().getFluidState(this.blockPosition()).is(FluidTags.WATER)) {
            vanish();
            return;
        }

        // El Incienso de calma rompe la persecucion: se retira.
        if (this.getTarget() instanceof Player calmTarget && IncenseHandler.isCalm(calmTarget)) {
            vanish();
            return;
        }

        // Zona segura del Trofeo: si esta dentro, sale antes de continuar.
        BlockPos trophy = nearbyTrophy();
        if (trophy != null) {
            retreatFromTrophy(trophy);
            return;
        }
        // Sal/círculo de sal: repele o fuerza rodeo (adaptación Verdadero).
        if (isSaltProtected(this.blockPosition())) {
            retreatFromSalt(this.blockPosition(), this.getTarget());
            return;
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            Player nearest = this.level().getNearestPlayer(this, 40.0D);
            if (nearest != null && nearest.isAlive()) {
                this.setTarget(nearest);
            } else {
                vanish();
            }
            return;
        }
        if (this.distanceTo(target) > 40.0D) {
            vanish();
            return;
        }

        // El objetivo esta en la zona segura: no cruza el umbral del trofeo.
        // Se queda quieto, mirandole, hasta que salga.
        if (nearbyTrophy(target.blockPosition()) != null) {
            this.getNavigation().stop();
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            return;
        }

        tryReposition(target);
    }

    // -------------------------------------------------------------------------
    // ZONA SEGURA DEL TROFEO DEL UMBRAL (§14).
    // -------------------------------------------------------------------------

    /** Trofeo vivo dentro de la zona segura de su posicion, o null. */
    BlockPos nearbyTrophy() {
        return TrofeoUmbralBlockEntity.findNearby(this.level(), this.blockPosition(), trophyZone());
    }

    /** Trofeo vivo dentro de la zona segura de {@code from}, o null. */
    BlockPos nearbyTrophy(BlockPos from) {
        return TrofeoUmbralBlockEntity.findNearby(this.level(), from, trophyZone());
    }

    /** ¿Está esta posición protegida por sal/círculo de sal? */
    private boolean isSaltProtected(BlockPos pos) {
        return SaltBarrier.isProtected(this.level(), pos);
    }

    /**
     * Sale de una zona de sal. El Verdadero/Rey (adaptado) intenta flanquear hacia
     * un punto no protegido cerca del objetivo en vez de quedarse bloqueado.
     */
    private void retreatFromSalt(BlockPos saltPos, LivingEntity target) {
        // Verdadero/Rey: adaptación explícita a sal/rutas, rodea en vez de rendirse.
        if ((this.isRealmVariant() || this.boss) && target != null && target.isAlive()) {
            if (--this.trophyRetreatTimer > 0) {
                return;
            }
            this.trophyRetreatTimer = 10;
            Vec3 base = target.position().subtract(this.position());
            if (base.lengthSqr() < 1.0E-4D) {
                base = new Vec3(1.0D, 0.0D, 0.0D);
            }
            Vec3 dir = base.normalize();
            // Prueba rutas laterales (flanqueo) alrededor de la línea de sal.
            for (int side : new int[]{1, -1, 2, -2}) {
                Vec3 lateral = new Vec3(-dir.z, 0.0D, dir.x).scale(side * 4.0D);
                Vec3 candidate = this.position().add(dir.scale(4.0D)).add(lateral);
                BlockPos dest = findGround(candidate);
                if (dest == null || isSaltProtected(dest)) {
                    continue;
                }
                if (TrofeoUmbralBlockEntity.findNearby(this.level(), dest, trophyZone()) != null) {
                    continue;
                }
                this.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, 1.15D);
                return;
            }
            // Si no hay ruta, retrocede fuera (pero no desaparece: es persistente).
            Vec3 away = this.position().subtract(Vec3.atCenterOf(saltPos)).normalize().scale(4.0D);
            BlockPos dest = findGround(this.position().add(away));
            if (dest != null && !isSaltProtected(dest)) {
                this.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, 1.1D);
            }
            return;
        }

        // Silente normal: respeta la sal y se aleja.
        Vec3 away = this.position().subtract(Vec3.atCenterOf(saltPos));
        if (away.horizontalDistanceSqr() < 1.0E-4D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        BlockPos dest = findGround(this.position().add(away.normalize().scale(5.0D)));
        if (dest == null || isSaltProtected(dest)) {
            // si no puede salir caminando, se disuelve (la sal cumplio su funcion)
            vanish();
            return;
        }
        if (--this.trophyRetreatTimer > 0) {
            return;
        }
        this.trophyRetreatTimer = 10;
        this.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, 1.2D);
    }

    /**
     * Sale de la zona segura: primero intenta un salto de emergencia (si esta
     * muy adentro o el camino se niega) y en caso contrario camina hacia el
     * borde. Marca la salida con humo como su teletransporte habitual.
     */
    private void retreatFromTrophy(BlockPos trophy) {
        Vec3 away = this.position().subtract(Vec3.atCenterOf(trophy));
        if (away.horizontalDistanceSqr() < 1.0E-4D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        Vec3 destPos = Vec3.atCenterOf(trophy).add(away.normalize().scale(trophyZone() + 3.0D));
        BlockPos dest = BlockPos.containing(destPos);
        if (--this.trophyRetreatTimer > 0) {
            return;
        }
        this.trophyRetreatTimer = 10;

        double distSqr = this.distanceToSqr(trophy.getX() + 0.5D, trophy.getY(), trophy.getZ() + 0.5D);
        double inner = trophyZone() - 4.0D;
        if (distSqr < inner * inner) {
            AABB destination = this.getBoundingBox().move(dest.getX() + 0.5D - this.getX(),
                    dest.getY() - this.getY(), dest.getZ() + 0.5D - this.getZ());
            if (this.level().isLoaded(dest) && this.level().noCollision(this, destination)) {
                this.teleportTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D);
                if (this.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D,
                            this.getZ(), 10, 0.3D, 0.6D, 0.3D, 0.02D);
                }
                return;
            }
        }
        this.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, 1.2D);
    }

    /**
     * Movimientos contranatural: si NO hay linea de visión con el objetivo y este
     * esta lejos (>12 b), con un 25 % de probabilidad por segundo se materializa
     * hasta 6 bloques mas cerca, en silencio y siempre en la oscuridad. Prefiere
     * colocarse junto a una puerta si la hay (marcos de puerta).
     */
    private void tryReposition(LivingEntity target) {
        if (--this.teleportTimer > 0) {
            return;
        }
        this.teleportTimer = 20;
        if (target == null || !target.isAlive()) {
            return;
        }
        if (this.distanceTo(target) < 12.0D || this.hasLineOfSight(target)) {
            return;
        }
        if (this.getRandom().nextFloat() > 0.25F) {
            return;
        }

        BlockPos dest = findDoorSpot();
        if (dest == null) {
            Vec3 dir = target.position().subtract(this.position());
            double dist = dir.length();
            if (dist < 12.0D) {
                return;
            }
            double step = Math.min(6.0D, dist - 3.0D);
            Vec3 candidate = this.position().add(dir.normalize().scale(step));
            dest = findGround(candidate);
        }
        if (dest == null) {
            return;
        }
        // Nunca se materializa dentro de la zona segura del Trofeo.
        if (TrofeoUmbralBlockEntity.findNearby(this.level(), dest, trophyZone()) != null) {
            return;
        }
        // La sal bloquea la ruta: el Verdadero/Rey intenta flanquear (adaptación).
        if (isSaltProtected(dest)) {
            if (this.isRealmVariant() || this.boss) {
                dest = findFlankAroundSalt(target, dest);
            }
            if (dest == null || isSaltProtected(dest)) {
                return;
            }
        }
        AABB destination = this.getBoundingBox().move(dest.getX() + 0.5D - this.getX(),
                dest.getY() - this.getY(), dest.getZ() + 0.5D - this.getZ());
        if (!this.level().isLoaded(dest)
                || this.level().getMaxLocalRawBrightness(dest) > 7
                || !this.level().noCollision(this, destination)) {
            return;
        }

        this.teleportTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                    10, 0.3D, 0.6D, 0.3D, 0.02D);
        }
    }

    /** Puerta de madera oscura en un radio de 6 bloques, o null. */
    private BlockPos findDoorSpot() {
        if (--this.doorTimer > 0) {
            return null;
        }
        this.doorTimer = 40;
        if (this.getRandom().nextFloat() > 0.3F) {
            return null;
        }
        BlockPos origin = this.blockPosition();
        BlockPos door = null;
        for (BlockPos candidate : BlockPos.betweenClosed(origin.offset(-6, -3, -6), origin.offset(6, 3, 6))) {
            if (this.level().getBlockState(candidate).getBlock() instanceof DoorBlock
                    && this.level().getMaxLocalRawBrightness(candidate) <= 7) {
                door = candidate.immutable();
                break;
            }
        }
        if (door == null) {
            return null;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = door.relative(direction);
            if (this.level().getBlockState(side).getCollisionShape(this.level(), side).isEmpty()
                    && !this.level().getBlockState(side.below())
                            .getCollisionShape(this.level(), side.below()).isEmpty()
                    && this.level().getMaxLocalRawBrightness(side) <= 7) {
                return side;
            }
        }
        return null;
    }

    /**
     * Busca una ruta lateral alrededor de una posición protegida por sal.
     * Adaptación explícita del Verdadero/Rey: no se rinde ante la sal, la rodea.
     */
    private BlockPos findFlankAroundSalt(LivingEntity target, BlockPos blocked) {
        Vec3 dir = target.position().subtract(this.position());
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = new Vec3(1.0D, 0.0D, 0.0D);
        }
        dir = dir.normalize();
        Vec3 lateralAxis = new Vec3(-dir.z, 0.0D, dir.x);
        for (int side : new int[]{1, -1, 2, -2, 3, -3}) {
            Vec3 candidate = Vec3.atCenterOf(blocked).add(lateralAxis.scale(side * 3.0D)).add(dir.scale(2.0D));
            BlockPos ground = findGround(candidate);
            if (ground == null) {
                continue;
            }
            if (isSaltProtected(ground)) {
                continue;
            }
            if (TrofeoUmbralBlockEntity.findNearby(this.level(), ground, trophyZone()) != null) {
                continue;
            }
            if (this.level().getMaxLocalRawBrightness(ground) > 7) {
                continue;
            }
            return ground;
        }
        return null;
    }

    /** Posicion con suelo libre (hasta 3 bloques de desnivel) para el teleport. */
    private BlockPos findGround(Vec3 candidate) {
        BlockPos feet = BlockPos.containing(candidate);
        int guard = 0;
        while (!this.level().getBlockState(feet).getCollisionShape(this.level(), feet).isEmpty()
                && guard++ < 4) {
            feet = feet.above();
        }
        for (int i = 0; i < 4; i++) {
            BlockPos floor = feet.below(i);
            if (!this.level().getBlockState(floor).getCollisionShape(this.level(), floor).isEmpty()) {
                BlockPos stand = floor.above();
                if (this.level().getBlockState(stand).getCollisionShape(this.level(), stand).isEmpty()) {
                    return stand;
                }
                return null;
            }
        }
        return null;
    }

    /**
     * Vigilancia al pie de la cama: mientras el jugador duerme, se materializa
     * en el extremo de la cama mirandole. No le ataca hasta que despierta.
     */
    private void bedVigil(Player sleeper) {
        if (this.distanceTo(sleeper) < 2.0D) {
            return;
        }
        if (--this.bedTimer > 0) {
            return;
        }
        this.bedTimer = 40;
        if (this.getRandom().nextFloat() > 0.4F) {
            return;
        }

        BlockPos bed = sleeper.blockPosition();
        if (!(this.level().getBlockState(bed).getBlock() instanceof BedBlock)) {
            return;
        }
        Direction facing = this.level().getBlockState(bed).getValue(BedBlock.FACING);
        BlockPos foot = bed.relative(facing.getOpposite());
        BlockPos alternate = bed.relative(facing);
        BlockPos spot = isStandingSpot(foot) ? foot : (isStandingSpot(alternate) ? alternate : null);
        if (spot == null || this.nearbyTrophy(spot) != null) {
            return;
        }

        this.teleportTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                    16, 0.4D, 0.8D, 0.4D, 0.02D);
        }
    }

    private boolean isStandingSpot(BlockPos pos) {
        return this.level().getBlockState(pos).getCollisionShape(this.level(), pos).isEmpty()
                && !this.level().getBlockState(pos.below()).getCollisionShape(this.level(), pos.below()).isEmpty()
                && this.level().getMaxLocalRawBrightness(pos) <= 7;
    }

    /** Entra en persecucion directa contra un jugador (usado por spawn natural, emboscada y ritual). */
    public void startChase(Player player) {
        this.setAggro(true);
        this.setTarget(player);
        this.setPersistenceRequired();
        this.stareTicks = 0;
        this.chaseSoundTimer = 40;
        this.level().playSound(null, this.blockPosition(), ModSounds.SCREAM.get(),
                SoundSource.HOSTILE, 1.5F, 1.0F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                    30, 0.4D, 0.8D, 0.4D, 0.02D);
        }
    }

    private void vanish() {
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                    40, 0.4D, 0.8D, 0.4D, 0.02D);
            this.level().playSound(null, this.blockPosition(), ModSounds.VANISH.get(),
                    SoundSource.HOSTILE, 1.0F, 1.0F);
            Player near = this.level().getNearestPlayer(this, 64.0D);
            if (near != null) {
                queuePendingSpawn(near.getUUID(),
                        server.getGameTime() + 1200L + this.getRandom().nextInt(2400));
            }
            // «Sobrevive a una emboscada»: se desvanace en persecucion y sigues vivo.
            if (this.isAggro() && this.getTarget() instanceof ServerPlayer escaped
                    && escaped.isAlive()) {
                AdvancementHandler.award(escaped, AdvancementHandler.SOBREVIVE, "escapaste");
            }
        }
        this.discard();
    }

    /**
     * Repelido por el Espejo de Obsidiana: le devuelve su propia mirada y lo
     * destierra al instante. El Verdadero/Rey puede adaptarse: tras varios
     * repeles reaparece antes.
     */
    public void repelByMirror() {
        this.mirrorRepelCount++;
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                    60, 0.5D, 1.0D, 0.5D, 0.03D);
            server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.2D, this.getZ(),
                    30, 0.3D, 0.7D, 0.3D, 0.01D);
            this.level().playSound(null, this.blockPosition(), ModSounds.VANISH.get(),
                    SoundSource.HOSTILE, 1.3F, 1.4F);
            // Adaptacion del Verdadero/Rey: aprende el espejo y vuelve antes.
            if ((this.isRealmVariant() || this.boss) && this.mirrorRepelCount >= 2) {
                Player near = this.level().getNearestPlayer(this, 64.0D);
                if (near != null) {
                    long soon = server.getGameTime() + 400L + this.getRandom().nextInt(400);
                    queuePendingSpawn(near.getUUID(), soon);
                }
            }
        }
        this.setAggro(false);
        this.setTarget(null);
        this.discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && this.boss && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (!canBeDamagedByBossRule(source)) {
                // Rechazo: telegráfico breve para que el jugador entienda la regla.
                if (this.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0D, this.getZ(),
                            8, 0.3D, 0.5D, 0.3D, 0.01D);
                }
                this.level().playSound(null, this.blockPosition(), ModSounds.VANISH.get(),
                        SoundSource.HOSTILE, 0.4F, 1.8F);
                return false;
            }
        }
        return super.hurt(source, amount);
    }

    private boolean canBeDamagedByBossRule(DamageSource source) {
        Entity attacker = source.getEntity();
        if (!(attacker instanceof Player player)) {
            // Daño ambiental/proyectil sin jugador: permitir para no bloquear mecánicas raras.
            return source.getDirectEntity() == null;
        }
        Vec3 look = player.getLookAngle().normalize();
        Vec3 to = this.getEyePosition().subtract(player.getEyePosition()).normalize();
        boolean looking = look.dot(to) > 0.92D && player.hasLineOfSight(this);
        return this.bossLookRule ? looking : !looking;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean success = super.doHurtTarget(target);
        if (success) {
            // Zarpazo animado (GeckoLib).
            this.triggerAnim("attacks", "attack");
            this.level().playSound(null, this.blockPosition(), ModSounds.ATTACK.get(),
                    SoundSource.HOSTILE, 1.0F, 1.0F);
            if (target instanceof LivingEntity living) {
                double dx = living.getX() - this.getX();
                double dz = living.getZ() - this.getZ();
                double horizontal = Math.max(1.0E-4D, Math.sqrt(dx * dx + dz * dz));
                living.knockback(0.6D, dx / horizontal, dz / horizontal);
            }
        }
        return success;
    }

    @Override
    public int getExperienceReward() {
        return 20;
    }

    public static boolean checkSpawnRules(EntityType<ElSilenteEntity> type, ServerLevelAccessor level,
                                          MobSpawnType spawnType, BlockPos pos, RandomSource random) {
        // Solo el spawn NATURAL respeta las reglas de acecho: huevos de invocacion,
        // comandos y spawners deben funcionar siempre (tambien a plena luz del dia).
        if (spawnType != MobSpawnType.NATURAL) {
            return true;
        }
        if (level.getMaxLocalRawBrightness(pos) > 7) {
            return false;
        }
        // Linea de sal (§7): barrera anti-spawn que no afecta a emboscadas.
        if (com.elsilente.util.SaltBarrier.isProtected(level.getLevel(), pos)) {
            return false;
        }
        // Zona segura del Trofeo: nunca nace dentro (§14).
        if (TrofeoUmbralBlockEntity.findNearby(level.getLevel(), pos, trophyZone()) != null) {
            return false;
        }
        if (level.canSeeSky(pos) && level.getLevel().isDay()) {
            return false;
        }
        if (level.getLevel().getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 20.0D, false) != null) {
            return false;
        }
        Player watcher = level.getLevel().getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 48.0D, false);
        if (watcher != null) {
            Vec3 look = watcher.getLookAngle().normalize();
            Vec3 to = Vec3.atCenterOf(pos).subtract(watcher.getEyePosition()).normalize();
            // Evita aparecer justo delante de la mirada, pero no bloquea casi todo el spawn.
            if (look.dot(to) > 0.9D) {
                return false;
            }
        }
        if (!Monster.checkMonsterSpawnRules(type, level, spawnType, pos, random)) {
            return false;
        }
        ElSilenteMod.LOGGER.debug("[El Silente] Spawn natural aceptado en {} (luz {})",
                pos, level.getMaxLocalRawBrightness(pos));
        return true;
    }

    /** Observa fijamente al jugador mas cercano mientras no esta agresivo. */
    static class StalkLookGoal extends Goal {
        private final ElSilenteEntity mob;
        private Player lookTarget;

        StalkLookGoal(ElSilenteEntity mob) {
            this.mob = mob;
        }

        @Override
        public boolean canUse() {
            if (this.mob.isAggro()) {
                return false;
            }
            Player player = this.mob.level().getNearestPlayer(this.mob, 32.0D);
            if (player == null || !player.isAlive()) {
                return false;
            }
            this.lookTarget = player;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.mob.isAggro() && this.lookTarget != null && this.lookTarget.isAlive()
                    && this.mob.distanceToSqr(this.lookTarget) < 1024.0D;
        }

        @Override
        public void tick() {
            this.mob.getLookControl().setLookAt(this.lookTarget, 30.0F, 30.0F);
        }
    }

    /**
     * FASE STALK: sopla las luces cercanas (antorchas, linternas, velas,
     * hogueras) antes de atacar. Nunca actua si el jugador le esta mirando.
     * Configurable via ElSilenteConfig.snuffLightsEnabled.
     */
    static class SnuffLightGoal extends Goal {
        private final ElSilenteEntity mob;
        private BlockPos lightPos;
        private int cooldown;

        SnuffLightGoal(ElSilenteEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (!ElSilenteConfig.COMMON.snuffLightsEnabled.get() || this.mob.isAggro()) {
                return false;
            }
            // Zona segura del Trofeo: no entra ni apaga luces dentro (§14).
            if (this.mob.nearbyTrophy() != null) {
                return false;
            }
            if (this.cooldown > 0) {
                this.cooldown--;
                return false;
            }
            if (this.mob.getRandom().nextFloat() > 0.5F) {
                return false;
            }
            BlockPos found = findLight();
            if (found == null) {
                return false;
            }
            if (this.mob.nearbyTrophy(found) != null) {
                return false;
            }
            // Solo si nadie le esta mirando: si le ven, se queda quieto observando.
            Player watcher = this.mob.level().getNearestPlayer(this.mob, 24.0D);
            if (watcher != null && watcher.hasLineOfSight(this.mob)) {
                return false;
            }
            this.lightPos = found;
            this.mob.getNavigation().moveTo(found.getX() + 0.5D, found.getY(), found.getZ() + 0.5D, 1.0D);
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return !this.mob.isAggro() && this.lightPos != null
                    && isSnuffable(this.mob.level().getBlockState(this.lightPos))
                    && this.mob.distanceToSqr(this.lightPos.getX() + 0.5D, this.lightPos.getY(),
                            this.lightPos.getZ() + 0.5D) < 256.0D;
        }

        @Override
        public void stop() {
            this.lightPos = null;
            this.mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (this.lightPos == null) {
                return;
            }
            this.mob.getLookControl().setLookAt(this.lightPos.getX() + 0.5D, this.lightPos.getY() + 0.5D,
                    this.lightPos.getZ() + 0.5D);
            if (this.mob.distanceToSqr(this.lightPos.getX() + 0.5D, this.lightPos.getY(),
                    this.lightPos.getZ() + 0.5D) < 2.6D) {
                snuff(this.lightPos);
                this.lightPos = null;
                this.cooldown = 200 + this.mob.getRandom().nextInt(200);
            }
        }

        /** Luz apagable a menos de 12 bloques (muestreo aleatorio, sin sesgo). */
        private BlockPos findLight() {
            if (--this.mob.snuffSearchTimer > 0) {
                return null;
            }
            this.mob.snuffSearchTimer = 40;
            BlockPos origin = this.mob.blockPosition();
            // Muestreo aleatorio: evita escanear 5625 bloques en orden fijo cada vez.
            for (int i = 0; i < 96; i++) {
                BlockPos candidate = origin.offset(this.mob.getRandom().nextInt(25) - 12,
                        this.mob.getRandom().nextInt(9) - 4,
                        this.mob.getRandom().nextInt(25) - 12);
                if (isSnuffable(this.mob.level().getBlockState(candidate))) {
                    return candidate.immutable();
                }
            }
            return null;
        }

        /** Extiende la luz: apaga si tiene estado LIT, o la disuelve en humo. */
        private void snuff(BlockPos pos) {
            BlockState state = this.mob.level().getBlockState(pos);
            if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) {
                this.mob.level().setBlock(pos,
                        state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, false),
                        3);
            } else {
                this.mob.level().removeBlock(pos, false);
            }
            if (this.mob.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5D, pos.getY() + 0.7D,
                        pos.getZ() + 0.5D, 14, 0.15D, 0.25D, 0.15D, 0.01D);
            }
            this.mob.level().playSound(null, pos, SoundEvents.GENERIC_EXTINGUISH_FIRE,
                    SoundSource.HOSTILE, 0.7F, 0.8F);
        }

        /** Antorcha, linterna, vela u hoguera (fuego vivo). */
        private static boolean isSnuffable(BlockState state) {
            Block block = state.getBlock();
            if (block instanceof TorchBlock || block instanceof WallTorchBlock
                    || block instanceof LanternBlock) {
                return true;
            }
            if (block instanceof CampfireBlock) {
                return state.getValue(CampfireBlock.LIT);
            }
            if (block instanceof CandleBlock) {
                return state.getValue(CandleBlock.LIT);
            }
            return false;
        }
    }

    /**
     * FASE STALK: la base deja de ser segura. Si no hay linea de vision con el
     * jugador y hay una puerta cerrada cerca, camina hasta ella, la abre con
     * un rasgado de garras y la cruza hacia el otro lado. Configurable via
     * ElSilenteConfig.openDoorsEnabled.
     */
    static class OpenDoorGoal extends Goal {
        private final ElSilenteEntity mob;
        private BlockPos doorPos;
        private BlockPos crossPos;
        private boolean opened;
        private int activeTicks;

        OpenDoorGoal(ElSilenteEntity mob) {
            this.mob = mob;
            // Solo MOVE: el LOOK ya lo lleva StalkLookGoal (prioridad 1).
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!ElSilenteConfig.COMMON.openDoorsEnabled.get() || this.mob.isAggro()) {
                return false;
            }
            if (this.mob.openDoorCooldown > 0) {
                this.mob.openDoorCooldown--;
                return false;
            }
            if (this.mob.getRandom().nextFloat() > 0.35F) {
                return false;
            }
            if (--this.mob.openDoorSearchTimer > 0) {
                return false;
            }
            this.mob.openDoorSearchTimer = 20;
            // Zona segura del Trofeo: ni cruza puertas dentro ni hacia dentro (§14).
            if (this.mob.nearbyTrophy() != null) {
                return false;
            }
            Player player = this.mob.level().getNearestPlayer(this.mob, 24.0D);
            if (player == null || !player.isAlive()) {
                return false;
            }
            // Solo si NO hay linea de vision: si le ves, se queda observando.
            if (this.mob.hasLineOfSight(player)) {
                return false;
            }
            BlockPos door = findClosedDoor();
            if (door == null || this.mob.nearbyTrophy(door) != null) {
                return false;
            }
            BlockPos through = crossingSpot(door, player);
            if (through == null) {
                return false;
            }
            this.doorPos = door;
            this.crossPos = through;
            this.opened = false;
            this.activeTicks = 0;
            this.mob.getNavigation().moveTo(door.getX() + 0.5D, door.getY(), door.getZ() + 0.5D, 1.1D);
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (this.mob.isAggro() || this.activeTicks > 160) {
                return false;
            }
            if (this.opened) {
                return this.crossPos != null && this.mob.distanceToSqr(
                        this.crossPos.getX() + 0.5D, this.crossPos.getY(),
                        this.crossPos.getZ() + 0.5D) > 2.0D;
            }
            return this.doorPos != null
                    && this.mob.level().getBlockState(this.doorPos).getBlock() instanceof DoorBlock
                    && this.mob.distanceToSqr(this.doorPos.getX() + 0.5D, this.doorPos.getY(),
                    this.doorPos.getZ() + 0.5D) < 256.0D;
        }

        @Override
        public void stop() {
            this.doorPos = null;
            this.crossPos = null;
            this.opened = false;
            this.mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            this.activeTicks++;
            if (!this.opened) {
                if (this.doorPos == null) {
                    return;
                }
                this.mob.getLookControl().setLookAt(this.doorPos.getX() + 0.5D,
                        this.doorPos.getY() + 0.5D, this.doorPos.getZ() + 0.5D);
                if (this.mob.distanceToSqr(this.doorPos.getX() + 0.5D, this.doorPos.getY(),
                        this.doorPos.getZ() + 0.5D) < 3.6D) {
                    openDoor();
                }
            } else if (this.crossPos != null) {
                // Cruza el umbral hacia el lado del jugador.
                this.mob.getNavigation().moveTo(this.crossPos.getX() + 0.5D, this.crossPos.getY(),
                        this.crossPos.getZ() + 0.5D, 1.15D);
            }
        }

        private void openDoor() {
            BlockPos pos = this.doorPos;
            if (pos == null) {
                return;
            }
            BlockState state = this.mob.level().getBlockState(pos);
            if (!(state.getBlock() instanceof DoorBlock)) {
                return;
            }
            if (state.hasProperty(BlockStateProperties.OPEN)) {
                // 3: actualiza vecinos (sincroniza la otra hoja de la puerta).
                this.mob.level().setBlock(pos, state.setValue(BlockStateProperties.OPEN, true), 3);
            }
            // Garras rasgando la madera + chirrido de la puerta.
            this.mob.level().playSound(null, pos, ModSounds.CLAWS.get(),
                    SoundSource.HOSTILE, 0.9F, 1.0F);
            this.mob.level().playSound(null, pos, SoundEvents.WOODEN_DOOR_OPEN,
                    SoundSource.HOSTILE, 0.8F, 0.85F);
            if (this.mob.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5D, pos.getY() + 0.5D,
                        pos.getZ() + 0.5D, 8, 0.2D, 0.3D, 0.2D, 0.01D);
            }
            this.opened = true;
            this.mob.openDoorCooldown = 240 + this.mob.getRandom().nextInt(240);
            if (this.crossPos != null) {
                this.mob.getNavigation().moveTo(this.crossPos.getX() + 0.5D, this.crossPos.getY(),
                        this.crossPos.getZ() + 0.5D, 1.15D);
            }
        }

        /** Puerta de madera cerrada, en oscuridad, a menos de 5 bloques. */
        private BlockPos findClosedDoor() {
            BlockPos origin = this.mob.blockPosition();
            BlockPos best = null;
            double bestDist = Double.MAX_VALUE;
            // Muestreo aleatorio + preferencia por la mas cercana entre candidatas.
            for (int i = 0; i < 64; i++) {
                BlockPos candidate = origin.offset(this.mob.getRandom().nextInt(11) - 5,
                        this.mob.getRandom().nextInt(5) - 2,
                        this.mob.getRandom().nextInt(11) - 5);
                BlockState state = this.mob.level().getBlockState(candidate);
                if (!(state.getBlock() instanceof DoorBlock)) {
                    continue;
                }
                if (state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN)) {
                    continue;
                }
                if (this.mob.level().getMaxLocalRawBrightness(candidate) > 7) {
                    continue;
                }
                double dist = candidate.distSqr(origin);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = candidate.immutable();
                }
            }
            return best;
        }

        /** Celda al otro lado de la puerta, en la direccion del jugador. */
        private BlockPos crossingSpot(BlockPos door, Player player) {
            double dx = player.getX() - (door.getX() + 0.5D);
            double dz = player.getZ() - (door.getZ() + 0.5D);
            Direction dir = Math.abs(dx) > Math.abs(dz)
                    ? (dx > 0 ? Direction.EAST : Direction.WEST)
                    : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
            BlockPos through = door.relative(dir);
            if (this.mob.level().getBlockState(through)
                    .getCollisionShape(this.mob.level(), through).isEmpty()
                    && !this.mob.level().getBlockState(through.below())
                    .getCollisionShape(this.mob.level(), through.below()).isEmpty()) {
                return through;
            }
            return null;
        }
    }

    public static class PendingSpawn {
        public final UUID playerId;
        public final long at;

        public PendingSpawn(UUID playerId, long at) {
            this.playerId = playerId;
            this.at = at;
        }
    }
}
