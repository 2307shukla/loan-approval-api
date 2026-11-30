package com.abhijeet.loan_approval_api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "jwt.secret=test-only-secret-not-used-anywhere-else-0123456789",
    "DATABASE_URL=jdbc:h2:mem:from-env",
    "JWT_EXPIRATION_MS=1234"
})
@AutoConfigureMockMvc
class PublicEndpointsAndConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment env;

    @Test
    void swaggerUiIsPointedAtTheApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs/swagger-config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void registerAndLoginArePublic() throws Exception {
        String body = "{\"username\":\"test-user\",\"password\":\"test-only-password\"}";
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void documentedEnvironmentVariablesAreHonoured() {
        assertEquals("jdbc:h2:mem:from-env", env.getProperty("spring.datasource.url"));
        assertEquals("1234", env.getProperty("jwt.expiration"));
        assertEquals("framework", env.getProperty("server.forward-headers-strategy"));
    }
}
