package com.socialapp.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FrontendOriginsTest {
    @Test
    void parsesMultipleCommaSeparatedOrigins() {
        assertEquals(
                List.of("http://localhost:4200", "https://bebok.example"),
                FrontendOrigins.parse(" http://localhost:4200, https://bebok.example ")
        );
    }

    @Test
    void rejectsAnEmptyOriginList() {
        assertThrows(IllegalArgumentException.class, () -> FrontendOrigins.parse(" , "));
    }
}
