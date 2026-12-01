package dev.utherhel.effectification.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MappingCheckSummaryTest {

    private static MappingCheck.Counts counts(int active, int waiting, int problems, int skipped, int warnings) {
        MappingCheck.Counts c = new MappingCheck.Counts();
        c.active = active;
        c.waiting = waiting;
        c.problems = problems;
        c.skipped = skipped;
        c.warnings = warnings;
        return c;
    }

    @Test
    void zeroPartsAreLeftOut() {
        assertEquals("Effectification: 12 mappings: 12 active", MappingCheck.summary(12, 0, counts(12, 0, 0, 0, 0)));
        assertEquals("Effectification: 12 mappings (2 static): 10 active, 2 waiting (mod or effect not installed)",
            MappingCheck.summary(12, 2, counts(10, 2, 0, 0, 0)));
    }

    @Test
    void problemsPointAbove() {
        assertEquals("Effectification: 5 mappings (1 static): 3 active, 1 with problems, 2 skipped, 1 warning"
            + " - see above", MappingCheck.summary(5, 1, counts(3, 0, 1, 2, 1)));
    }

    @Test
    void oneLineOnly() {
        String line = MappingCheck.summary(3, 1, counts(1, 1, 1, 0, 2));
        assertEquals(-1, line.indexOf('\n'));
        assertEquals(line.indexOf("Effectification:"), line.lastIndexOf("Effectification:"));
    }
}
