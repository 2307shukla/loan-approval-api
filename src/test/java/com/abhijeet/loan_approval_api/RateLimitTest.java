package com.abhijeet.loan_approval_api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "jwt.secret=test-only-secret-not-used-anywhere-else-0123456789",
    "spring.datasource.url=jdbc:h2:mem:rate-limit",
    "ratelimit.requests-per-minute=3",
    "ratelimit.auth-requests-per-minute=2"
})
@AutoConfigureMockMvc
class RateLimitTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void apiIsLimitedButSwaggerPagesAreNot() throws Exception {
        for (int i = 0; i < 20; i++) {
            mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
            mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        }
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/api/loan/all")).andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/loan/all"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"));

        // Sign-in has its own, tighter budget to slow password guessing.
        String body = "{\"username\":\"nobody\",\"password\":\"test-only-password\"}";
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isTooManyRequests());
        // An encoded path reaches the same handler, so it must share the same budget.
        mvc.perform(post(java.net.URI.create("/%61pi/auth/login"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isTooManyRequests());
    }
}
