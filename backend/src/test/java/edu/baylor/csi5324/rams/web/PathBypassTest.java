package edu.baylor.csi5324.rams.web;

import edu.baylor.csi5324.rams.domain.*;
import edu.baylor.csi5324.rams.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Paths with ;matrix content, encoded separators or trailing slashes must not skip the identity check. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:path-bypass;DB_CLOSE_DELAY=-1",
        "spring.jpa.show-sql=false", "rams.login.enforce=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PathBypassTest {
    @Autowired MockMvc mvc;
    @Autowired UserAccountRepository accounts;
    @Autowired ApplicantRepository applicants;
    @Autowired PasswordEncoder encoder;
    private static final String SECRET = "Gate secret 2026";
    private Applicant ann;
    private Applicant bob;

    @BeforeEach
    void setUp() {
        applicants.deleteAll();
        accounts.deleteAll();
        ann = applicants.save(new Applicant("ann@example.com", encoder.encode(SECRET), "Ann", AccountStatus.ACTIVE));
        bob = applicants.save(new Applicant("bob@example.com", encoder.encode(SECRET), "Bob", AccountStatus.ACTIVE));
    }

    private MockHttpSession signInAsAnn() throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/accounts/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ann@example.com\",\"password\":\"" + SECRET + "\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private List<String> tricks(long id) {
        return List.of(
                "/api/applicants;x/" + id + "/resumes",
                "/api/applicants;x/" + id + "/saved-jobs",
                "/api/applicants/" + id + ";x/resumes",
                "/api;x/applicants/" + id + "/resumes",
                "/api/applicants;x",
                "/api/accounts/directory;x",
                "/api/applicants%3Bx/" + id + "/resumes",
                "/api/applicants%3bx/" + id + "/saved-jobs",
                "/api/applicants%2F" + id + "/resumes",
                "/api/applicants/../applicants/" + id + "/resumes");
    }

    private void assertRefused(String path, MockHttpSession session) throws Exception {
        var request = get(URI.create(path));
        if (session != null) request.session(session);
        int status = mvc.perform(request).andReturn().getResponse().getStatus();
        assertThat(status).as(path).isIn(400, 401, 403);
    }

    @Test
    void pathTricksAreRefusedWithoutSignIn() throws Exception {
        for (String path : tricks(bob.getId())) assertRefused(path, null);
        mvc.perform(get(URI.create("/api/applicants;x/" + bob.getId() + "/resumes")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid request path."));
    }

    @Test
    void pathTricksAreRefusedForAnotherApplicant() throws Exception {
        MockHttpSession session = signInAsAnn();
        for (String path : tricks(bob.getId())) assertRefused(path, session);
    }

    @Test
    void trailingAndDoubleSlashesAreStillChecked() throws Exception {
        MockHttpSession session = signInAsAnn();
        for (String path : List.of("/api/applicants/" + bob.getId() + "/resumes/",
                "/api//applicants/" + bob.getId() + "/saved-jobs", "/api/applicants/", "/api/accounts/directory/")) {
            assertRefused(path, null);
        }
        assertRefused("/api/applicants/" + bob.getId() + "/resumes/", session);
        assertRefused("/api//applicants/" + bob.getId() + "/saved-jobs/", session);
        assertRefused("/api/applicants/", session);
    }

    @Test
    void normalPathsStillWorkForTheRightUser() throws Exception {
        MockHttpSession session = signInAsAnn();
        mvc.perform(get("/api/applicants/" + ann.getId() + "/resumes").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/applicants/" + ann.getId() + "/saved-jobs").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/accounts/directory").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/applicants/" + bob.getId() + "/resumes").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/applicants/" + ann.getId() + "/resumes")).andExpect(status().isUnauthorized());
    }
}
