package dev.utherhel.effectification.data;

import com.google.gson.JsonParser;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.config.EffectificationConfig;
import dev.utherhel.effectification.config.MappingCheck;
import dev.utherhel.effectification.config.MappingFiles;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Reads the mappings on every reload of the server's data (start, {@code /reload}).
 * <p>
 * Order, a later mapping wins over an earlier one for the same effect: the mod's own
 * {@code data/effectification/effectification/mappings/defaults.json}, then {@code config/effectification/mappings/*.json}
 * (for every world), then every other data pack file {@code data/<namespace>/effectification/mappings/*.json} by id. A
 * data pack file with the same id as another (including {@code defaults.json}) replaces it, as data packs do.
 */
public final class MappingLoader {

    public static final String DIRECTORY = "effectification/mappings";
    private static final String DEFAULTS = "effectification/mappings/defaults.json";

    /** Identifies the last load in this game, so a client can tell its own integrated server's mappings apart. */
    private static volatile String token = "";

    private MappingLoader() {
    }

    public static String token() {
        return token;
    }

    public static void load(ResourceManager resourceManager) {
        int[] problems = {0};
        java.util.function.Consumer<String> report = message -> {
            problems[0]++;
            EffectificationLogger.warn(message);
        };

        Map<ResourceLocation, Resource> resources = resourceManager.listResources(DIRECTORY,
            id -> id.getPath().endsWith(".json"));
        List<ResourceLocation> ids = new ArrayList<>(resources.keySet());
        ids.sort((a, b) -> {
            boolean da = isDefaults(a);
            boolean db = isDefaults(b);
            return da != db ? (da ? -1 : 1) : a.compareTo(b);
        });

        List<EffectMappingEntry> result = new ArrayList<>();
        boolean globalDone = false;
        for (ResourceLocation id : ids) {
            if (!globalDone && !isDefaults(id)) {
                result.addAll(EffectificationConfig.loadGlobal(Effectification.configDir(), report));
                globalDone = true;
            }
            String name = "data/" + id.getNamespace() + "/" + id.getPath();
            try (Reader reader = new InputStreamReader(resources.get(id).open(), StandardCharsets.UTF_8)) {
                result.addAll(MappingFiles.parse(JsonParser.parseReader(reader), name, report));
            } catch (Exception e) {
                report.accept("Could not read " + name + " (is it valid JSON?): " + e.getMessage());
            }
        }
        if (!globalDone) {
            result.addAll(EffectificationConfig.loadGlobal(Effectification.configDir(), report));
        }

        token = UUID.randomUUID().toString();
        Effectification.setDynamicMappings(result);
        MappingCheck.report(Effectification.getStaticMappings(), result, problems[0]);
        MappingSync.broadcast();
    }

    private static boolean isDefaults(ResourceLocation id) {
        return id.getNamespace().equals(Effectification.MOD_ID) && id.getPath().equals(DEFAULTS);
    }
}
