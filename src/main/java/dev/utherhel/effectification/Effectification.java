package dev.utherhel.effectification;

import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.config.EffectificationConfig;
import dev.utherhel.effectification.config.LegacyConfig;
import dev.utherhel.effectification.config.LogLevel;
import dev.utherhel.effectification.config.MappingCheck;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

//? if fabric {
import net.fabricmc.loader.api.FabricLoader;
//?}
//? if forge {
/*import net.minecraftforge.fml.loading.FMLPaths;
*///?}
//? if neoforge {
/*import net.neoforged.fml.loading.FMLPaths;
*///?}

/**
 * The mod's state. Two kinds of mappings:
 * <ul>
 *   <li>static ones, from {@code config/effectification/static_mappings.json}, read once when the game starts: they
 *   also give ids that no mod registers to their target in the effect registry (RegistryMixin, Forge's setup);</li>
 *   <li>the others, from data packs ({@code data/<namespace>/effectification/mappings/*.json}) and
 *   {@code config/effectification/mappings/*.json}: read by the server on start and {@code /reload}
 *   ({@link dev.utherhel.effectification.data.MappingLoader}) and sent to the players
 *   ({@link dev.utherhel.effectification.data.MappingSync}).</li>
 * </ul>
 */
public final class Effectification {
    public static final String MOD_ID = "effectification";

    private static volatile EffectUnifier effectUnifier;
    private static volatile List<EffectMappingEntry> staticMappings = List.of();
    private static volatile List<EffectMappingEntry> dynamicMappings = List.of();
    private static volatile LogLevel logLevel = LogLevel.WARNINGS;
    private static boolean isFabric = false;
    private static final AtomicLong effectUnifierVersion = new AtomicLong(); // incremented on each reload
    /** The effect registry is complete (all mods registered their effects); mappings can be checked against it. */
    private static volatile boolean effectRegistryReady = false;
    /** The problems of the static mappings are logged once per game, not at every load of the data packs. */
    private static final AtomicBoolean staticReported = new AtomicBoolean();
    /** static_mappings.json: mappings (or the whole file) skipped, and other warnings, when it was read. */
    private static int staticSkipped = 0;
    private static int staticWarnings = 0;

    private Effectification() {
    }

    public static void init() {
        //? if fabric {
        isFabric = true;
        //?} else {
        /*isFabric = false;
        *///?}
        Path dir = configDir();
        LegacyConfig.migrate(dir);
        logLevel = EffectificationConfig.loadLogLevel(dir);
        int[] counts = {0, 0};
        staticMappings = List.copyOf(EffectificationConfig.loadStatic(dir,
            message -> {
                counts[0]++;
                EffectificationLogger.warn(message);
            },
            message -> {
                counts[1]++;
                EffectificationLogger.warn(message);
            },
            message -> {
                counts[0]++;
                EffectificationLogger.error(message);
            }));
        staticSkipped = counts[0];
        staticWarnings = counts[1];
        rebuild();
        if (!staticMappings.isEmpty()) {
            EffectificationLogger.info("Read " + staticMappings.size() + " static mappings from config/effectification/"
                + EffectificationConfig.STATIC_FILE);
        }
    }

    /** Called once the effect registry is complete: the static aliases are in, and the mappings can be checked. */
    public static void onEffectRegistryReady() {
        // NeoForge freezes the registry several times during startup: report the static mappings only the first time
        boolean first = !effectRegistryReady;
        effectRegistryReady = true;
        if (first) {
            // targets looked up before the registry was complete may have been missing then
            for (EffectMappingEntry mapping : staticMappings) mapping.clearResolvedTarget();
            for (EffectMappingEntry mapping : dynamicMappings) mapping.clearResolvedTarget();
            rebuild();
        }
        // the data packs may never load (a client in the menu): the problems of the static mappings are told now
        if (first && claimStaticReport()) {
            MappingCheck.reportStatic(staticMappings);
        }
    }

    /** True the first time only: whoever gets it logs the problems of the static mappings (once per game). */
    public static boolean claimStaticReport() {
        return staticReported.compareAndSet(false, true);
    }

    /** The mappings of static_mappings.json that could not be read (a whole unreadable file counts as one). */
    public static int getStaticSkipped() {
        return staticSkipped;
    }

    /** The other warnings of static_mappings.json (unknown fields and the like). */
    public static int getStaticWarnings() {
        return staticWarnings;
    }

    /** The mappings of the data packs and the config folder (server), or the ones the server sent (client). */
    public static void setDynamicMappings(List<EffectMappingEntry> mappings) {
        dynamicMappings = List.copyOf(mappings);
        rebuild();
    }

    public static void reloadEffectUnifier() {
        rebuild();
    }

    private static synchronized void rebuild() {
        // before the new mappings are used: their warnings are logged once again
        EffectificationLogger.resetWarnOnce();
        effectUnifier = new EffectUnifier(staticMappings, dynamicMappings);
        effectUnifierVersion.incrementAndGet(); // lets callers see that the mappings were read again
    }

    public static long getEffectUnifierVersion() {
        return effectUnifierVersion.get();
    }

    public static EffectUnifier getEffectUnifier() {
        return effectUnifier;
    }

    public static List<EffectMappingEntry> getStaticMappings() {
        return staticMappings;
    }

    public static List<EffectMappingEntry> getDynamicMappings() {
        return dynamicMappings;
    }

    public static LogLevel getLogLevel() {
        return logLevel;
    }

    public static boolean isEffectRegistryReady() {
        return effectRegistryReady;
    }

    /** {@code config/effectification}. */
    public static Path configDir() {
        //? if fabric {
        return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
        //?} else {
        /*return FMLPaths.CONFIGDIR.get().resolve(MOD_ID);
        *///?}
    }

    public static boolean isFabric() {
        return isFabric;
    }
}
