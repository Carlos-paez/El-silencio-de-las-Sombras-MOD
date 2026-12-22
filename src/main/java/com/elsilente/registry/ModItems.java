package com.elsilente.registry;

import com.elsilente.ElSilenteMod;
import com.elsilente.item.AmuletItem;
import com.elsilente.item.CampanaVigiliaItem;
import com.elsilente.item.CenizaCompassItem;
import com.elsilente.item.CorazonSilenteItem;
import com.elsilente.item.CorazonVerdaderoItem;
import com.elsilente.item.EspejoObsidianaItem;
import com.elsilente.item.GuadanaSegadorItem;
import com.elsilente.item.IncensoCalmaItem;
import com.elsilente.item.LamparaPenitenteItem;
import com.elsilente.item.LinternaSombrasItem;
import com.elsilente.item.PergaminoRetornoItem;
import com.elsilente.item.SelloUmbralItem;
import com.elsilente.item.SimboloAlbaItem;
import com.elsilente.item.TrofeoJefeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, ElSilenteMod.MODID);

    public static final RegistryObject<Item> CORAZON_SILENTE = ITEMS.register("corazon_silente",
            () -> new CorazonSilenteItem(new Item.Properties()));

    public static final RegistryObject<Item> AMULETO_LATIDO = ITEMS.register("amuleto_latido",
            () -> new AmuletItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> EL_SILENTE_SPAWN_EGG = ITEMS.register("el_silente_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.EL_SILENTE.get(), 0x030303, 0xFFFFFF, new Item.Properties()));

    /** Arma simbolica: unico objeto que daña a las Sombras Debiles. */
    public static final RegistryObject<Item> SIMBOLO_ALBA = ITEMS.register("simbolo_alba",
            () -> new SimboloAlbaItem(new Item.Properties().stacksTo(1)));

    /** Linterna de sombras: haz que disipa Sombras Debiles cuando hay 2 o menos. */
    public static final RegistryObject<Item> LINTERNA_SOMBRAS = ITEMS.register("linterna_sombras",
            () -> new LinternaSombrasItem(ModBlocks.LINTERNA_SOMBRAS.get(), new Item.Properties().stacksTo(1)));

    // ---------------------------------------------------------------------------
    // Fase 2: botín del jefe El Umbral + objetos de utilidad.
    // ---------------------------------------------------------------------------

    public static final RegistryObject<Item> TROFEO_UMBRAL = ITEMS.register("trofeo_umbral",
            () -> new BlockItem(ModBlocks.TROFEO_UMBRAL.get(), new Item.Properties()));

    public static final RegistryObject<Item> GUADANA_SEGADOR = ITEMS.register("guadana_segador",
            () -> new GuadanaSegadorItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> LAMPARA_PENITENTE = ITEMS.register("lampara_penitente",
            () -> new LamparaPenitenteItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> SOMBRA_DEBIL_SPAWN_EGG = ITEMS.register("sombra_debil_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.SOMBRA_DEBIL.get(), 0x0A0A14, 0x9AA4C8, new Item.Properties()));

    public static final RegistryObject<Item> UMBRAL_SPAWN_EGG = ITEMS.register("umbral_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.UMBRAL.get(), 0x2A1B3D, 0xB08CFF, new Item.Properties()));

    // Defensas activas con coste (§7 de MEJORAS.md)

    /** Cojinete de sal: bloquea el spawn natural de Sombras en su radio. */
    public static final RegistryObject<Item> LINEA_SAL = ITEMS.register("linea_sal",
            () -> new BlockItem(ModBlocks.LINEA_SAL.get(), new Item.Properties()));

    /** Campana de vigilia: cancela la emboscada de la noche y atrae Sombras. */
    public static final RegistryObject<Item> CAMPANA_VIGILIA = ITEMS.register("campana_vigilia",
            () -> new CampanaVigiliaItem(new Item.Properties().stacksTo(1)));

    // Defensas nuevas: espejo que refleja la mirada e incienso que calma.

    /** Espejo de Obsidiana: destierra a El Silente cercano (16 b). */
    public static final RegistryObject<Item> ESPEJO_OBSIDIANA = ITEMS.register("espejo_obsidiana",
            () -> new EspejoObsidianaItem(new Item.Properties().durability(16)));

    /** Incienso de calma: aura de 30 s que suspende la agresion y las emboscadas. */
    public static final RegistryObject<Item> INCIENSO_CALMA = ITEMS.register("incienso_calma",
            () -> new IncensoCalmaItem(new Item.Properties().stacksTo(16)));

    // Reino de las sombras (§13 de MEJORAS.md)

    /** Grieta del Umbral: portal a la dimension del reino de sombras. */
    public static final RegistryObject<Item> PORTAL_UMBRAL = ITEMS.register("portal_umbral",
            () -> new BlockItem(ModBlocks.PORTAL_UMBRAL.get(), new Item.Properties()));

    /** Silente Verdadero: la version del reino, suelta dos Corazones Silente. */
    public static final RegistryObject<Item> SILENTE_VERDADERO_SPAWN_EGG = ITEMS.register("silente_verdadero_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.SILENTE_VERDADERO.get(),
                    0x1A0E2E, 0xE0D0FF, new Item.Properties()));

    // Exploracion del reino de las sombras (§16 de MEJORAS.md)

    /** Ceniza Silente: material exclusivo del reino; recurso de las recetas nuevas. */
    public static final RegistryObject<Item> CENIZA_SILENTE = ITEMS.register("ceniza_silente",
            () -> new Item(new Item.Properties()));

    /** Brujula de Ceniza: apunta a la Grieta de vuelta dentro del reino. */
    public static final RegistryObject<Item> BRUJULA_CENIZA = ITEMS.register("brujula_ceniza",
            () -> new CenizaCompassItem(new Item.Properties().stacksTo(1)));

    /** Pergamino de retorno: vuelve a la posicion de entrada desde el reino. */
    public static final RegistryObject<Item> PERGAMINO_RETORNO = ITEMS.register("pergamino_retorno",
            () -> new PergaminoRetornoItem(new Item.Properties().stacksTo(16)));

    /** Corazon Verdadero: trofeo del Rey Silente; al consumirlo da vigor duradero. */
    public static final RegistryObject<Item> CORAZON_VERDADERO = ITEMS.register("corazon_verdadero",
            () -> new CorazonVerdaderoItem(new Item.Properties()));

    // Jefes del reino de las sombras: El Celador y La Madre de Cenizas (§17)

    /** Huevo del Celador (solo invocacion/comando; jamas natural). */
    public static final RegistryObject<Item> CELADOR_SPAWN_EGG = ITEMS.register("celador_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.CELADOR.get(), 0x3A2A2A, 0xC0392B, new Item.Properties()));

    /** Huevo de La Madre de Cenizas (solo invocacion/comando; jamas natural). */
    public static final RegistryObject<Item> MADRE_CENIZAS_SPAWN_EGG = ITEMS.register("madre_cenizas_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.MADRE_CENIZAS.get(), 0x1A0E2E, 0x8E44AD, new Item.Properties()));

    /** Sabueso de las Sombras: depredador raro del reino. */
    public static final RegistryObject<Item> SABUESO_SOMBRAS_SPAWN_EGG = ITEMS.register("sabueso_sombras_spawn_egg",
            () -> new ForgeSpawnEggItem(() -> ModEntities.SABUESO_SOMBRAS.get(), 0x1B0F14, 0x7A2E2E, new Item.Properties()));

    /** Nucleo del Celador: drop del jefe; reliquia de su guardia rota. */
    public static final RegistryObject<Item> NUCLEO_CELADOR = ITEMS.register("nucleo_celador",
            () -> new TrofeoJefeItem(new Item.Properties(), "elsilente.tooltip.nucleo"));

    /** Corona de Cenizas: drop de la jefa; reliquia de su reinado de ceniza. */
    public static final RegistryObject<Item> CORONA_CENIZAS = ITEMS.register("corona_cenizas",
            () -> new TrofeoJefeItem(new Item.Properties().stacksTo(1), "elsilente.tooltip.corona"));

    /** Sello del Umbral: artefacto final al derrotar a ambos jefes del reino. */
    public static final RegistryObject<Item> SELLO_UMBRAL = ITEMS.register("sello_umbral",
            () -> new SelloUmbralItem(new Item.Properties().stacksTo(1)));

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
