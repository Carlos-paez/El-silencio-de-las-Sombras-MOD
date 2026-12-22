package com.elsilente.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Configuracion del mod (ForgeConfigSpec, seccion COMMON).
 *
 * Archivo: config/elsilente-common.toml. Todos los valores tienen defaults
 * equivalentes al comportamiento anterior (hardcodeado) para no romper partidas.
 */
public final class ElSilenteConfig {

    public static final ForgeConfigSpec COMMON_SPEC;
    public static final Common COMMON;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        COMMON = new Common(builder);
        COMMON_SPEC = builder.build();
    }

    private ElSilenteConfig() {
    }

    public static class Common {

        // --- Emboscadas (AmbushHandler) ---
        public final ForgeConfigSpec.BooleanValue ambushEnabled;
        public final ForgeConfigSpec.DoubleValue ambushChance;
        public final ForgeConfigSpec.IntValue ambushCooldownTicks;

        // --- Robo de botin (TheftHandler) ---
        public final ForgeConfigSpec.BooleanValue theftEnabled;

        // --- Antorchas: El Silente apaga las luces cercanas en STALK ---
        public final ForgeConfigSpec.BooleanValue snuffLightsEnabled;

        // --- Mirada sostenida que lo disuelve en STALK ---
        public final ForgeConfigSpec.IntValue stareTicksToVanish;

        // --- Spawn natural ---
        public final ForgeConfigSpec.IntValue maxShadowsPerPlayer;

        // --- Presencia acumulativa (PresenceHandler + FX client) ---
        public final ForgeConfigSpec.BooleanValue presenceEnabled;
        public final ForgeConfigSpec.BooleanValue presenceHud;
        public final ForgeConfigSpec.DoubleValue presenceFogIntensity;
        public final ForgeConfigSpec.DoubleValue presenceHallucinationIntensity;

        // --- Pesadilla al dormir con Sombras cerca (DreamHandler) ---
        public final ForgeConfigSpec.BooleanValue nightmareEnabled;
        public final ForgeConfigSpec.DoubleValue nightmareHealthFraction;

        // --- La base deja de ser segura (abrir puertas al acechar) ---
        public final ForgeConfigSpec.BooleanValue openDoorsEnabled;

        // --- Defensas activas con coste (sal, campana, simbolo) ---
        public final ForgeConfigSpec.BooleanValue saltEnabled;
        public final ForgeConfigSpec.BooleanValue bellEnabled;
        public final ForgeConfigSpec.IntValue symbolCharges;
        public final ForgeConfigSpec.IntValue lanternCharges;
        public final ForgeConfigSpec.IntValue saltRadius;
        public final ForgeConfigSpec.IntValue saltCircleRadius;
        public final ForgeConfigSpec.IntValue trophyZoneRadius;
        public final ForgeConfigSpec.IntValue trophyRepelRadius;

        // --- Reino de las sombras (§13) ---
        public final ForgeConfigSpec.BooleanValue realmEnabled;
        public final ForgeConfigSpec.BooleanValue realmAshStorm;
        public final ForgeConfigSpec.IntValue realmAshStormPeriodTicks;
        public final ForgeConfigSpec.IntValue realmPressureRadius;

        // --- Jefes del reino: El Celador y La Madre de Cenizas (§17) ---
        public final ForgeConfigSpec.BooleanValue realmBossesEnabled;
        public final ForgeConfigSpec.DoubleValue realmBossesHealthScale;

        // --- Mejoras de comportamiento de mobs (Fase 0+) ---
        public final ForgeConfigSpec.BooleanValue sombraMimicryEnabled;
        public final ForgeConfigSpec.BooleanValue sombraLightDrainEnabled;
        public final ForgeConfigSpec.BooleanValue sombraChorusEnabled;
        public final ForgeConfigSpec.BooleanValue sombraEvolutionDecayEnabled;
        public final ForgeConfigSpec.BooleanValue silenteNemesisSignatureEnabled;
        public final ForgeConfigSpec.BooleanValue silenteSoundStealEnabled;
        public final ForgeConfigSpec.BooleanValue silenteStareEscalationEnabled;
        public final ForgeConfigSpec.BooleanValue umbralTelegraphEnabled;
        public final ForgeConfigSpec.BooleanValue umbralDarknessRageEnabled;
        public final ForgeConfigSpec.BooleanValue celadorCounterWindowEnabled;
        public final ForgeConfigSpec.BooleanValue celadorAnchorPulseEnabled;
        public final ForgeConfigSpec.BooleanValue madreTetherEnabled;
        public final ForgeConfigSpec.BooleanValue madreInterruptibleAbsorbEnabled;
        public final ForgeConfigSpec.BooleanValue sabuesoBlockBreakEnabled;
        public final ForgeConfigSpec.BooleanValue sabuesoClimbEnabled;

        // --- Eventos de noche (NightEventsHandler) ---
        public final ForgeConfigSpec.BooleanValue nightEventsEnabled;
        public final ForgeConfigSpec.IntValue harvestNightPeriodDays;

        Common(ForgeConfigSpec.Builder builder) {
            builder.push("general");

            ambushEnabled = builder
                    .comment("Activa las emboscadas sorpresa de El Silente por la noche.")
                    .define("ambushEnabled", true);
            ambushChance = builder
                    .comment("Probabilidad por comprobacion de que ocurra una emboscada (0.0 - 1.0).")
                    .defineInRange("ambushChance", 0.20D, 0.0D, 1.0D);
            ambushCooldownTicks = builder
                    .comment("Enfriamiento minimo entre emboscadas para el mismo jugador (20 ticks = 1 s).")
                    .defineInRange("ambushCooldownTicks", 12000, 1200, 120000);

            theftEnabled = builder
                    .comment("Si El Silente te mata, roba un objeto y lo esconde en un Cofre del Silente.")
                    .define("theftEnabled", true);

            snuffLightsEnabled = builder
                    .comment("En fase STALK, El Silente apaga las antorchas/lanternas/candelas cercanas.")
                    .define("snuffLightsEnabled", true);

            stareTicksToVanish = builder
                    .comment("Ticks de mirada sostenida que disuelven a El Silente en STALK (20 ticks = 1 s).")
                    .defineInRange("stareTicksToVanish", 10, 2, 200);

            nightmareEnabled = builder
                    .comment("Pesadilla: al despertar con una Sombra Debil cerca te deja con parte de la vida.")
                    .define("nightmareEnabled", true);
            nightmareHealthFraction = builder
                    .comment("Fraccion de la vida MAXIMA a la que te deja la pesadilla (0.5 = mitad).",
                            "0.9 para perfiles no-hardcore; con nightmareEnabled=false no se aplica.")
                    .defineInRange("nightmareHealthFraction", 0.5D, 0.1D, 1.0D);

            builder.pop();
            builder.push("spawns");

            maxShadowsPerPlayer = builder
                    .comment("Maximo de Sombras Debiles vivas por jugador (cupo de spawn natural).")
                    .defineInRange("maxShadowsPerPlayer", 14, 1, 24);

            builder.pop();
            builder.push("presence");

            presenceEnabled = builder
                    .comment("Sistema de presencia acumulativa: escalada de susurros, niebla y alucinaciones.")
                    .define("presenceEnabled", true);

            openDoorsEnabled = builder
                    .comment("En fase STALK, El Silente abre las puertas de madera para cruzar hacia ti.")
                    .define("openDoorsEnabled", true);

            presenceHud = builder
                    .comment("Muestra un medidor discreto de presencia (0-100) encima de la barra rapida.")
                    .define("presenceHud", true);
            presenceFogIntensity = builder
                    .comment("Intensidad de la niebla por presencia (1.0 = normal, 0.0 = desactiva la niebla de presencia).")
                    .defineInRange("presenceFogIntensity", 1.0D, 0.0D, 2.0D);
            presenceHallucinationIntensity = builder
                    .comment("Intensidad/frecuencia de alucinaciones visuales y sonoras (1.0 = normal, 0.0 = desactiva).")
                    .defineInRange("presenceHallucinationIntensity", 1.0D, 0.0D, 2.0D);

            builder.pop();
            builder.push("defenses");

            saltEnabled = builder
                    .comment("La Linea de sal bloquea el spawn natural de Sombras en su radio (no las emboscadas).")
                    .define("saltEnabled", true);
            bellEnabled = builder
                    .comment("La Campana de vigilia cancela la emboscada de esa noche y atrae Sombras Debiles.")
                    .define("bellEnabled", true);
            symbolCharges = builder
                    .comment("Cargas de luz del Simbolo del Alba (recarga con un Corazon Silente).")
                    .defineInRange("symbolCharges", 3, 1, 9);
            lanternCharges = builder
                    .comment("Cargas de la Linterna de sombras (recarga con carbon o carbon vegetal).")
                    .defineInRange("lanternCharges", 12, 1, 64);
            saltRadius = builder
                    .comment("Radio (bloques) en que una Linea de sal bloquea el spawn natural de Sombras.")
                    .defineInRange("saltRadius", 12, 4, 32);
            saltCircleRadius = builder
                    .comment("Radio (bloques) de una sal CONSAGRADA (Circulo de sal, con Corazon Silente).")
                    .defineInRange("saltCircleRadius", 24, 8, 64);
            trophyZoneRadius = builder
                    .comment("Radio (bloques) de la zona segura del Trofeo del Umbral contra El Silente.")
                    .defineInRange("trophyZoneRadius", 12, 4, 32);
            trophyRepelRadius = builder
                    .comment("Radio (bloques) en que el Trofeo del Umbral disipa Sombras Debiles.")
                    .defineInRange("trophyRepelRadius", 20, 8, 48);

            builder.pop();
            builder.push("events");

            nightEventsEnabled = builder
                    .comment("Activa las noches especiales: Noche de Vigilia (luna llena) y Noche de Cosecha.")
                    .define("nightEventsEnabled", true);
            harvestNightPeriodDays = builder
                    .comment("Cada cuantos dias cae una Noche de Cosecha (ademas de las lunas llenas de Vigilia).")
                    .defineInRange("harvestNightPeriodDays", 11, 3, 60);

            builder.pop();
            builder.push("endgame");

            realmEnabled = builder
                    .comment("La derrota del Umbral abre la Grieta del Umbral al reino de las sombras (§13).")
                    .define("realmEnabled", true);
            realmAshStorm = builder
                    .comment("Tormentas de ceniza en el reino: cada cierto tiempo algo caza a quien se aleja.",
                            "Las tormentas son mas frecuentes y duras cuanto mas lejos se esta de la Grieta de vuelta.")
                    .define("realmAshStorm", true);
            realmAshStormPeriodTicks = builder
                    .comment("Periodo base entre tormentas de ceniza, en ticks, con el jugador pegado a la Grieta (20 ticks = 1 s).")
                    .defineInRange("realmAshStormPeriodTicks", 3600, 600, 72000);
            realmPressureRadius = builder
                    .comment("Distancia (bloques) a la Grieta a partir de la cual la ceniza aprieta de verdad (mas tormentas y jefes).")
                    .defineInRange("realmPressureRadius", 256, 32, 2048);

            realmBossesEnabled = builder
                    .comment("Permite invocar a El Celador y a La Madre de Cenizas en el reino",
                            "(Corazon Silente en la mano sobre soul_sand/soul_soil o magma_block).")
                    .define("realmBossesEnabled", true);
            realmBossesHealthScale = builder
                    .comment("Multiplicador de la vida maxima de los dos jefes del reino (1.0 = base).")
                    .defineInRange("realmBossesHealthScale", 1.0D, 0.25D, 10.0D);

            builder.pop();
            builder.push("mob_mechanics");

            sombraMimicryEnabled = builder
                    .comment("Las Sombras Debiles imitan sonidos cercanos de forma ocasional para desorientar.")
                    .define("sombraMimicryEnabled", true);
            sombraLightDrainEnabled = builder
                    .comment("Las Sombras Debiles provocan un pulso breve de oscuridad cuando estan muy cerca de una luz del jugador.")
                    .define("sombraLightDrainEnabled", true);
            sombraChorusEnabled = builder
                    .comment("Grupos de Sombras Debiles se coordinan con un coro que les da un breve impulso.")
                    .define("sombraChorusEnabled", true);
            sombraEvolutionDecayEnabled = builder
                    .comment("La carga de evolucion de una Sombra Debil decae si se mantiene iluminada/alejada.")
                    .define("sombraEvolutionDecayEnabled", true);

            silenteNemesisSignatureEnabled = builder
                    .comment("El Silente marcado (nemesis) usa una firma sonora/visual distintiva.")
                    .define("silenteNemesisSignatureEnabled", true);
            silenteSoundStealEnabled = builder
                    .comment("Antes de revelarse, El Silente roba el sonido ambiente un instante (pulso de silencio).")
                    .define("silenteSoundStealEnabled", true);
            silenteStareEscalationEnabled = builder
                    .comment("Mirar repetidamente al Silente en STALK lo vuelve mas agresivo en su reposicionamiento.")
                    .define("silenteStareEscalationEnabled", true);

            umbralTelegraphEnabled = builder
                    .comment("El Umbral telegráfica su golpe de area (slam) con particulas y aviso sonoro.")
                    .define("umbralTelegraphEnabled", true);
            umbralDarknessRageEnabled = builder
                    .comment("Al 25% de vida el Umbral desata una vez un pulso de oscuridad.")
                    .define("umbralDarknessRageEnabled", true);

            celadorCounterWindowEnabled = builder
                    .comment("El Celador recibe mas castigo si lo golpean por detras o tras una embestida fallida.")
                    .define("celadorCounterWindowEnabled", true);
            celadorAnchorPulseEnabled = builder
                    .comment("El Celador emite pulsos de ancla que premian quedarse quieto.")
                    .define("celadorAnchorPulseEnabled", true);

            madreTetherEnabled = builder
                    .comment("La Madre de Cenizas muestra lazos visibles hacia las sombras que la curan; matarlas la aturde.")
                    .define("madreTetherEnabled", true);
            madreInterruptibleAbsorbEnabled = builder
                    .comment("La absorcion de sombras de la Madre puede interrumpirse con dano suficiente.")
                    .define("madreInterruptibleAbsorbEnabled", true);

            sabuesoBlockBreakEnabled = builder
                    .comment("El Sabueso de las Sombras puede romper tierra, madera y adoquin golpeandolos (progresivo, sin instaminar).")
                    .define("sabuesoBlockBreakEnabled", true);

            sabuesoClimbEnabled = builder
                    .comment("El Sabueso de las Sombras puede trepar paredes/torres al colisionar (tipo arana) para alcanzar al jugador.")
                    .define("sabuesoClimbEnabled", true);

            builder.pop();
        }
    }
}
