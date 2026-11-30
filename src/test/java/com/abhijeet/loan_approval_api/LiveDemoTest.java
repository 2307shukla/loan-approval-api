package com.abhijeet.loan_approval_api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** What a visitor to the live deployment sees. */
@SpringBootTest(properties = {
    "jwt.secret=test-only-secret-not-used-anywhere-else-0123456789",
    "spring.datasource.url=jdbc:h2:mem:live-demo"
})
@AutoConfigureMockMvc
class LiveDemoTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void homePageIsTheWebDemoAndNeedsNoSignIn() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
        mvc.perform(get("/index.html")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/swagger-ui.html")));
        mvc.perform(get("/app.js")).andExpect(status().isOk());
        mvc.perform(get("/app.css")).andExpect(status().isOk());
        mvc.perform(get("/favicon.svg")).andExpect(status().isOk());
    }

    @Test
    void swaggerSendsTheTokenExceptOnSignIn() throws Exception {
        mvc.perform(get("/v3/api-docs"))
            .andExpect(jsonPath("$.security[0].bearerAuth").exists())
            .andExpect(jsonPath("$.paths['/api/auth/login'].post.security").isEmpty())
            .andExpect(jsonPath("$.paths['/api/auth/register'].post.security").isEmpty());
    }

    @Test
    void everyResponseCarriesARequestId() throws Exception {
        mvc.perform(get("/api/loan/all")).andExpect(header().exists("X-Request-Id"));
        mvc.perform(get("/actuator/health").header("X-Request-Id", "trace-123"))
            .andExpect(header().string("X-Request-Id", "trace-123"));
        mvc.perform(get("/actuator/health").header("X-Request-Id", "bad id <script>"))
            .andExpect(header().string("X-Request-Id", org.hamcrest.Matchers.matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void infoEndpointShowsTheRunningBuild() throws Exception {
        mvc.perform(get("/actuator/info"))
            .andExpect(jsonPath("$.build.version").value("0.0.1-SNAPSHOT"))
            .andExpect(jsonPath("$.build.time").value(org.hamcrest.Matchers.startsWith("20")));
    }
}
