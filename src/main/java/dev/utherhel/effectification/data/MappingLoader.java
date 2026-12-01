package dev.utherhel.effectification.data;

import com.google.gson.JsonParser;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.config.EffectificationConfig;
import dev.utherhel.effectification.config.MappingCheck;
import dev.utherhel.effectification.config.MappingFiles;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Reads the mappings on every reload of the server's data (start, {@code /reload}).
 * <p>
 * Order, a later mapping wins over an earlier one for the same effect: the mod's own
 * {@code data/effectification/effectification/mappings/defaults.json}, then {@code config/effectification/mappings/*.json}
 * (for every world) by file name compared in lower case, then every other data pack file
 * {@code data/<namespace>/effectification/mappings/<path>.json} by the text {@code <namespace>/<path>} (plain character
 * order, so the same on every system and in every language). Within a file the mappings keep their order. A data pack
 * file with the same id as another (including {@code defaults.json}) replaces it, as data packs do. A file of
 * {@code config/effectification/mappings/} whose extension is not {@code .json} in lower case ({@code .JSON}) is not
 * read, with a warning.
 */
public final class MappingLoader {

    public static final String DIRECTORY = "effectification/mappings";
    private static final String DEFAULTS = "effectification/mappings/defaults.json";

    /** The data pack files: {@code defaults.json} of the mod first, then by {@code namespace + "/" + path}. */
    public static final Comparator<ResourceLocation> ORDER = Comparator
        .comparing((ResourceLocation id) -> !isDefaults(id))
        .thenComparing(id -> id.getNamespace() + "/" + id.getPath());

    /** Identifies the last load in this game, so a client can tell its own integrated server's mappings apart. */
    private static volatile String token = "";

    private MappingLoader() {
    }

    public static String token() {
        return token;
    }

    public static void load(ResourceManager resourceManager) {
        int[] counts = {0, 0}; // skipped mappings or files, other warnings
        Consumer<String> skipped = message -> {
            counts[0]++;
            EffectificationLogger.warn(message);
        };
        Consumer<String> warnings = message -> {
            counts[1]++;
            EffectificationLogger.warn(message);
        };

        Map<ResourceLocation, Resource> resources = resourceManager.listResources(DIRECTORY,
            id -> id.getPath().endsWith(".json"));
        List<ResourceLocation> ids = new ArrayList<>(resources.keySet());
        ids.sort(ORDER);

        List<EffectMappingEntry> result = new ArrayList<>();
        boolean globalDone = false;
        for (ResourceLocation id : ids) {
            if (!globalDone && !isDefaults(id)) {
                result.addAll(EffectificationConfig.loadGlobal(Effectification.configDir(), skipped, warnings));
                globalDone = true;
            }
            String name = "data/" + id.getNamespace() + "/" + id.getPath();
            try (InputStream in = resources.get(id).open()) {
                String text = EffectificationConfig.stripBom(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                result.addAll(MappingFiles.parse(JsonParser.parseString(text), name, skipped, warnings));
            } catch (Exception e) {
                skipped.accept("Could not read " + name + ": " + EffectificationConfig.reason(e)
                    + ". Its mappings are skipped; fix it and run /reload");
            }
        }
        if (!globalDone) {
            result.addAll(EffectificationConfig.loadGlobal(Effectification.configDir(), skipped, warnings));
        }

        token = UUID.randomUUID().toString();
        Effectification.setDynamicMappings(result);
        // the file problems of static_mappings.json were logged when the game started; they still count here
        MappingCheck.report(Effectification.getStaticMappings(), result, counts[0] + Effectification.getStaticSkipped(),
            counts[1] + Effectification.getStaticWarnings(), Effectification.claimStaticReport());
        MappingSync.broadcast();
    }

    private static boolean isDefaults(ResourceLocation id) {
        return id.getNamespace().equals(Effectification.MOD_ID) && id.getPath().equals(DEFAULTS);
    }
}
