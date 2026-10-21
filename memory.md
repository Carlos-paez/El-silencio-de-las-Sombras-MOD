# memory.md — El Silente de las Sombras

Notas de sesión y contexto rapido del proyecto. Fuente de verdad del codigo: el
propio repo y `AGENTS.md`; esto solo resume estado y pendientes.

## Estado

- Ronda de revision/optimizacion completa (Fases A-D): worldgen 1.20.1 corregido,
  side-safety y limpieza de mapas estaticos, rendimiento de `SaltBarrier` y
  teleport del reino, loot tables de bloque nuevas (`linea_sal`, `trofeo_umbral`).
- Ronda §17 completa: dos jefes del reino (**El Celador** con guardia/estupor y
  **La Madre de Cenizas** que se cura de sus sombras), dos arenas de worldgen
  (`reino_arenas`), artefacto final **Sello del Umbral**, advances, sonidos y
  texturas procedurales. `gradlew build` en verde.
- Sin tests unitarios ni CI: la verificacion es `gradlew build` + arranque de
  `runServer` y revisión del log.

## Comandos clave

- Build: `export JAVA_HOME="C:/Users/Usuario/.gradle/jdks/eclipse_adoptium-17-amd64-windows/jdk-17.0.20.1+1"` y luego `./gradlew build` (el `java` por defecto es 26 y rompe Gradle 8.1.1).
- Servidor dev: `./gradlew runServer`; cliente: `./gradlew runClient` (requiere `mixin.env.disableRefMap=true`, ya en build.gradle — no quitar).
- Assets: `python scripts/generate_assets.py` regenera texturas/sonidos/NBT. Para no regenerar sonidos: `--textures-only`.
- El daemon de Gradle esta desactivado: los builds son lentos; usar timeouts amplios.

## Bugs de worldgen verificados contra el jar de 1.20.1

- Tree feature correcto: `minecraft:dark_oak` (NO `tree_dark_oak`, que es de 1.20.5+; invalido = el mundo no carga).
- `ambient_sound` del bioma: no existen loops de Overworld; usar uno del Nether (`minecraft:ambient.soul_sand_valley.loop` en `bosque_ceniza`).
- Fondo de advancement: `backgrounds/dark.png` no existe; usar `adventure.png`/`stone.png` (si no, textura magenta).

## Notas de la ronda §17 (jefes del reino)

- Invocacion solo en `elsilente:reino_sombras`: Corazon Silente en la mano sobre
  `soul_sand`/`soul_soil` (Celador) o `magma_block` (Madre). Consume el corazon
  salvo en creativo y se bloquea con otro jefe a <96 b. Nunca naturales.
- Numeros clave: Celador 450 HP, guardia 120 (x0.3 de dano recibido), estupor 80
  ticks, recarga 60 %; Madre 420 HP, +4 HP por Sombra viva cada 2 s (16 b),
  absorcion 10 HP/sombra al 50 %, 2 El Silentes al 30 %.
- Persistencia en NBT (`Guard`, `PhaseTwoRoared`, `Enraged`, `Absorbed`), sin
  despawn (`checkDespawn` vacio) y sin abrir la Grieta (`ReinoHandler` solo
  reacciona a `UmbralEntity`).
- El Sello se entrega en `AdvancementHandler` al completar los DOS advances de
  jefe; es idempotente porque el propio advance `sello_umbral` hace de flag.
- Assets: `make_celador`, `make_madre_cenizas`, `make_nucleo_celador`,
  `make_corona_cenizas`, `make_sello_umbral`, 5 sonidos y `make_arena_*_nbt` en
  `scripts/generate_assets.py`. Las UV de `CeladorModel`/`MadreCenizasModel` y el
  script deben ir siempre en pareja.

## Pendientes de decision de diseno (no implementado)

- `santuario.nbt`: el cofre usa botin estatico en el NBT, no loot table. Migrarlo a `chests/santuario` exigiria regenerar el NBT por script (`generate_structure()`).
- Balance actual elegido en esta ronda: `linea_sal` suelta con 50 % (`random_chance`); `trofeo_umbral` suelta siempre al picar (facil de farmear; candidato a endurecer con herramienta/requisito).
- Arboles del bosque de ceniza: solo `minecraft:dark_oak`; el filtro `would_survive` ya evita flotar en bordes.

## Gotchas (recordatorio)

- GeckoLib 4.4.9 + `runClient`: sin `mixin.env.disableRefMap` crashea en "Initializing game" (bernie-g/geckolib#746).
- El codigo comun nunca importa `com.elsilente.client.*`; usar `ClientPacketBridge`.
- `gradlew gameTestServer` crashea si no hay gametests registrados (no hay).
