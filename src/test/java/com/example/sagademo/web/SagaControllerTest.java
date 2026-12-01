package com.example.sagademo.web;

import com.example.sagademo.service.SagaDemoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SagaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SagaDemoService demo;

    @BeforeEach
    void reset() {
        demo.reset();
    }

    @Test
    void listsScenarios() throws Exception {
        mockMvc.perform(get("/api/scenarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(9))
                .andExpect(jsonPath("$[0].id").value("HAPPY_PATH"))
                .andExpect(jsonPath("$[0].expectedOutcome").isNotEmpty());
    }

    @Test
    void comparesBothImplementations() throws Exception {
        mockMvc.perform(post("/api/scenarios/compare")
                        .param("scenario", "HOTEL_SOLD_OUT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scenario").value("HOTEL_SOLD_OUT"))
                .andExpect(jsonPath("$.orchestration.status").value("COMPENSATED"))
                .andExpect(jsonPath("$.choreography.status").value("COMPENSATED"))
                .andExpect(jsonPath("$.orchestration.mode").value("ORCHESTRATION"))
                .andExpect(jsonPath("$.choreography.mode").value("CHOREOGRAPHY"))
                .andExpect(jsonPath("$.verdict").isNotEmpty());
    }

    @Test
    void runsOneSagaAndReadsItBack() throws Exception {
        String response = mockMvc.perform(post("/api/sagas")
                        .param("mode", "CHOREOGRAPHY")
                        .param("scenario", "FLAKY_TICKETING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.mode").value("CHOREOGRAPHY"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String id = com.jayway.jsonpath.JsonPath.read(response, "$.id");

        mockMvc.perform(get("/api/sagas/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.events.length()").isNumber());
    }

    @Test
    void exposesMetricsAndParticipants() throws Exception {
        demo.run(com.example.sagademo.core.SagaMode.ORCHESTRATION,
                com.example.sagademo.core.Scenario.HAPPY_PATH);

        mockMvc.perform(get("/api/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSagas").value(1))
                .andExpect(jsonPath("$.completed").value(1))
                .andExpect(jsonPath("$.byMode.ORCHESTRATION").value(1));

        mockMvc.perform(get("/api/participants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].service").value("Flight"))
                .andExpect(jsonPath("$[0].activeRecords").value(1));
    }

    @Test
    void rejectsAnUnknownMode() throws Exception {
        mockMvc.perform(post("/api/sagas")
                        .param("mode", "SIDEWAYS")
                        .param("scenario", "HAPPY_PATH"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void returns404ForAnUnknownSaga() throws Exception {
        mockMvc.perform(get("/api/sagas/not-a-real-saga"))
                .andExpect(status().isNotFound());
    }

    @Test
    void resetClearsEverything() throws Exception {
        demo.compare(com.example.sagademo.core.Scenario.CAR_UNAVAILABLE);

        mockMvc.perform(post("/api/admin/reset"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reset").value(true));

        mockMvc.perform(get("/api/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSagas").value(0));
    }
}
