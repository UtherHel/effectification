package dev.utherhel.effectification.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Contract: an id is "<namespace>/<name>.json" that maps onto one file inside the data pack and nowhere else. */
class MappingFileNamesTest {

    @ParameterizedTest
    @ValueSource(strings = {"effectification/defaults.json", "my_mod/a-b_1.json", "ns.sub/x.json", "a/b.json"})
    void acceptsValidIds(String id) {
        assertTrue(MappingFileNames.isValidId(id), id);
        assertEquals(id, MappingFileNames.toValidId(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "../x.json", "effectification/../x.json", "a/b/c.json", "/x.json", "x.json/", "a//b.json",
        "../../etc/passwd", "ns\\x.json", "ns/..\\x.json", "C:/x.json", "ns/x.JSON", "ns/X.json",
        "ns/x", "ns/.json", "ns/x y.json", "ns/x.json.json", ".ns/x.json", "ns./x.json", "../x/y.json",
        "ns/\u00e9.json", "ns/x\u0000.json", ""
    })
    void rejectsTraversalAndIllegalIds(String id) {
        assertFalse(MappingFileNames.isValidId(id), id);
        assertNull(MappingFileNames.toValidId(id), id);
    }

    @Test
    void nullIsNeverValid() {
        assertFalse(MappingFileNames.isValidId(null));
        assertFalse(MappingFileNames.isValidName(null));
        assertFalse(MappingFileNames.isValidFileName(null));
        assertFalse(MappingFileNames.isValidNamespace(null));
        assertNull(MappingFileNames.toValidId(null));
        assertNull(MappingFileNames.normalizeTypedName(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"effectification", "a", "my_mod", "my-mod", "a.b", "a..b", "0"})
    void validNamespaces(String ns) {
        assertTrue(MappingFileNames.isValidNamespace(ns), ns);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", "..", ".a", "a.", "A", "a/b", "a:b", "a b", "\u00fc"})
    void invalidNamespaces(String ns) {
        assertFalse(MappingFileNames.isValidNamespace(ns), ns);
    }

    @Test
    void nameLengthIsBounded() {
        String max = "a".repeat(MappingFileNames.MAX_NAME_LENGTH);
        assertTrue(MappingFileNames.isValidName(max));
        assertFalse(MappingFileNames.isValidName(max + "a"));
        assertTrue(MappingFileNames.isValidId("ns/" + max + ".json"));
        assertFalse(MappingFileNames.isValidId("ns/" + max + "a.json"));
        assertFalse(MappingFileNames.isValidName(""));
    }

    @Test
    void bareNamesGoToTheDefaultNamespace() {
        assertEquals("effectification/my_file.json", MappingFileNames.toValidId("my_file"));
        assertEquals("effectification/my_file.json", MappingFileNames.toValidId("my_file.json"));
        assertEquals("effectification/my_file.json", MappingFileNames.toValidId("  my_file.json  "));
        assertNull(MappingFileNames.toValidId("   "));
        assertNull(MappingFileNames.toValidId("My File"));
        assertNull(MappingFileNames.toValidId(".."));
    }

    @Test
    void everyAcceptedIdIsValid() {
        for (String raw : new String[] {"x", "x.json", "ns/x.json", "Bad", "a/../b.json", "..", "ns/", "/x"}) {
            String id = MappingFileNames.toValidId(raw);
            if (id != null) assertTrue(MappingFileNames.isValidId(id), raw + " -> " + id);
        }
    }

    @Test
    void typedNamesAreNormalized() {
        assertEquals("myfile.json", MappingFileNames.normalizeTypedName("MyFile"));
        assertEquals("a.json", MappingFileNames.normalizeTypedName(" a.json "));
        assertEquals("a.json", MappingFileNames.normalizeTypedName("A.JSON"));
        assertNull(MappingFileNames.normalizeTypedName(""));
        assertNull(MappingFileNames.normalizeTypedName("a/b"));
        assertNull(MappingFileNames.normalizeTypedName("../a"));
        assertNull(MappingFileNames.normalizeTypedName("a".repeat(MappingFileNames.MAX_NAME_LENGTH + 1)));
        assertTrue(MappingFileNames.isTypeable("MyFile_1-2"));
        assertFalse(MappingFileNames.isTypeable("a.b"));
        assertFalse(MappingFileNames.isTypeable("a/b"));
    }

    @Test
    void idParts() {
        assertEquals("ns", MappingFileNames.namespaceOf("ns/x.json"));
        assertEquals("x.json", MappingFileNames.fileNameOf("ns/x.json"));
        assertEquals(MappingFileNames.DEFAULT_NAMESPACE, MappingFileNames.namespaceOf("x.json"));
        assertEquals("x.json", MappingFileNames.fileNameOf("x.json"));
        assertEquals("", MappingFileNames.fileNameOf(null));
        assertEquals("ns/x.json", MappingFileNames.id("ns", "x.json"));
    }
}
