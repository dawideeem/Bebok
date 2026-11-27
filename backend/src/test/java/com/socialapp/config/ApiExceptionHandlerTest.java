package com.socialapp.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApiExceptionHandlerTest {
    @Test
    void reportsOversizedUploadsAsActionablePayloadTooLargeErrors() {
        var response = new ApiExceptionHandler().uploadTooLarge();

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, response.getStatusCode());
        assertEquals(
                "Plik jest zbyt duży. Maksymalny rozmiar to 5 MB.",
                response.getBody().get("message"));
    }
}
