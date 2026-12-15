# Advanced Pickaxe Enchantments

[![build](https://github.com/YungPlant/advanced-pickaxe-enchantments/actions/workflows/build.yml/badge.svg)](https://github.com/YungPlant/advanced-pickaxe-enchantments/actions/workflows/build.yml)
![Minecraft 26.4](https://img.shields.io/badge/Minecraft-26.4-62b47a)
![Fabric](https://img.shields.io/badge/loader-Fabric-dbd0b4)
![License MIT](https://img.shields.io/badge/license-MIT-blue)

Mod de **Fabric** para **Minecraft 26.4** que añade cuatro encantamientos de pico: **Auto Smelt**, **Vein Miner**,
**Excavator** y **Telekinesis**. Están pensados para funcionar juntos en el mismo pico sin duplicar objetos ni
experiencia, y toda la lógica se ejecuta y se valida en el servidor.

*English: Fabric mod for Minecraft 26.4 adding Auto Smelt, Vein Miner, Excavator (3x3) and Telekinesis pickaxe
enchantments that stack without duplicating drops or XP. Server-authoritative, configurable, multiplayer-ready.*

---

## Características

- 4 encantamientos **data-driven** (registro oficial de encantamientos de Minecraft): funcionan en la mesa de
  encantamientos, el yunque, los libros encantados, el botín de cofres y los intercambios de los aldeanos bibliotecarios.
- **Auto Smelt** basado en las **recetas reales del horno** (`minecraft:smelting`), sin lista fija: funciona con
  cualquier receta vanilla, de datapack o de otros mods, y otorga la **experiencia exacta del horno**.
- **Vein Miner** con búsqueda en anchura limitada (bloques, radio y presupuesto de inspección).
- **Excavator** 3x3 orientado según la cara minada, que respeta la dureza, las herramientas y los bloques especiales.
- **Telekinesis** con gestión correcta del inventario: rellena pilas parciales, usa huecos libres y deja en el suelo
  solo lo que no cabe.
- Cada bloque extra se rompe a través del método vanilla del servidor (`ServerPlayerGameMode#destroyBlock`), por lo que
  se respetan **Fortuna, Toque de seda, Irrompibilidad**, estadísticas, hambre, modo aventura y los mods de protección
  de terreno que usan `PlayerBlockBreakEvents` de Fabric API.
- Configuración JSON con validación de valores y recarga en caliente (`/pickaxeenchants reload`).
- Traducciones: inglés y español (es_es, es_mx, es_ar, es_cl, es_uy, es_ve, es_ec).
- 31 pruebas automáticas en un servidor real + 1 prueba de extremo a extremo con un cliente real (un jugador y servidor
  dedicado).

## Encantamientos

### Auto Smelt (Autofundición) — nivel I
Los objetos que suelta el bloque se funden automáticamente con la receta del horno correspondiente:

| Bloque minado | Resultado |
|---|---|
| Mena de hierro / de profundidad | Lingote de hierro |
| Mena de oro | Lingote de oro |
| Mena de cobre | Lingotes de cobre (uno por cada cobre en bruto, multiplicado por Fortuna) |
| Arena / arena roja | Vidrio |
| Piedra (suelta roca) | Piedra |
| Mena de ancestral (Ancient Debris) | Fragmento de netherita |
| Cualquier bloque cuyo drop tenga receta de fundición | Su resultado |

- **Experiencia**: se otorga la experiencia de la receta por cada objeto fundido, con el **mismo redondeo que el horno**
  (parte entera garantizada + parte decimal como probabilidad). La experiencia propia del bloque (p. ej. carbón,
  diamante, redstone) se mantiene aparte, igual que en vanilla, sin duplicarse.
- **Fortuna**: compatible. Fortuna se aplica primero (tabla de botín vanilla) y después se funde cada objeto, así que
  Fortuna III multiplica los lingotes.
- **Toque de seda**: por defecto **tiene prioridad** (no se funde nada; obtienes la mena). Configurable con
  `compatibility.autoSmeltWithSilkTouch = "SMELT_SILK_TOUCH_DROPS"` para fundir también lo obtenido con Toque de seda.

### Vein Miner (Minero de vetas) — niveles I a III
Al romper un mineral se rompen automáticamente los bloques del **mismo mineral** conectados (incluidas diagonales).
Las variantes de profundidad cuentan como la misma veta (hierro + hierro de profundidad), y la piedra u otros minerales
alrededor no se tocan.

- Solo empieza en bloques de la etiqueta `#advanced_pickaxe_enchantments:vein_mineable`
  (`#minecraft:ores`, `#c:ores` y Ancient Debris), ampliable por configuración.
- Usa el mismo pico y sus encantamientos (Fortuna, Toque de seda, Auto Smelt, Telekinesis) para cada bloque.
- Requiere el nivel de pico correcto: un pico de madera no "vetea" diamantes.

### Excavator (Excavador) — niveles I a III
Rompe un área **3x3** centrada en el bloque minado y orientada según la cara:

- **Pared** → área vertical sobre la pared.
- **Suelo / techo** → área horizontal, alineada con la dirección hacia la que mira el jugador.
- Solo rompe bloques **minables con pico** (`#minecraft:mineable/pickaxe`) que el pico pueda extraer legítimamente.
- Respeta la **dureza**: no rompe bloques mucho más duros que el original (por defecto +3,0; la obsidiana no cae al
  excavar piedra) ni bloques irrompibles.
- **Nunca** rompe bloques con entidad de bloque (cofres, hornos, tolvas, carteles, generadores...) ni los de la etiqueta
  `#advanced_pickaxe_enchantments:excavator_excluded` (spawners, cajas de shulker, yunques, faros, etc.).

### Telekinesis (Telequinesis) — nivel I
Los objetos obtenidos van directamente al inventario:

- Primero completa pilas parciales, luego usa huecos libres.
- Lo que no cabe cae al suelo de forma normal (nunca se elimina nada).
- Funciona con Auto Smelt, Vein Miner y Excavator, y con los drops especiales de otros encantamientos o mods que usen
  el sistema de drops de bloques.
- Opcionalmente (activado por defecto) los orbes de experiencia aparecen junto al jugador, así Reparación sigue
  funcionando de forma normal.

## Tabla de niveles

| Encantamiento | Niveles | Efecto por nivel (valores por defecto) | Peso | Coste en yunque |
|---|---|---|---|---|
| Auto Smelt | I | Funde los drops con recetas de horno | 2 | 4 |
| Vein Miner | I – III | I: 16 bloques, radio 4 · II: 32 bloques, radio 6 · III: 64 bloques, radio 8 | 1 | 8 |
| Excavator | I – III | Área 3x3 en todos los niveles. Probabilidad de gastar durabilidad por bloque extra: I 100 % · II 75 % · III 50 % (Irrompibilidad se aplica además) | 1 | 8 |
| Telekinesis | I | Drops y experiencia directamente al jugador | 2 | 4 |

Los cuatro encantamientos son compatibles entre sí y con Fortuna, Toque de seda, Eficiencia, Irrompibilidad y
Reparación. Si un pico tiene Vein Miner y Excavator, en minerales actúa Vein Miner y en el resto Excavator
(configurable).

**Orden de aplicación por bloque:** determinar bloques → comprobar permisos y condiciones → calcular drops (tabla de
botín vanilla) → Fortuna / Toque de seda → Auto Smelt → Telekinesis → drops restantes al suelo → durabilidad.

## Requisitos

| Componente | Versión |
|---|---|
| Minecraft | 26.4 |
| Fabric Loader | 0.20.1 o superior |
| Fabric API | 0.169.4+26.4 o superior |
| Java | 25 o superior |

## Instalación

1. Instala [Fabric Loader](https://fabricmc.net/use/installer/) para Minecraft 26.4.
2. Descarga [Fabric API](https://modrinth.com/mod/fabric-api) para 26.4.
3. Descarga `advanced-pickaxe-enchantments-1.0.0.jar` desde la
   [última Release](https://github.com/YungPlant/advanced-pickaxe-enchantments/releases/latest).
4. Copia ambos `.jar` en la carpeta `mods` de tu instalación (`%APPDATA%\.minecraft\mods` en Windows).
5. Inicia el juego con el perfil de Fabric.

Para obtener los encantamientos: mesa de encantamientos, libros de bibliotecarios, cofres de botín, o con comandos:

```
/give @s minecraft:netherite_pickaxe[minecraft:enchantments={"advanced_pickaxe_enchantments:auto_smelt":1,"advanced_pickaxe_enchantments:vein_miner":3,"advanced_pickaxe_enchantments:excavator":3,"advanced_pickaxe_enchantments:telekinesis":1}]
/enchant @s advanced_pickaxe_enchantments:vein_miner 3
```

## Configuración

El archivo `config/advanced_pickaxe_enchantments.json` se crea al primer arranque. Los valores se validan y se limitan
a rangos seguros (máximo absoluto de 256 bloques por activación, radio 16 y área 9x9). Se recarga al iniciar cada
mundo/servidor o con `/pickaxeenchants reload` (nivel de permiso 2). `/pickaxeenchants` muestra el estado.

```json
{
  "autoSmelt": {
    "enabled": true,
    "giveExperience": true,
    "experienceMultiplier": 1.0,
    "excludedItems": []
  },
  "veinMiner": {
    "enabled": true,
    "activation": "NOT_SNEAKING",
    "maxBlocksPerLevel": [16, 32, 64],
    "maxRadiusPerLevel": [4, 6, 8],
    "includeDiagonals": true,
    "matchOreVariants": true,
    "additionalBlocks": [],
    "excludedBlocks": []
  },
  "excavator": {
    "enabled": true,
    "activation": "NOT_SNEAKING",
    "areaSize": 3,
    "maxHardnessDifference": 3.0,
    "excludeBlockEntities": true,
    "excludedBlocks": []
  },
  "telekinesis": {
    "enabled": true,
    "collectExperience": true,
    "playPickupSound": true,
    "dropOverflowAtPlayer": false
  },
  "durability": {
    "extraBlocksConsumeDurability": true,
    "excavatorCostChancePerLevel": [1.0, 0.75, 0.5],
    "veinMinerCostChancePerLevel": [1.0, 1.0, 1.0],
    "preventToolBreaking": true,
    "minRemainingDurability": 1
  },
  "compatibility": {
    "autoSmeltWithSilkTouch": "SILK_TOUCH_PRIORITY",
    "veinMinerOverridesExcavator": true,
    "allowVeinMinerWithExcavator": true,
    "autoSmeltAppliesToAreaBlocks": true,
    "telekinesisAppliesToAreaBlocks": true
  }
}
```

| Opción | Descripción |
|---|---|
| `*.enabled` | Activa o desactiva el efecto. Un encantamiento desactivado deja de funcionar y deja de ofrecerse en la mesa de encantamientos. |
| `autoSmelt.giveExperience` / `experienceMultiplier` | Experiencia del horno al fundir (1.0 = exactamente vanilla). |
| `autoSmelt.excludedItems` | IDs de objetos que nunca se funden, p. ej. `"minecraft:cobblestone"`. |
| `*.activation` | `ALWAYS`, `SNEAKING` (solo agachado) o `NOT_SNEAKING` (agáchate para minar un solo bloque). |
| `veinMiner.maxBlocksPerLevel` / `maxRadiusPerLevel` | Límite de bloques (incluido el primero) y distancia máxima por eje, para los niveles I/II/III. |
| `veinMiner.additionalBlocks` / `excludedBlocks` | IDs (`minecraft:glowstone`) o etiquetas (`#c:ores/quartz`) añadidos o excluidos. |
| `excavator.areaSize` | Lado del área (impar, 1–9). Por defecto 3 (3x3). |
| `excavator.maxHardnessDifference` | Diferencia de dureza máxima respecto al bloque minado. |
| `excavator.excludeBlockEntities` / `excludedBlocks` | Protección de cofres, hornos, etc. y lista de bloques/etiquetas excluidos. |
| `telekinesis.*` | Experiencia al jugador, sonido de recogida y dónde caen los objetos que no caben. |
| `durability.*` | Si los bloques extra gastan durabilidad, probabilidad por nivel y protección para no romper el pico. |
| `compatibility.*` | Interacción con Toque de seda, prioridad Vein Miner / Excavator y si Auto Smelt / Telekinesis afectan a los bloques del área. |

## Compatibilidad

- **Fortuna, Toque de seda, Irrompibilidad, Eficiencia y Reparación**: compatibles (se aplican por el sistema vanilla).
- **Datapacks y mods**: Auto Smelt usa cualquier receta de fundición registrada; Vein Miner reconoce `#c:ores`
  (etiquetas convencionales de Fabric) y `#minecraft:ores`; ambas listas son ampliables por etiquetas de datapack
  (`data/advanced_pickaxe_enchantments/tags/block/vein_mineable.json` y `excavator_excluded.json`).
- **Protección de terrenos**: cada bloque extra pasa por `PlayerBlockBreakEvents.BEFORE` de Fabric API, la protección
  de spawn, el borde del mundo y las restricciones del modo aventura. Si un bloque está protegido, se omite.
- **Etiqueta de encantamientos** `#advanced_pickaxe_enchantments:pickaxe_enchantments` disponible para datapacks.

## Información para servidores

- **Instálalo en el servidor y en los clientes.** El servidor aplica toda la lógica; el cliente necesita el mod para
  mostrar los nombres traducidos (sin él verías la clave de traducción).
- Toda la minería se procesa y valida en el servidor: el cliente solo envía los paquetes vanilla de romper bloques, por
  lo que no puede generar drops ni experiencia por su cuenta.
- La configuración es del servidor (`config/advanced_pickaxe_enchantments.json`); los clientes no pueden cambiarla.
- Rendimiento: cada activación está limitada (por defecto ≤ 64 bloques; máximo absoluto 256) y la búsqueda de vetas
  tiene un presupuesto de inspección fijo, por lo que no hay bucles infinitos ni búsquedas sin límite.
- Comandos: `/pickaxeenchants` (estado) y `/pickaxeenchants reload` (recargar), nivel de permiso 2.

## Compilar desde el código

Necesitas JDK 25.

```
./gradlew build              # genera build/libs/advanced-pickaxe-enchantments-1.0.0.jar
./gradlew runGameTest        # 31 pruebas en un servidor headless de Minecraft 26.4
./gradlew runClientGameTest  # prueba con cliente real: un jugador + servidor dedicado
```

## Reportar errores

Abre una incidencia en [GitHub Issues](https://github.com/YungPlant/advanced-pickaxe-enchantments/issues) indicando:

1. Versiones de Minecraft, Fabric Loader, Fabric API y del mod.
2. Lista de otros mods instalados.
3. Pasos para reproducir el problema y qué esperabas que pasara.
4. El archivo `logs/latest.log` (y el informe de `crash-reports/` si el juego se cerró).
5. Tu `config/advanced_pickaxe_enchantments.json` si lo has modificado.

## Licencia

[MIT](LICENSE)
