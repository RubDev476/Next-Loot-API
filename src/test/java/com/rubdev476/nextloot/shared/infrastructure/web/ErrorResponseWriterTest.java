package com.rubdev476.nextloot.shared.infrastructure.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorResponseWriterTest {

    @Test
    void write_serializesStandardApiResponseErrorJson_whenInvokedFromFilter() throws Exception {
        ErrorResponseWriter writer = new ErrorResponseWriter(new ObjectMapper());
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, "Demasiadas peticiones", "/api/v1/products", 429);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString())
                .contains("\"error\":true")
                .contains("\"message\":\"Demasiadas peticiones\"")
                .contains("\"path\":\"/api/v1/products\"")
                .contains("\"status\":429")
                .contains("\"data\":[]");
    }
}
