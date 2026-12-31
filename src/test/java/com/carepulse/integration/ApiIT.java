package com.carepulse.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@AutoConfigureObservability
class ApiIT extends AbstractIntegrationBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String token() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff\",\"password\":\"staff-password\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    @Test
    void protectedEndpointsRequireAValidJwt() throws Exception {
        mvc.perform(get("/api/analytics/drop-offs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/analytics/drop-offs").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/analytics/drop-offs").header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk());
    }

    @Test
    void httpFlow_createPatientAndCampaign_actionSuppresses_andMutationsAreAudited() throws Exception {
        String auth = "Bearer " + token();

        mvc.perform(post("/api/patients").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientRef\":\"p-http\",\"firstName\":\"Ada\",\"email\":\"ada@example.com\","
                                + "\"phone\":\"+15550001111\",\"consents\":{\"SMS\":\"OPT_IN\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.consents.SMS").value("OPT_IN"))
                .andExpect(jsonPath("$.email").doesNotExist());
        mvc.perform(post("/api/patients").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientRef\":\"p-http\",\"firstName\":\"Ada\"}"))
                .andExpect(status().isConflict());

        String campaign = mvc.perform(post("/api/campaigns").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Demo\",\"type\":\"APPOINTMENT\",\"steps\":[{\"channel\":\"SMS\","
                                + "\"templateId\":\"appointment_reminder_sms\",\"waitSeconds\":0},{\"channel\":\"EMAIL\","
                                + "\"templateId\":\"appointment_reminder_email\",\"waitSeconds\":3600}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.steps.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        String id = json.readTree(campaign).get("id").asText();

        mvc.perform(post("/api/campaigns/" + id + "/schedule").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SCHEDULED"));
        mvc.perform(post("/api/campaigns/" + id + "/schedule").header("Authorization", auth))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/actions").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientRef\":\"p-http\",\"actionType\":\"APPOINTMENT_CONFIRMED\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/journeys/p-http").header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(get("/api/journeys/ghost").header("Authorization", auth)).andExpect(status().isNotFound());

        assertThat(count("SELECT count(*) FROM audit_log WHERE actor = 'staff'")).isGreaterThanOrEqualTo(4);
    }

    @Test
    void listEndpointsAndSuppressionPowerTheUi() throws Exception {
        String auth = "Bearer " + token();
        mvc.perform(post("/api/patients").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientRef\":\"p-ui\",\"firstName\":\"Ada\",\"consents\":{\"EMAIL\":\"OPT_IN\"}}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/patients").header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].patientRef").value("p-ui"))
                .andExpect(jsonPath("$[0].consents.EMAIL").value("OPT_IN"));
        mvc.perform(get("/api/campaigns").header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(get("/api/journeys").header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(get("/api/dlq").header("Authorization", auth)).andExpect(status().isOk());

        mvc.perform(post("/api/suppressions").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientRef\":\"p-ui\",\"reason\":\"test\",\"hours\":1}"))
                .andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM suppression_list")).isEqualTo(1);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/suppressions/p-ui")
                        .header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.removed").value(1));
        mvc.perform(get("/api/audit").header("Authorization", auth)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").exists());
    }

    @Test
    void validationErrorsReturn400() throws Exception {
        String auth = "Bearer " + token();
        mvc.perform(post("/api/campaigns").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"type\":\"y\",\"steps\":[{\"channel\":\"SMS\","
                                + "\"templateId\":\"does_not_exist\",\"waitSeconds\":0}]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/campaigns").header("Authorization", auth).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"type\":\"y\",\"steps\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void prometheusEndpointExposesCarePulseMetrics() throws Exception {
        String body = mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("carepulse_dead_letter_depth", "carepulse_journey_state{state=\"ACTIVE\"",
                "carepulse_scheduler_run_seconds_count", "carepulse_journeys_completed_total");
    }
}
