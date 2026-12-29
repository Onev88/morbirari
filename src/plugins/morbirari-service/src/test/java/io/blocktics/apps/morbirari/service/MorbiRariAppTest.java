package io.blocktics.apps.morbirari.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Portado de app-morbirari (generación 1.x) a morbirari-service. */
class MorbiRariAppTest {

    @Test
    void descriptorRoutesAndPermissionsAreConfigured() {
        MorbiRariApp app = new MorbiRariApp();
        assertEquals("morbirari", app.descriptor().name());
        assertFalse(app.descriptor().bundled());
        assertEquals(2, app.permissions().size());
        assertTrue(app.routes().stream().anyMatch(r -> r.prefix().equals("/mr") && r.isPublic()));
        assertTrue(app.routes().stream().anyMatch(r -> r.prefix().equals("/admin/morbirari") && !r.isPublic()));
        assertEquals(1, app.navigation().size());
        assertEquals(1, app.widgets().size());
    }
}
