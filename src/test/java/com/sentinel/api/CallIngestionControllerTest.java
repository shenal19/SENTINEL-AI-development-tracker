package com.sentinel.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sentinel.domain.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import java.time.Instant;
import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class CallIngestionControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test void healthEndpointReturnsDashboardCompatibleJson() throws Exception {
        mvc.perform(get("/api/v1/calls/health"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.service").value("sentinel-ai-ingestion"));
    }

    @Test void acceptsAndFlagsAValidCall() throws Exception {
        var event = new CallEvent("api-evt-1", "api-call-1", Instant.now(), false, false,
            List.of(new TranscriptMessage("AGENT", "Your balance is INR 5000.", Instant.now())));
        mvc.perform(post("/api/v1/calls/evaluate").contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(event)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("FLAGGED"))
            .andExpect(jsonPath("$.violations[0].policyId").value("P001"));
    }

    @Test void rejectsInvalidPayload() throws Exception {
        mvc.perform(post("/api/v1/calls/evaluate").contentType(MediaType.APPLICATION_JSON)
            .content("{\"eventId\":\"\",\"callId\":\"\",\"messages\":[]}"))
            .andExpect(status().isBadRequest());
    }
}
