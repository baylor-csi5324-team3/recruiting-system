package edu.baylor.csi5324.rams.web;

import edu.baylor.csi5324.rams.domain.*;
import edu.baylor.csi5324.rams.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Exercises the real HTTP endpoints, authorization and persisted application materials. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:application-materials;DB_CLOSE_DELAY=-1",
        "rams.login.enforce=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApplicationMaterialsAndWithdrawalIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ApplicantRepository applicants;
    @Autowired RecruiterRepository recruiters;
    @Autowired CompanyRepository companies;
    @Autowired JobPostingRepository jobs;
    @Autowired ApplicationRepository applications;
    @Autowired PasswordEncoder encoder;

    private static final String PASSWORD = "Materials test password";
    private static final byte[] PDF = {37, 80, 68, 70, 45, 49};
    private static final String LETTER = "Dear recruiter,\nI would like to apply.";
    private Applicant applicant;
    private Recruiter recruiter;
    private Recruiter outsider;
    private Application application;
    private JobPosting posting;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();
        String passwordHash = encoder.encode(PASSWORD);
        Company company = companies.save(new Company("Materials " + suffix));
        Company other = companies.save(new Company("Outside " + suffix));
        applicant = applicants.save(new Applicant("materials-a-" + suffix + "@example.com",
                passwordHash, "Applicant", AccountStatus.ACTIVE));
        recruiter = recruiters.save(new Recruiter("materials-r-" + suffix + "@example.com",
                passwordHash, "Recruiter", company, AccountStatus.ACTIVE));
        outsider = recruiters.save(new Recruiter("materials-o-" + suffix + "@example.com",
                passwordHash, "Outsider", other, AccountStatus.ACTIVE));
        posting = jobs.save(new JobPosting(new PostingDetails("Engineer", "Description",
                "Waco, TX", "FULL_TIME", LocalDate.now().plusYears(1)), recruiter, LocalDateTime.now()));
        Resume resume = new Resume(applicant, "submitted.pdf", PDF);
        application = applications.saveAndFlush(Application.submittedWithMaterials(
                applicant, posting, LocalDateTime.now(), resume, LETTER));
    }

    private MockHttpSession signIn(UserAccount user) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/accounts/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    @Test
    void recruiterCannotWithdrawButApplicantCan() throws Exception {
        String path = "/api/applications/" + application.getId();
        MockHttpSession recruiterSession = signIn(recruiter);
        mvc.perform(patch(path + "/stage").session(recruiterSession)
                        .header("X-Recruiter-Id", recruiter.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"WITHDRAWN\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only the applicant can withdraw an application."));
        mvc.perform(post(path + "/withdraw").session(recruiterSession)
                        .header("X-Applicant-Id", applicant.getId()))
                .andExpect(status().isForbidden());

        MockHttpSession applicantSession = signIn(applicant);
        mvc.perform(get(path).session(applicantSession).header("X-Applicant-Id", applicant.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stage").value("SUBMITTED"))
                .andExpect(jsonPath("$.stageHistory.length()").value(1));
        mvc.perform(post(path + "/withdraw").session(applicantSession)
                        .header("X-Applicant-Id", applicant.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stage").value("WITHDRAWN"))
                .andExpect(jsonPath("$.stageHistory.length()").value(2));
    }

    @Test
    void recruiterDownloadsOriginalResumeAndOutsiderIsRejected() throws Exception {
        String path = "/api/applications/" + application.getId() + "/resume";
        mvc.perform(get(path).session(signIn(recruiter)).header("X-Recruiter-Id", recruiter.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("submitted.pdf")))
                .andExpect(content().bytes(PDF));
        mvc.perform(get(path).session(signIn(outsider)).header("X-Recruiter-Id", outsider.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The application belongs to another company."));
        mvc.perform(get(path).header("X-Recruiter-Id", recruiter.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void candidatePipelineExposesCoverLetterOnlyToSameCompany() throws Exception {
        mvc.perform(get("/api/applications/candidates").session(signIn(recruiter))
                        .header("X-Recruiter-Id", recruiter.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(application.getId().intValue()))
                .andExpect(jsonPath("$[0].coverLetter").value(LETTER))
                .andExpect(jsonPath("$[0].submittedResume").doesNotExist());
        mvc.perform(get("/api/applications/candidates").session(signIn(outsider))
                        .header("X-Recruiter-Id", outsider.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void missingSubmittedResumeReturnsReadableError() throws Exception {
        Applicant otherApplicant = applicants.save(new Applicant("no-resume-" + UUID.randomUUID() + "@example.com",
                encoder.encode(PASSWORD), "Legacy Applicant", AccountStatus.ACTIVE));
        Application legacy = applications.saveAndFlush(new Application(otherApplicant, posting, LocalDateTime.now()));
        mvc.perform(get("/api/applications/" + legacy.getId() + "/resume")
                        .session(signIn(recruiter)).header("X-Recruiter-Id", recruiter.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This application has no submitted resume file."));
    }
}
