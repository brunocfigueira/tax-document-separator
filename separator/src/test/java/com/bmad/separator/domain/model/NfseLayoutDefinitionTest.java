package com.bmad.separator.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NfseLayoutDefinitionTest {

    @Test
    void shouldConstructViaNoArgsAndSetFields() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setId(1L);
        layout.setName("ABRASF");
        layout.setEnabled(true);
        layout.setCreatedAt(Instant.now());

        assertEquals(1L, layout.getId());
        assertEquals("ABRASF", layout.getName());
        assertTrue(layout.isEnabled());
        assertNotNull(layout.getCreatedAt());
        assertNull(layout.getUpdatedAt());
        assertNull(layout.getLayoutThreshold());
    }

    @Test
    void shouldInitializeNullListsOnPostLoad() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();

        layout.initializeNullLists();

        assertNotNull(layout.getNamespacePatterns());
        assertTrue(layout.getNamespacePatterns().isEmpty());
        assertNotNull(layout.getRootTags());
        assertTrue(layout.getRootTags().isEmpty());
        assertNotNull(layout.getHighSpecificityTags());
        assertTrue(layout.getHighSpecificityTags().isEmpty());
        assertNotNull(layout.getMediumSpecificityTags());
        assertTrue(layout.getMediumSpecificityTags().isEmpty());
        assertNotNull(layout.getContextualTags());
        assertTrue(layout.getContextualTags().isEmpty());
    }

    @Test
    void shouldNotOverwriteExistingListsOnPostLoad() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        layout.setNamespacePatterns(List.of("http://www.abrasf.org.br/nfse.xsd"));
        layout.setRootTags(List.of("CompNfse"));

        layout.initializeNullLists();

        assertEquals(1, layout.getNamespacePatterns().size());
        assertEquals("http://www.abrasf.org.br/nfse.xsd", layout.getNamespacePatterns().get(0));
        assertEquals(1, layout.getRootTags().size());
        assertEquals("CompNfse", layout.getRootTags().get(0));
    }

    @Test
    void shouldUseIdForEqualityViaLongComparison() {
        NfseLayoutDefinition a = new NfseLayoutDefinition();
        a.setId(42L);

        NfseLayoutDefinition b = new NfseLayoutDefinition();
        b.setId(42L);

        NfseLayoutDefinition c = new NfseLayoutDefinition();
        c.setId(99L);

        assertEquals(a.getId(), b.getId());
        assertTrue(a.getId().compareTo(c.getId()) < 0);
    }

    @Test
    void shouldReturnNullLayoutThresholdByDefault() {
        NfseLayoutDefinition layout = new NfseLayoutDefinition();
        assertNull(layout.getLayoutThreshold());
    }
}
