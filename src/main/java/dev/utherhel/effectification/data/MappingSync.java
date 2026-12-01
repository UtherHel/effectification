package dev.utherhel.effectification.data;

import com.google.gson.JsonParser;
import dev.utherhel.effectification.Effectification;
import dev.utherhel.effectification.EffectificationLogger;
import dev.utherhel.effectification.config.EffectMappingEntry;
import dev.utherhel.effectification.config.EffectificationConfig;
import dev.utherhel.effectification.config.MappingFiles;
import dev.utherhel.effectification.network.MappingFileService;
import dev.utherhel.effectification.network.SyncMappingsPayload;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sends the server's mappings to the clients and applies them there.
 * <p>
 * The mappings are data-pack files, so only the server reads them; a client also needs them (the name, icon and level
 * of a converted effect on the HUD and in the inventory). The platform code sends {@link #payload()} to a player who
 * joins, sets {@link #broadcaster} to reach every player after a reload, hands what a client receives to
 * {@link #apply} and calls {@link #clear} when the client leaves the server.
 */
public final class MappingSync {

    /** Sends a payload to every player of the running server; set by the platform code. */
    public static volatile Consumer<SyncMappingsPayload> broadcaster = payload -> {};

    private MappingSync() {
    }

    public static SyncMappingsPayload payload() {
        return new SyncMappingsPayload(MappingLoader.token(),
            MappingFiles.toJson(Effectification.getDynamicMappings()).toString());
    }

    /** Called by {@link MappingLoader} on the server after every load. */
    static void broadcast() {
        try {
            broadcaster.accept(payload());
        } catch (RuntimeException e) {
            EffectificationLogger.warn("Could not send the mappings to players: " + MappingFileService.describe(null, e)
                + ". They see unconverted effect names and icons until /reload or rejoin");
        }
    }

    /** Client side: use the server's mappings. */
    public static void apply(SyncMappingsPayload payload) {
        if (payload.token().equals(MappingLoader.token())) {
            return; // the server runs in this game and its mappings are already in use
        }
        List<EffectMappingEntry> mappings;
        try {
            mappings = MappingFiles.parse(
                JsonParser.parseString(EffectificationConfig.stripBom(payload.jsonContent())), "the server's mappings",
                EffectificationLogger::warn);
        } catch (RuntimeException e) {
            EffectificationLogger.warn("Could not read the mappings from the server: " + MappingFileService.describe(null, e)
                + ". Effect names and icons stay unconverted until you rejoin");
            return;
        }
        Effectification.setDynamicMappings(mappings);
        EffectificationLogger.info("Using the server's " + mappings.size() + " effect mappings");
    }

    /**
     * Client side: the connection to the server ended; its mappings no longer apply. This is also the case when
     * leaving a single player world: its integrated server ran in this game and its mappings must not stay in use in
     * the menus or on the next server.
     */
    public static void clear() {
        Effectification.setDynamicMappings(List.of());
    }
}
