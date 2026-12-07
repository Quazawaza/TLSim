package com.tlsim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TLSimApplicationTest {

    @Test
    void shouldExposeMainMenuAndStylesheetResourcesOnClasspath() {
        assertNotNull(TLSimApplication.class.getResource(TLSimApplication.MAIN_MENU_FXML));
        assertNotNull(TLSimApplication.class.getResource(TLSimApplication.STYLESHEET));
    }

    @Test
    void shouldRunOnJava21OrNewer() {
        assertTrue(Runtime.version().feature() >= 21);
        assertEquals("TLSim - Symulator Logistyki Kolejowej", TLSimApplication.APP_TITLE);
    }
}
