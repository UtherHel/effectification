package dev.utherhel.effectification.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import org.junit.jupiter.api.Test;

class MappingFileServiceTest {

    @Test
    void describeDropsJavaClassNames() {
        Exception e = assertThrows(RuntimeException.class, () -> JsonParser.parseString("{\"mappings\": ["));
        String text = MappingFileService.describe(null, e);
        assertFalse(text.contains("Exception"), text);
        assertFalse(text.contains("com.google"), text);
        assertFalse(text.contains("\n"), text);
        assertTrue(text.length() <= 200, text);
    }

    @Test
    void describeNamesTheKindOfFileError() {
        String text = MappingFileService.describe(null, new IOException("wrapped", new NoSuchFileException("a\\b.json")));
        assertEquals("not found: a/b.json", text);
    }

    @Test
    void describeHasAFallbackForErrorsWithoutMessage() {
        assertEquals("unexpected error", MappingFileService.describe(null, new IllegalStateException()));
    }
}
