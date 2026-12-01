package dev.utherhel.effectification.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class EffectMappingEntryTest {

    @Test
    void exactId() {
        EffectMappingEntry m = new EffectMappingEntry("a:b", "c:d");
        assertTrue(m.matches("a:b"));
        assertFalse(m.matches("a:bb"));
        assertFalse(m.matches("x:b"));
        assertFalse(m.matches(null));
        assertFalse(m.isWildcard());
    }

    @Test
    void wildcards() {
        assertTrue(EffectMappingEntry.matchesPattern("relics:stun", "*:stun*"));
        assertTrue(EffectMappingEntry.matchesPattern("alexscaves:stunned", "*:stun*"));
        assertFalse(EffectMappingEntry.matchesPattern("alexscaves:unstun", "*:stun*"));
        assertTrue(EffectMappingEntry.matchesPattern("mod:anything", "mod:*"));
        assertFalse(EffectMappingEntry.matchesPattern("other:anything", "mod:*"));
        assertTrue(EffectMappingEntry.matchesPattern("m:a_x_b", "m:a*b"));
        assertTrue(EffectMappingEntry.matchesPattern("m:ab", "m:a*b"));
        assertFalse(EffectMappingEntry.matchesPattern("m:a", "m:a*a"), "prefix and suffix must not overlap");
        assertTrue(EffectMappingEntry.matchesPattern("m:a1b2c", "m:a*b*c"));
        assertFalse(EffectMappingEntry.matchesPattern("nocolon", "*:x*"));
        assertFalse(EffectMappingEntry.matchesPattern("m:x", null));
        assertFalse(EffectMappingEntry.matchesPattern(null, "*:x"));
    }

    @Test
    void everythingPatternIsRefused() {
        assertFalse(EffectMappingEntry.matchesPattern("minecraft:speed", "*:*"));
        assertFalse(new EffectMappingEntry("*:*", "c:d").matches("minecraft:speed"));
    }

    @Test
    void exclusions() {
        EffectMappingEntry m = new EffectMappingEntry("*:bleeding* !*:bleeding*_immunity !*:bleeding*_resistance", "t:t");
        assertEquals("*:bleeding*", m.getMainPattern());
        assertEquals(List.of("*:bleeding*_immunity", "*:bleeding*_resistance"), m.getExclusionPatterns());
        assertTrue(m.matches("a:bleeding"));
        assertTrue(m.matches("b:bleeding_heavy"));
        assertFalse(m.matches("a:bleeding_immunity"));
        assertFalse(m.matches("a:bleeding_resistance"));
        // cached answers stay the same
        assertFalse(m.matches("a:bleeding_immunity"));
        assertTrue(m.matches("a:bleeding"));
    }

    @Test
    void listsAndModes() {
        EffectMappingEntry m = new EffectMappingEntry(" a:b ", "c:d, e:f ,, ", 2.0, true, false, "x:y,z:w", "", "o");
        assertEquals("a:b", m.getSourceEffect());
        assertEquals(List.of("c:d", "e:f"), m.getTargetEffects());
        assertEquals(List.of("x:y", "z:w"), m.getExtraApplyEffectTickList());
        assertTrue(m.getDiscardEffectTickList().isEmpty());
        assertEquals("onlyVisualChange", m.getMode());
        assertEquals("unidirectional", new EffectMappingEntry("a:b", "c:d", 1, false, true, "", "", "").getMode());
    }

    @Test
    void nullsAreEmpty() {
        EffectMappingEntry m = new EffectMappingEntry(null, null, 1, false, false, null, null, null);
        assertEquals("", m.getSourceEffect());
        assertTrue(m.getTargetEffects().isEmpty());
        assertFalse(m.matches("a:b"));
    }

    @Test
    void sameAsIgnoresOrigin() {
        EffectMappingEntry a = new EffectMappingEntry("a:b", "c:d", 1, false, false, "", "", "one");
        EffectMappingEntry b = new EffectMappingEntry("a:b", "c:d", 1, false, false, "", "", "two");
        assertTrue(a.sameAs(b));
        assertFalse(a.sameAs(new EffectMappingEntry("a:b", "c:d", 2, false, false, "", "", "one")));
        assertFalse(a.sameAs(null));
    }

    @Test
    void lookupOfTheSource() {
        EffectMappingEntry bi = new EffectMappingEntry("a:b", "c:d", 1, false, false, "", "", "");
        assertTrue(bi.lookupFindsTarget(false));
        assertTrue(bi.lookupFindsTarget(true));
        EffectMappingEntry uni = new EffectMappingEntry("a:b", "c:d", 1, false, true, "", "", "");
        assertFalse(uni.lookupFindsTarget(false), "hasEffect/getEffect of a unidirectional source must not find the target");
        assertTrue(uni.lookupFindsTarget(true), "removeEffect of a unidirectional source must remove the target");
        EffectMappingEntry visual = new EffectMappingEntry("a:b", "c:d", 1, true, false, "", "", "");
        assertFalse(visual.lookupFindsTarget(false));
        assertFalse(visual.lookupFindsTarget(true));
    }
}
