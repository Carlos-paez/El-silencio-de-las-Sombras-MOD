# memory.md — El Silente de las Sombras

Notas de sesión y contexto rapido del proyecto. Fuente de verdad del codigo: el
propio repo y `AGENTS.md`; esto solo resume estado y pendientes.

## Estado

- Ronda de revision/optimizacion completa (Fases A-D): worldgen 1.20.1 corregido,
  side-safety y limpieza de mapas estaticos, rendimiento de `SaltBarrier` y
  teleport del reino, loot tables de bloque nuevas (`linea_sal`, `trofeo_umbral`).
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

## Pendientes de decision de diseno (no implementado)

- `santuario.nbt`: el cofre usa botin estatico en el NBT, no loot table. Migrarlo a `chests/santuario` exigiria regenerar el NBT por script (`generate_structure()`).
- Balance actual elegido en esta ronda: `linea_sal` suelta con 50 % (`random_chance`); `trofeo_umbral` suelta siempre al picar (facil de farmear; candidato a endurecer con herramienta/requisito).
- Arboles del bosque de ceniza: solo `minecraft:dark_oak`; el filtro `would_survive` ya evita flotar en bordes.

## Gotchas (recordatorio)

- GeckoLib 4.4.9 + `runClient`: sin `mixin.env.disableRefMap` crashea en "Initializing game" (bernie-g/geckolib#746).
- El codigo comun nunca importa `com.elsilente.client.*`; usar `ClientPacketBridge`.
- `gradlew gameTestServer` crashea si no hay gametests registrados (no hay).
