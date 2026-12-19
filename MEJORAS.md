# 🌑 Propuestas de mejora — El Silente de las Sombras

> **Estado:** TODO IMPLEMENTADO (§1–§17). La ronda 2 cerró con §12 GeckoLib 4
> (modelo geo + animaciones de El Silente y capa emisiva de ojos sobre GeckoLib)
> y §13 Reino de sombras (dimensión propia + Grieta del Umbral + Silente
> Verdadero como fuente de Corazones). Complementa a `DISENO.md` (Fases 1 y 2). Stack actual:
> MC **1.20.1**, Forge **47.2.0**, Java 17, mod id `elsilente`.
>
> Objetivo: pasar de *eventos de terror sueltos* a una **experiencia de terror sostenida**:
> presión ambiental continua, consecuencias sistémicas entre encuentros y defensas que
> exigen decisiones, no solo antorchas.

---

## Orden de prioridad

| # | Mejora | Prioridad | Esfuerzo |
|---|---|---|---|
| 1 | Skin 64×64 de la Sombra Débil (renderizado) | 🔴 Alta | Medio |
| 2 | Sistema de presencia acumulativa | 🔴 Alta | Medio |
| 3 | Alucinaciones client-side + niebla/vignette dinámicos | 🔴 Alta | Medio |
| 4 | El Silente apaga las antorchas antes de atacar | 🟠 Media | Bajo |
| 5 | Rastro del botín (caza del Cofre del Silente) | 🟠 Media | Bajo |
| 6 | Configuración Forge (`ForgeConfigSpec`) | 🟠 Media | Bajo |
| 7 | Defensas activas con coste (sal, campana, mejora del Símbolo) | 🟠 Media | Medio |
| 8 | La base deja de ser segura (abrir puertas) | 🟡 Media-baja | Bajo |
| 9 | Narrativa in-game: advancements + libros de lore | 🟡 Media-baja | Bajo |
| 10 | Música tensa por fases + sonido ambiental procedural | 🟡 Media-baja | Medio |
| 11 | Estructura de worldgen «Santuario del Silente» | 🟢 Baja | Alto |
| 12 | GeckoLib 4 + modelos de Blockbench | 🟢 Baja | Alto (ya aprobado) |
| 13 | Reino de sombras (fase endgame tras el Umbral) | 🟢 Baja | Muy alto |

---

## 1. 🎨 Renderizado de la skin de la Sombra Débil — de 16×16 a 64×64

**Situación actual (verificado en código):**

- [SombraDebilModel.java](src/main/java/com/elsilente/client/SombraDebilModel.java) usa un
  `HumanoidModel` **en miniatura** con cajas y UV reducidos:
  - cabeza `6×6×6` (cara frontal de solo **6×6 px** en (6,6)–(12,12)),
  - torso `8×8×4`, brazos `2×8×2`, piernas `4×6×4`.
- El layer se declara como atlas 64×64 y el PNG ([sombra_debil.png](src/main/resources/assets/elsilente/textures/entity/sombra_debil.png))
  mide 64×64, **pero el mapeo solo aprovecha una fracción del lienzo con detalle equivalente
  a una skin clásica de 16×16**: sin capas secundarias, sin espacio para textura de alta
  densidad y con una silueta que no aprovecha el formato moderno de skin de Minecraft.
- Resultado visible: la Sombra Débil se ve «plana» y de baja resolución justo en los planos
  cercanos donde más asusta (pesadilla al pie de la cama, patrulla a < 8 b).

**Objetivo:** renderizar la Sombra Débil con una **skin real en formato 64×64 de jugador
moderno**, no con un layout de detalle 16×16.

**Tareas:**

1. **Rehacer `SombraDebilModel.createBodyLayer()` con proporciones estándar 64×64:**
   - cabeza `8×8×8` → UV en (0,0) (cara frontal 8×8 en (8,8)),
   - torso `8×12×4` → UV en (16,16),
   - brazo der. / izq. `4×12×4` → UV en (40,16) y (32,48),
   - pierna der. `4×12×4` → UV en (0,16) y (16,48).
2. **Añadir capas overlay del formato 64×64** (hoy no existen):
   - `hat`/capucha → (32,0),
   - `jacket`/torso → (16,32),
   - mangas → (40,32),
   - pantalones → (0,32).
   La capa `hat` ya se declara vacía solo por exigencia de `HumanoidModel`; ahora se
   rellena (capucha rasgada/flotante con transparencia = muy efectiva para la silueta).
   Idea de arte: capa exterior semitransparente (aire/ceniza) que deje ver el cuerpo oscuro
   de debajo — el «ondulado» de la sombra puede vivir en el overlay.
3. **Ajustar la caja de colisión y la escala** del renderer: con proporciones de jugador
   completas, revisar `SombraDebilRenderer.scale()` (hoy 0,9×) y el `EntityDimensions` de
   [SombraDebilEntity.java](src/main/java/com/elsilente/entity/SombraDebilEntity.java) para
   conservar la silueta menuda y encorvada (mantener el balanceo fantasmal de `setupAnim`).
4. **Regenerar la textura en [scripts/generate_assets.py](scripts/generate_assets.py)**
   sobre el nuevo atlas: la función de la Sombra Débil debe pintar las regiones estándar
   (cara, torso con costuras, capa overlay) y **sus coordenadas UV DEBEN coincidir con
   `SombraDebilModel.java`** (misma regla que ya existe para `EYE_CORES` de El Silente).
   - Usar el flag `--keep-art` si hay textura hecha a mano que no se debe sobrescribir.
5. **Comprobación de sombras/emisión:** hoy el render es `MobRenderer` estándar; valorar si
   los ojos pálidos deben ir en una capa emisiva (como `el_silente_eyes.png`) una vez la
   cara pase de 6×6 a 8×8 px.

**Criterios de aceptación:**

- [ ] Textura `sombra_debil.png` en formato **64×64 de jugador** (cuerpo + overlay completo).
- [ ] `SombraDebilModel` con proporciones estándar y capas `hat/jacket/sleeves/pants` pintadas.
- [ ] Coordenadas UV sincronizadas entre el modelo Java y `generate_assets.py`.
- [ ] Silueta sigue siendo menuda/encorvada; pesadilla y patrulla se ven bien de cerca (< 4 b).
- [ ] `.\gradlew build` + prueba en cliente (`runClient`) sin errores de textura.

---

## 2. 🌫️ Sistema de presencia acumulativa

Un medidor **oculto** por jugador (mapa por UUID, mismo patrón que `AmbushHandler` y
`PENDING_SPAWNS`) que representa cuánto ha notado tu presencia el mundo de las sombras.

| Fuente (sube la presencia) | Fuente (la baja) |
|---|---|
| Emboscada del Silente | Amanecer con supervivencia |
| Despertar con pesadilla | Dormir sin incidentes |
| Estar en oscuridad (luz ≤ 7) de noche | Permanecer en luz ≥ 8 |
| Estar herido cerca de sombras | Derrotar al Umbral / usar Trofeo |

**Umbrales y efectos** (acumulativa, persistente por sesión en el jugador):

| Nivel | Efectos |
|---|---|
| 0–24 % | Comportamiento actual (sin cambios). |
| 25–49 % | Susurros y `shadow_idle` más frecuentes; sonidos ambientales falsos. |
| 50–74 % | Alucinaciones visuales; niebla más espesa de noche; luces que parpadean. |
| 75–100 % | Aumenta la probabilidad/ritmo de emboscadas; el Silente aparece en STALK en las sombras de tu base. |

**Dónde:** handler nuevo `event/PresenceHandler.java` (server tick), con valores enviados al
cliente para los efectos visuales. Todo configurable (ver §6).

---

## 3. 👁️ Alucinaciones, niebla y efectos de cámara (client-side)

- **Alucinaciones puramente visuales:** entidades falsas que solo existen en el render del
  cliente (una sombra al fondo que se disuelve al girar, un Silente que aparece en el borde
  del FOV y desaparece *antes* de que el servidor se entere). Coste de servidor: cero;
  respeta la filosofía ya escrita en `El silencio de las sombras.md` («se perciben de
  reojo»). Ideas: sonidos falsos reproducidos solo localmente, un bloque que « respira »,
  mensajes de chat fantasma en cursiva.
- **Niebla dinámica:** `ViewportEvent.RenderFog` para espesar la niebla de noche según el
  nivel de presencia y la distancia a la entidad más cercana.
- **Vignette y temblor:** overlay sutil de oscurecimiento de bordes y micro-temblor de
  cámara a < 4 b en CHASE (la «capa de miedo» opcional que quedó sin implementar en
  `DISENO.md` §1.2). Mantener cosmético: **no** aplicar efectos que confundan controles.
- **Pesadilla enriquecida:** al despertar con la mitad de la vida
  ([DreamHandler.java](src/main/java/com/elsilente/event/DreamHandler.java)), mostrar además
  del chat un overlay breve de alucinación (frame de niebla + sonido `nightmare`) en vez del
  mensaje de texto solo.

**Archivos a tocar:** clase nueva `client/` (overlay + niebla), registro en
[ClientSetup.java](src/main/java/com/elsilente/client/ClientSetup.java) con `Dist.CLIENT`.

---

## 4. 🔥 El Silente apaga tu luz antes de atacar

Hoy la luz solo lo repele *reativamente* (se disipa a ≥ 8). Invertir la dinámica: en fase
STALK, si no hay línea de visión y hay una fuente de luz a < 12 b, con cierta probabilidad
se desplaza hasta ella y la **sopla/apaga** (pathfinding hacia la antorcha, partícula de
humo, sonido de soplido, `LevelEvent` de extinción) antes de reanudar el acecho.

- **Por qué:** convierte tu base de un refugio seguro en una fortaleza que hay que *mantener*;
  es terror de manual (la luz que se apaga sola) y aprovecha que ya prefiere los marcos de
  puerta.
- **Dónde:** goal nuevo en [ElSilenteEntity.java](src/main/java/com/elsilente/entity/ElSilenteEntity.java)
  (`SnuffLightGoal`), con cap por entidad y configurable (§6). Nunca apagar en dificultad
  «pacífica» ni bases de otros jugadores en regiones protegidas sin config.

---

## 5. 🗺️ El botín deja rastro (ciclo completo del robo)

[TheftHandler.java](src/main/java/com/elsilente/event/TheftHandler.java) hoy esconde el
«Cofre del Silente» a 20–40 b y solo avisa con texto: es castigo sin caza.

- Hacer que el **Amuleto del Latido** también lata hacia el cofre robado (o soltar un
  **mapa manchado** que señale la zona), con la misma escala de intensidad por distancia
  que ya usa [AmuletHandler.java](src/main/java/com/elsilente/event/AmuletHandler.java).
- El cofre podría exigir el **Símbolo del Alba** o una acción para abrirse (no un
  clic derecho), y guardarse una localización por jugador en NBT/persistent data.
- **Resultado:** pérdida → caza → recuperación, en vez de pérdida arbitraria.

---

## 6. ⚙️ Configuración Forge (`ForgeConfigSpec`)

Nada está configurado hoy: frecuencias, daños y caps están hardcodeados. Archivo nuevo
`config/ElSilenteConfig.java` registrado en `Mod` con `ModConfigEvent`:

- `general.ambushChance` / `general.ambushCooldownTicks` (hoy 0.20 y 12000 fijos).
- `general.presenceEnabled` (§2), `general.snuffLightsEnabled` (§4).
- `spawns.maxShadowsPerPlayer` (hoy 6), pesos de spawn, nivel de luz.
- `difficulty.silenteDamage`, `theftEnabled`, `theftMinItems`.
- **Multiplayer:** caps estrictos por UUID (mismo patrón que `PENDING_SPAWNS`); nada de
  spawning continuo sin techo.

---

## 7. 🛡️ Defensas activas con coste

La luz es hoy la única respuesta pasiva. Añadir opciones que obliguen a elegir:

| Ítem | Efecto | Coste / límite |
|---|---|---|
| **Línea de sal** (bloque) | Impide el spawn natural de Sombras en su radio (10–15 b). | Se consume con el tiempo/lluvia; no detiene emboscadas. |
| **Campana de vigilia** | Al sonar, cancela la emboscada programada de esa noche. | Atrae Sombras Débiles esa misma noche (trade-off). |
| **Símbolo del Alba mejorado** | Cargas de luz sagrada: daña también a El Silente y disipa Sombras a distancia. | Consumible/recarga con Corazón Silente. |

**Registros:** [ModItems.java](src/main/java/com/elsilente/registry/ModItems.java),
[ModBlocks.java](src/main/java/com/elsilente/registry/ModBlocks.java) (si hay bloque),
lang `es_es` + `en_us` **en sincronía**, recetas nuevas, texturas vía `generate_assets.py`.

---

## 8. 🚪 La base deja de ser segura

El Silente ya prefiere los marcos de puerta; el salto natural es **cruzarlas**: goal de
abrir puertas (o rasgarlas con sonido de garras) cuando acecha a < 8 b. Complemento barato
y muy efectivo para el terror doméstico; condicionar a que no haya línea de visión y a la
config (§6).

---

## 9. 📖 Narrativa in-game (advancements + lore)

Hoy todo el conocimiento vive fuera del juego (README/RITUAL). Añadir:

- **Advancements** (recurso `data/elsilente/advancement/`) que enseñen las mecánicas:
  *«Algo te observaba mientras dormías»*, *«Sobrevive a una emboscada»*, *«Recupera el
  botín»*, *«Invoca al Umbral»*, *«Derrota al Umbral»*. Textos en español (y `en_us`).
- **Libros de lore** en ruinas/cofres (§11) que justifiquen el ritual y las debilidades,
  en vez de que el jugador tenga que leer el README.

---

## 10. 🎵 Música por fases y sonido ambiental procedural

- **Loop de persecución** que arranca con el grito y frena al desvanecerse (sonido
  `stream: true` en `sounds.json`, o tag de música reutilizando el sistema de jukebox).
- **Silencio antes del ataque:** suppressión breve del ambiente cuando entra en STALK a
  < 10 b (el silencio asusta más que el grito).
- Ampliar [scripts/generate_assets.py](scripts/generate_assets.py) con bucles de cueva
  reaccionando a la presencia (§2), ecos y versiones estéreo de `whisper` para mejor
  posicionamiento. Nuevos eventos de sonido → registrar en
  [ModSounds.java](src/main/java/com/elsilente/registry/ModSounds.java) + `sounds.json` +
  subtítulos en ambos lang.

---

## 11. 🏚️ Estructura de worldgen: «Santuario del Silente»

Estructura pequeña generada en Overworld (plantilla `.nbt` en `data/elsilente/structures/`):
ruinas con altar roto (tierra de almas agrietada), lápida, libro de lore y un cofre con un
Corazón Silente / piezas del ritual. Da **descubrimiento en exploración**, no solo combate.
Cuidado con el rendimiento: peso de generación bajo y compatibilidad con `SpawnAudit`.

---

## 12. 🧩 GeckoLib 4 + modelos de Blockbench *(ya aprobado en DISENO.md)*

Pendiente desde la Fase 1: dependencia
`software.bernie.geckolib:geckolib-forge-1.20.1:4.4.9` (verificar última 4.x estable),
`GeoEntityRenderer`, animaciones de Blockbench y **rehacer la capa emisiva de ojos**
(blanco STALK / rojo CHASE) sobre el sistema de color de GeckoLib. Si se cambia el atlas UV,
actualizar `scripts/generate_assets.py` (o arte manual con `--keep-art`). La migración de
la Sombra Débil (§1) debe quedar hecha **antes o junto** a este paso para no rehacer dos veces
el modelo.

---

## 13. 🌀 Reino de las sombras (apuesta grande)

Que la derrota del Umbral abra un **portal/reino de sombras** (dimensión propia o efecto de
espacio a nivel de bloque) en vez de agotar el contenido en un botín final. Fase endgame:
fuente de los Corazones, variantes del Silente y la versión «verdadera» del jefe. Es el
trabajo más grande del documento; solo después de §1–§7.

---

## 14. 🎮 Pack de jugabilidad: entidades e items en el mundo

Mejoras de sensación de juego sin dependencias nuevas, verificadas con
`gradlew build` + `runClient`:

| Pieza | Qué cambia |
|---|---|
| **Umbral: slam** | En Fase 2, cada 8 s (5 s enfurecido) golpea el suelo con 0,8 s de telegrado (almas + rugido grave): 6 HP + empuje + oscuridad en 5 b. |
| **Umbral: enrage** | Al 25% de vida ruge, +27% de velocidad y slam más frecuente. |
| **Zona segura del Trofeo** | El Silente no entra en 12 b alrededor de un Trofeo del Umbral (retirada con humo, sin teletransporte/apagar puertas/saltar dentro, no nace ahí); si el jugador está dentro, espera mirando en el borde. |
| **Sombra: telegrafo** | Al acumular 8/10 HP muta a la vista: almas cada 0,5 s, susurro agudo y +velocidad hasta evolucionar. |
| **Corazón Silente** | Uso activo: recupera 3 corazones consumiéndolo, +25 de presencia y programa una manifestación de El Silente en 60-150 s (5 min de enfriamiento). |
| **Lámpara: destello** | Clic derecho: empuja las Sombras a 12 b con fogonazo (15 s de enfriamiento). |
| **Guadaña: almas** | Mata con ella → 1 alma (máx. 5); llena, brilla y el próximo golpe libera +8 y un estallido de 4 a 5 b. |

---

## ⚠️ Riesgos y comprobaciones comunes

1. **Sincronía UV modelo ↔ script:** toda textura generada debe coincidir con el modelo
   Java (regla ya establecida para `EYE_CORES`; ahora también para la Sombra Débil, §1).
2. **Sleep-blocker:** la Sombra Débil **no** debe heredar de `Monster` (bloqueo de sueño en
   `ServerPlayer.startSleepInBed`). Al cambiar su modelo no se toca la clase de entidad,
   pero si se amplía la hitbox revisar los radios de la mecánica del sueño (8 b).
3. **Multiplayer:** contadores/umbrales por UUID, con caps estrictos.
4. **Rendimiento client-side:** alucinaciones y niebla baratas; nada de entidades falsas
   con AI, solo render.
5. **Lang:** mantener `es_es.json` y `en_us.json` en sincronía; preferir `\u00c9` en `.java`.
6. **Validación:** sin tests unitarios → `.\gradlew build` + `.\gradlew runClient` +
   lectura de `run/logs/latest.log`.

---

## ✅ Checklist de codificación

**Prioridad 1**
- [x] Skin 64×64 de la Sombra Débil: modelo con proporciones estándar + capas overlay
- [x] Textura regenerada en `generate_assets.py` con UV sincronizadas (§1)
- [x] Revisión de escala/hitbox (mantenida 0,9× / 0,6×1,7)

**Prioridad 2**
- [x] `PresenceHandler` (presencia por UUID, umbrales, fuentes)
- [x] Alucinaciones client-side + niebla dinámica + vignette
- [x] Overlay de pesadilla al despertar (`NightmareFlashPacket` + `ClientNightmare`)

**Prioridad 3**
- [x] `SnuffLightGoal` (apagar antorchas) + config
- [x] Rastro del botín (amuleto → Cofre del Silente)
- [x] `ForgeConfigSpec` con claves de §6
- [x] Defensas con coste (sal, campana, Símbolo mejorado)

**Prioridad 4**
- [x] Puertas + advancements/lore + música por fases
- [x] Estructura «Santuario del Silente»
- [x] GeckoLib 4.4.9 (junto a §1): `ElSilenteGeoModel` + `el_silente.geo.json` +
      animaciones (stalk/stalk_walk/chase_idle/chase_walk/attack) + capa emisiva
      de ojos con `GeoRenderLayer` y `RenderType.eyes` (blanco STALK / rojo CHASE)
- [x] Reino de las sombras (fase endgame): dimensión `elsilente:reino_sombras`
      (datapack + `ReinoSombrasEffects`), Grieta del Umbral (portal al pisar,
      ida/vuelta con posición de retorno en NBT) y Silente Verdadero
      (120 HP, 2 Corazones garantizados, spawns del bioma `llanura_ceniza`)

**§14 Pack de jugabilidad (entidades e items)**
- [x] Umbral: slam con telegrado + enrage <25%
- [x] Zona segura del Trofeo para El Silente
- [x] Telegrafo de evolución de la Sombra Débil
- [x] Corazón Silente con uso activo (riesgo/recompensa)
- [x] Lámpara con destello activo
- [x] Guadaña con carga de almas

**§15 Terror sostenido: nemesis, noches especiales y defensas nuevas**
- [x] **Nemesis persistente** (`NemesisHandler`): rencor 0–100 por jugador en sus
      datos persistentes; sube al morir a manos de El Silente (+15), al ser
      emboscado (+5) y en las pesadillas (+5); baja al derrotarlo (−20 / −40 el
      Silente Verdadero). Hasta +50 % de emboscada; a 75 aparece **marcado**
      (más rápido e insensible a la mirada, persistido en NBT).
- [x] **Eventos de noche** (`NightEventsHandler`): Noche de Vigilia (luna llena,
      emboscadas ×2) y Noche de Cosecha (cada 11 días, emboscadas ×3 y robo
      doble), anunciadas de forma sutil; sección `events` en la config.
- [x] **Espejo de Obsidiana** (`EspejoObsidianaItem`): destierra a El Silente a
      ≤16 b (16 usos, 10 s de enfriamiento). Textura 64×64 por SDF.
- [x] **Incienso de Calma** (`IncensoCalmaItem` + `IncenseHandler`): aura de
      30 s sin persecución ni emboscadas (presencia −15). Textura 64×64 por SDF.
- [x] **Círculo de sal**: consagrar una Línea de sal con un Corazón Silente
      amplía su radio a 24 b (`defenses.saltCircleRadius`), persistido en
      `SaltBarrierData`.

**Ronda 3 — correcciones de `REVISION.md` y accesibilidad**
- [x] `SimboloAlbaItem` irrompible (NBT `Unbreakable`; §5.2).
- [x] `Spawns.findChestSpot` evita granjas y caras no sólidas (§4.7).
- [x] `ClientPacketBridge`: el código común no importa `com.elsilente.client.*`
      (servidor dedicado seguro).
- [x] HUD de presencia + pesadilla configurable (`presence.presenceHud`,
      `general.nightmareEnabled`, `general.nightmareHealthFraction`).

**§16 Explorar el reino de las sombras (pack de incentivos)**
Objetivo: que cruzar la Grieta valga la pena más allá de farmear Corazones.

- [x] **Ceniza Silente** (item): material exclusivo del reino. La sueltan los
      Silentes Verdaderos (1–3) y los cofres de las ruinas. Sirve para
      **consagrar** una Línea de sal, **reparar** el Espejo de Obsidiana en el
      yunque y **atar** Pergaminos de retorno.
- [x] **Brújula de Ceniza** (item): dentro del reino señala la Grieta de vuelta
      (mensaje + rastro de partículas). Fuera del reino no marca nada.
- [x] **Pergamino de Retorno** (item): vuelve de un uso al punto de entrada
      (se consume). Pensado para no perderse tras adentrarse.
- [x] **Monolito de Ceniza** y **Cripta de los Vigilantes**: dos ruinas de
      worldgen propias del bioma `llanura_ceniza` (NBT 1.20.1 generado por
      `scripts/generate_assets.py`, `structure_set` `reino_ruinas`), con cofres
      de botín propio y el *diario de los Vigilantes* como lore.
- [x] **Tormenta de ceniza** (`AshStormHandler`): evento del reino cuya
      frecuencia y dureza **escalan con la distancia a la Grieta** (idea 4);
      lejos de la salida puede despertar al jefe.
- [x] **La mirada no basta** (idea 5): en su reino, el Silente Verdadero no se
      disuelve por mirarlo; solo lo paran el acero, el espejo, la sal o la huida.
- [x] **Rey Silente** (idea 7): jefe del reino reutilizando el Silente Verdadero
      (200 HP, barra de jefe, persistente). Ritual de invocación:
      obsidiana llorona + Corazón Silente.
- [x] **Corazón Verdadero** (idea 9): trofeo del jefe; al consumirlo cura del
      todo y concede visión nocturna, resistencia y regeneración duraderas.
- [x] **Advancement** `rey_silente` (idea 10), concedido por código.
- [x] Config nueva en `endgame`: `realmAshStorm`, `realmAshStormPeriodTicks`,
      `realmPressureRadius`.

**§17 Jefes del reino: El Celador y La Madre de Cenizas**
Objetivo: dos peleas de jefe opuestas entre sí y coherentes con la ceniza, sin
tocar el portal (la Grieta sigue siendo cosa del Umbral).

- [x] **El Celador** (`CeladorEntity`, 450 HP): guardián encorazado con
      **guardia** (120 puntos, −70 % de daño mientras dura). Cada golpe la gasta;
      al agotarse entra en **estupor** 80 ticks (daño pleno, ×1,5 en Fase 2) y al
      salir recarga al 60 %. Embestida en línea recta y, al 25 %, rugido + onda
      de ceniza (daño + empuje + Oscuridad).
- [x] **La Madre de Cenizas** (`MadreCenizasEntity`, 420 HP): invocadora que se
      **cura con cada Sombra Débil viva** (4 HP por sombra a ≤16 b cada 2 s). Sus
      sombras llevan la marca `ElSilenteMadreAdd`: son mortales con cualquier
      arma y no se disipan por luz (las salvajes siguen pidiendo el Símbolo). Al
      50 % **absorbe** sus sombras (10 HP cada una) y baja a cuerpo a cuerpo con
      slam de área; al 30 % invoca **dos El Silentes** y desata la ceniza.
- [x] **Arenas de worldgen** (`arena_celador`, `arena_madre_cenizas`): dos
      `jigsaw` del reino (structure_set `reino_arenas`, spacing 40 / separation
      12) con el altar de invocación en el centro: `soul_sand` para El Celador y
      `magma_block` para La Madre.
- [x] **Invocación** (`BossInvocationHandler`): Corazón Silente en la mano sobre
      el altar, dentro del reino; consume el corazón (salvo creativo) y se bloquea
      si ya hay un jefe del reino a <96 b. Nunca aparecen de forma natural
      (`SpawnPlacements` anti-NATURAL) y **nunca** se desvanecen.
- [x] **Drops** con loot table propia: `nucleo_celador` y `corona_cenizas`
      (trofeos con flavor) + oro, huesos, lágrimas de ghast e incienso.
- [x] **Sello del Umbral** (`SelloUmbralItem`): artefacto final pasivo al derrotar
      a los DOS jefes (advancement `sello_umbral` concedido por código,
      idempotente). Mientras se lleva: pulso de Fuerza + Resistencia cada 5 s y
      disipa la Oscuridad. No abre ningún portal.
- [x] **Advances** `derrota_celador`, `derrota_madre_cenizas` y `sello_umbral`;
      **sonidos** propios (rugidos, quiebre de guardia, invocación y absorción),
      texturas de entidad/item y NBT de arenas generados por
      `scripts/generate_assets.py`.
- [x] Modelos `HumanoidModel` (sin GeckoLib): `CeladorModel` y
      `MadreCenizasModel`, con atlas 64×64 documentado y alineado con el script.
- [x] Config nueva en `endgame`: `realmBossesEnabled`, `realmBossesHealthScale`.
- [x] `ReinoHandler` no abre la Grieta con estos jefes (solo `UmbralEntity`).

**§18 Mecánicas de mobs (recordables / legibles)**
Objetivo: hacer a cada mob más reconocible sin romper sus reglas base.

- [x] **Sombra Débil** (3 fases): evolución por escalones (6/8/10) con aviso
      visual/sonoro progresivo, decaimiento de carga si el jugador se ilumina o
      se aleja, mimetismo sonoro ocasional, pulso breve de oscuridad a quien
      sostiene una luz muy cerca y "coro" (varias sombras cercanas se coordinan
      con un impulso corto). Reacción cruzada capada: si ya hay un El Silente
      cerca, la sombra no evoluciona (evita bola de nieve) y se disipa.
- [x] **El Silente**: firma sonora/visual más marcada cuando es némesis,
      "robo de sonido" previo al reveal cercano, escalada por miradas repetidas
      (las primeras miradas lo reposicionan en vez de disolverlo al instante)
      y adaptación explícita a sal/rutas en la variante Verdadera/Rey (rodea la
      línea de sal en lugar de bloquearse).
- [x] **Rey Silente**: regla alterna telegráfica (ventanas en que solo sangra
      si lo miras / solo si apartas la vista) con aviso sonoro y de partículas.
- [x] **Umbral**: ya contaba con telegráfico de slam y enrage de oscuridad;
      se mantiene la lectura de arena (zona marcada antes del impacto).
- [x] **El Celador**: ventana de castigo por golpe trasero/embestida fallida,
      pulso de ancla que castiga moverse, y reconocimiento del Sello del Umbral
      (rugido/agresividad al detectar al portador).
- [x] **La Madre de Cenizas**: lazos visibles al curarse de sombras, aturdimiento
      breve al romper lazos (stagger), absorción canalizada/interrumpible por
      daño, y zona de ceniza temporal en enrage (ralentiza en la arena).
- [x] Config nueva en mob_mechanics: toggles por mecánica (default 	rue).