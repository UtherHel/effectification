package dev.utherhel.effectification.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Contract: valid mappings are read, a broken mapping is skipped and reported, nothing throws. */
class MappingFilesTest {

    private final List<String> problems = new ArrayList<>();

    private List<EffectMappingEntry> parse(String json) {
        problems.clear();
        return MappingFiles.parse(JsonParser.parseString(json), "test.json", problems::add);
    }

    private boolean reported(String fragment) {
        return problems.stream().anyMatch(p -> p.contains(fragment));
    }

    @Test
    void notAMappingFile() {
        problems.clear();
        assertTrue(MappingFiles.parse(null, "f", problems::add).isEmpty());
        assertTrue(MappingFiles.parse(JsonNull.INSTANCE, "f", problems::add).isEmpty());
        assertEquals(2, problems.size());
        assertTrue(parse("[]").isEmpty());
        assertTrue(parse("{}").isEmpty());
        assertTrue(parse("{\"mappings\": {}}").isEmpty());
        assertTrue(parse("{\"mappings\": \"x\"}").isEmpty());
        assertFalse(problems.isEmpty());
        assertTrue(reported("test.json"), "the problem names the file");
    }

    @Test
    void minimalMapping() {
        List<EffectMappingEntry> out = parse("{\"mappings\": [{\"source\": \"a:b\", \"targets\": [\"c:d\"]}]}");
        assertEquals(1, out.size());
        EffectMappingEntry m = out.get(0);
        assertTrue(problems.isEmpty(), problems.toString());
        assertTrue(m.matches("a:b"));
        assertEquals(List.of("c:d"), m.getTargetEffects());
        assertEquals(1.0, m.getAmplifierMultiplier());
        assertEquals("bidirectional", m.getMode());
        assertTrue(m.getOrigin().contains("test.json"));
    }

    @Test
    void sourcesTargetsAndExclusions() {
        List<EffectMappingEntry> out = parse("{\"mappings\": [{\"sources\": [\"*:stun*\", \"x:y\"],"
            + " \"exclude\": [\"*:stun*_immunity\", \"!*:stun*_resistance\"], \"target\": \"relics:stun, goety:stunned\"}]}");
        assertEquals(2, out.size(), "one entry per source");
        EffectMappingEntry wild = out.stream().filter(EffectMappingEntry::isWildcard).findFirst().orElseThrow();
        assertEquals(List.of("relics:stun", "goety:stunned"), wild.getTargetEffects());
        assertTrue(wild.matches("mod:stunned"));
        assertFalse(wild.matches("mod:stun_immunity"));
        assertFalse(wild.matches("mod:stun_resistance"));
    }

    @Test
    void sourceAndSourcesCombine() {
        List<EffectMappingEntry> out = parse(
            "{\"mappings\": [{\"source\": \"a:a\", \"sources\": [\"b:b\"], \"targets\": \"t:t\"}]}");
        assertEquals(2, out.size());
    }

    @Test
    void unknownFieldIsReportedNotFatal() {
        List<EffectMappingEntry> out = parse(
            "{\"mappings\": [{\"source\": \"a:b\", \"targets\": [\"c:d\"], \"amplifierMultiplyer\": 2}]}");
        assertEquals(1, out.size());
        assertTrue(reported("amplifierMultiplyer"));
        assertTrue(reported("amplifierMultiplier"), "suggests the near field");
    }

    @Test
    void missingSourceOrTargetsSkipsOnlyThatMapping() {
        List<EffectMappingEntry> out = parse("{\"mappings\": [{\"targets\": [\"c:d\"]}, {\"source\": \"a:b\"},"
            + " {\"source\": \"\", \"targets\": \" , \"}, 5, {\"source\": \"ok:ok\", \"targets\": \"t:t\"}]}");
        assertEquals(1, out.size());
        assertTrue(out.get(0).matches("ok:ok"));
        assertEquals(4, problems.size(), problems.toString());
        assertTrue(reported("mapping 4"), "problems say which mapping");
    }

    @Test
    void modes() {
        String tpl = "{\"mappings\": [{\"source\": \"a:b\", \"targets\": \"c:d\", \"mode\": \"%s\"}]}";
        assertEquals("unidirectional", parse(String.format(tpl, "Uni-Directional")).get(0).getMode());
        assertEquals("onlyVisualChange", parse(String.format(tpl, "only_visual_change")).get(0).getMode());
        assertTrue(parse(String.format(tpl, "onlyvisualchange")).get(0).isOnlyVisualChange());
        assertEquals("bidirectional", parse(String.format(tpl, "BIDIRECTIONAL")).get(0).getMode());
        assertTrue(parse(String.format(tpl, "sideways")).isEmpty());
        assertTrue(reported("sideways"));
    }

    @Test
    void canonicalMode() {
        for (String mode : MappingFiles.MODES) assertEquals(mode, MappingFiles.canonicalMode(mode));
        assertEquals("onlyVisualChange", MappingFiles.canonicalMode(" Only Visual Change "));
        assertNull(MappingFiles.canonicalMode("visual"));
        assertNull(MappingFiles.canonicalMode(""));
    }

    @Test
    void wrongTypesAreSkippedNotThrown() {
        String[] bad = {
            "{\"source\": {}, \"targets\": \"c:d\"}",
            "{\"source\": \"a:b\", \"targets\": [{}]}",
            "{\"source\": \"a:b\", \"targets\": \"c:d\", \"amplifierMultiplier\": \"lots\"}",
            "{\"source\": \"a:b\", \"targets\": \"c:d\", \"amplifierMultiplier\": -1}",
            "{\"source\": \"a:b\", \"targets\": \"c:d\", \"amplifierMultiplier\": [1, 2]}",
            "{\"source\": \"a:b\", \"targets\": \"c:d\", \"mode\": 3}",
            "{\"source\": \"a:b\", \"targets\": \"c:d\", \"mode\": {}}",
        };
        for (String mapping : bad) {
            List<EffectMappingEntry> out = parse("{\"mappings\": [" + mapping + "]}");
            assertTrue(out.isEmpty(), mapping);
            assertFalse(problems.isEmpty(), mapping);
        }
    }

    @Test
    void nullFieldsUseDefaults() {
        List<EffectMappingEntry> out = parse("{\"mappings\": [{\"source\": \"a:b\", \"targets\": \"c:d\","
            + " \"amplifierMultiplier\": null, \"mode\": null, \"exclude\": null, \"extraApplyEffectTick\": null}]}");
        assertEquals(1, out.size());
        assertEquals(1.0, out.get(0).getAmplifierMultiplier());
        assertEquals("bidirectional", out.get(0).getMode());
    }

    @Test
    void toJsonRoundTrip() {
        List<EffectMappingEntry> in = parse("{\"mappings\": [{\"source\": \"*:froz*\", \"exclude\": \"*:froz*_immunity\","
            + " \"targets\": [\"a:frozen\", \"b:frozen\"], \"amplifierMultiplier\": 0.5, \"mode\": \"unidirectional\","
            + " \"extraApplyEffectTick\": [\"x:y\"], \"discardEffectTick\": \"z:w, q:r\"},"
            + " {\"source\": \"p:q\", \"targets\": \"r:s\", \"mode\": \"onlyVisualChange\"}]}");
        JsonElement json = MappingFiles.toJson(in);
        problems.clear();
        List<EffectMappingEntry> out = MappingFiles.parse(json, "again.json", problems::add);
        assertTrue(problems.isEmpty(), problems.toString());
        assertEquals(in.size(), out.size());
        for (int i = 0; i < in.size(); i++) assertTrue(in.get(i).sameAs(out.get(i)), in.get(i) + " vs " + out.get(i));
    }
}
