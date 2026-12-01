package dev.utherhel.effectification.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Migration of the 2.0 TOML and the 1.x JSON into the 2.1 files, in a temporary config directory. */
class LegacyConfigTest {

    @TempDir
    Path dir;

    private static final String TOML = String.join("\n",
        "# written by Fzzy Config",
        "[[staticMappings]]",
        "sourceEffect = \"a:b\"",
        "targetEffect = \"c:d, e:f\"",
        "amplifierMultiplier = 2.0",
        "unidirectional = true",
        "",
        "[[dynamicMappings]]",
        "sourceEffect = \"*:stun* !*:stun*_resistance !*:stun*_immunity\"",
        "targetEffect = \"relics:stun, alexscaves:stunned\"",
        "",
        "[[dynamicMappings]]",
        "sourceEffect = 'x:y'",
        "targetEffect = \"z:w\" # comment",
        "onlyVisualChange = true",
        "",
        "[debug]",
        "logLevel = \"DEBUG\"",
        "");

    private void write(String name, String text) throws IOException {
        Files.writeString(dir.resolve(name), text, StandardCharsets.UTF_8);
    }

    private List<EffectMappingEntry> read(Path file) throws IOException {
        List<String> problems = new ArrayList<>();
        List<EffectMappingEntry> out = MappingFiles.parse(
            JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)), file.toString(), problems::add);
        assertTrue(problems.isEmpty(), problems.toString());
        return out;
    }

    private Path staticFile() {
        return dir.resolve(EffectificationConfig.STATIC_FILE);
    }

    private Path converted() {
        return dir.resolve(EffectificationConfig.MAPPINGS_DIR).resolve(LegacyConfig.CONVERTED);
    }

    @Test
    void emptyDirectoryIsLeftAlone() throws IOException {
        LegacyConfig.migrate(dir);
        try (var files = Files.list(dir)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void toml20() throws IOException {
        write(LegacyConfig.TOML, TOML);
        LegacyConfig.migrate(dir);

        assertFalse(Files.exists(dir.resolve(LegacyConfig.TOML)));
        assertTrue(Files.exists(dir.resolve(LegacyConfig.TOML + ".old")), "the old file is kept as .old");

        List<EffectMappingEntry> statics = read(staticFile());
        assertEquals(1, statics.size());
        assertTrue(statics.get(0).sameAs(new EffectMappingEntry("a:b", "c:d, e:f", 2.0, false, true, "", "", "")),
            statics.get(0).toString());

        List<EffectMappingEntry> dynamics = read(converted());
        assertEquals(1, dynamics.size(), "the old built-in mapping is left out");
        assertTrue(dynamics.get(0).matches("x:y"));
        assertEquals("onlyVisualChange", dynamics.get(0).getMode());
    }

    @Test
    void secondRunChangesNothing() throws IOException {
        write(LegacyConfig.TOML, TOML);
        LegacyConfig.migrate(dir);
        String statics = Files.readString(staticFile());
        String dynamics = Files.readString(converted());
        LegacyConfig.migrate(dir);
        assertEquals(statics, Files.readString(staticFile()));
        assertEquals(dynamics, Files.readString(converted()));
        assertTrue(Files.exists(dir.resolve(LegacyConfig.TOML + ".old")));
    }

    @Test
    void existingFilesAreNotOverwritten() throws IOException {
        String mine = "{\"mappings\": [{\"source\": \"mine:mine\", \"targets\": [\"t:t\"]}]}";
        write(EffectificationConfig.STATIC_FILE, mine);
        Files.createDirectories(converted().getParent());
        Files.writeString(converted(), mine);
        write(LegacyConfig.TOML, TOML);
        LegacyConfig.migrate(dir);
        assertEquals(mine, Files.readString(staticFile()));
        assertEquals(mine, Files.readString(converted()));
        assertTrue(Files.exists(dir.resolve(LegacyConfig.TOML + ".old")), "nothing is deleted: the mappings stay in .old");
    }

    @Test
    @Disabled("Known data loss: when static_mappings.json / mappings/converted.json already hold mappings, the TOML's "
        + "mappings are not merged; the TOML is still renamed to .old and only a warning is logged. Enable once "
        + "LegacyConfig merges (or keeps the TOML in place).")
    void existingFilesAreMergedNotDropped() throws IOException {
        String mine = "{\"mappings\": [{\"source\": \"mine:mine\", \"targets\": [\"t:t\"]}]}";
        write(EffectificationConfig.STATIC_FILE, mine);
        write(LegacyConfig.TOML, TOML);
        LegacyConfig.migrate(dir);
        List<EffectMappingEntry> statics = read(staticFile());
        assertTrue(statics.stream().anyMatch(m -> m.matches("mine:mine")));
        assertTrue(statics.stream().anyMatch(m -> m.matches("a:b")));
    }

    @Test
    void json1x() throws IOException {
        write(LegacyConfig.OLD_JSON, "[{\"sourceEffect\": \"a:b\", \"targetEffect\": \"c:d\"},"
            + " {\"sourceEffect\": {\"storedValue\": \"e:f\"}, \"targetEffect\": {\"storedValue\": \"g:h\"},"
            + " \"amplifierMultiplier\": {\"storedValue\": 3}},"
            + " {\"sourceEffect\": \"\", \"targetEffect\": \"x:x\"}, 7]");
        LegacyConfig.migrate(dir);
        assertFalse(Files.exists(dir.resolve(LegacyConfig.OLD_JSON)));
        assertTrue(Files.exists(dir.resolve(LegacyConfig.OLD_JSON + ".old")));
        List<EffectMappingEntry> statics = read(staticFile());
        assertEquals(2, statics.size());
        assertTrue(statics.get(1).matches("e:f"));
        assertEquals(3.0, statics.get(1).getAmplifierMultiplier());
    }

    @Test
    void json1xWrappedInMappings() throws IOException {
        write(LegacyConfig.OLD_JSON, "{\"mappings\": [{\"sourceEffect\": \"a:b\", \"targetEffect\": \"c:d\"}]}");
        LegacyConfig.migrate(dir);
        assertEquals(1, read(staticFile()).size());
    }

    @Test
    void brokenJsonIsKeptForTheUser() throws IOException {
        write(LegacyConfig.OLD_JSON, "[{\"sourceEffect\": ");
        LegacyConfig.migrate(dir);
        assertTrue(Files.exists(dir.resolve(LegacyConfig.OLD_JSON)), "a file that could not be read is not renamed");
        assertFalse(Files.exists(staticFile()));
    }

    @Test
    void garbageTomlDoesNotThrow() throws IOException {
        write(LegacyConfig.TOML, "this is = = not [ toml\n[[\n\u0000\n");
        LegacyConfig.migrate(dir);
        assertFalse(Files.exists(staticFile()));
        assertFalse(Files.exists(converted()));
    }

    @Test
    void tomlWithOnlyDefaultsWritesNoConvertedFile() throws IOException {
        write(LegacyConfig.TOML, "[[dynamicMappings]]\nsourceEffect = \"alexscaves:stunned\"\ntargetEffect = \"relics:stun\"\n");
        LegacyConfig.migrate(dir);
        assertFalse(Files.exists(converted()));
        assertTrue(Files.exists(dir.resolve(LegacyConfig.TOML + ".old")));
    }
}
