package edu.baylor.csi5324.rams.web;

import edu.baylor.csi5324.rams.service.ApplicationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ApplicationController.class)
class SubmitApplicationControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ApplicationService service;

    // Test 1: All required fields are missing.
    @Test
    void rejectsMissingRequiredFields() throws Exception {

        mvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message",
                        containsString("Applicant ID is required.")))
                .andExpect(jsonPath("$.message",
                        containsString("Job posting ID is required.")))
                .andExpect(jsonPath("$.message",
                        containsString("Please select or upload a resume.")));

        verifyNoInteractions(service);
    }

    // Test 2: Only the resume is missing.
    @Test
    void rejectsMissingResume() throws Exception {

        mvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "applicantId": 1,
                                    "jobPostingId": 2
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Please select or upload a resume."));

        verifyNoInteractions(service);
    }
}