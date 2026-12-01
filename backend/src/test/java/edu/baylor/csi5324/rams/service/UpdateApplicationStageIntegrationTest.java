
package edu.baylor.csi5324.rams.service;

import edu.baylor.csi5324.rams.domain.*;
import edu.baylor.csi5324.rams.repository.*;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UpdateApplicationStageIntegrationTest {

    @Autowired
    private ApplicationService service;

    @Autowired
    private ApplicationRepository applications;

    @Autowired
    private UserAccountRepository accounts;

    @Autowired
    private ApplicantRepository applicants;

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private RecruiterRepository recruiters;

    @Autowired
    private JobPostingRepository jobs;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void recruiterStageUpdateIsPersistedAndVisibleToApplicant() {

        // Step 1: Create an applicant.

        Applicant applicant = applicants.save(
                new Applicant("stage-a@example.com", encoder.encode("test password"), "Applicant", AccountStatus.ACTIVE));

        // Step 2: Create a company and recruiter.
        Company company = companies.save(
                new Company("Stage Test Co"));


        Recruiter recruiter = recruiters.save(
                new Recruiter("stage-r@example.com", encoder.encode("test password"), "Recruiter", company, AccountStatus.ACTIVE));

        // Step 3: Create a job posting.
        JobPosting posting = jobs.save(
                new JobPosting(
                        new PostingDetails(
                                "Engineer",
                                "Test position",
                                "Waco, TX",
                                "FULL_TIME",
                                LocalDate.now().plusYears(1)),
                        recruiter,
                        LocalDateTime.now()));

        // Step 4: Create a submitted application.
        Application application = applications.saveAndFlush(
                new Application(
                        applicant,
                        posting,
                        LocalDateTime.now()));

        // Step 5: Recruiter updates the application stage.
        service.updateStage(
                application.getId(),
                recruiter.getId(),
                ApplicationStage.UNDER_REVIEW);

        // Step 6: Flush changes and clear persistence context.
        entityManager.flush();
        entityManager.clear();

        // Step 7: Reload the application from the database.
        Application reloaded = applications
                .findById(application.getId())
                .orElseThrow();

        assertEquals(
                ApplicationStage.UNDER_REVIEW,
                reloaded.getStage());

        assertNotNull(reloaded.getStageUpdatedAt());

        // Step 8: Applicant can view the updated stage.
        ApplicationSummary summary =
                service.getApplicationDetails(
                        application.getId(),
                        applicant.getId());

        assertEquals(
                ApplicationStage.UNDER_REVIEW,
                summary.stage());
    }
    @Test
    void candidatePipelineIsCompanyScopedAndIncludesPersistedShortlist() {
        Company company = companies.save(new Company("Candidate Co"));
        Company other = companies.save(new Company("Other Candidate Co"));
        Recruiter recruiter = recruiters.save(new Recruiter("candidate-r@example.com", "password", "Recruiter", company, AccountStatus.ACTIVE));
        Recruiter outsider = recruiters.save(new Recruiter("candidate-other@example.com", "password", "Other", other, AccountStatus.ACTIVE));
        Applicant applicant = applicants.save(new Applicant("candidate-a@example.com", "password", "Candidate", AccountStatus.ACTIVE));
        applicant.updateDetails(new ApplicantProfile(applicant.getId(), "Candidate", "candidate-a@example.com", "555-0100", "Waco", "Engineer", "Candidate bio"));
        applicants.saveAndFlush(applicant);
        JobPosting posting = jobs.save(new JobPosting(new PostingDetails("Engineer", "Test position", "Waco, TX", "FULL_TIME", LocalDate.now().plusYears(1)), recruiter, LocalDateTime.now()));
        Application application = applications.saveAndFlush(new Application(applicant, posting, LocalDateTime.now()));
        service.updateStage(application.getId(), recruiter.getId(), ApplicationStage.UNDER_REVIEW);
        service.updateStage(application.getId(), recruiter.getId(), ApplicationStage.SHORTLISTED);
        entityManager.flush();
        entityManager.clear();
        var candidates = service.listRecruiterApplications(recruiter.getId());
        assertEquals(1, candidates.size());
        assertEquals(application.getId(), candidates.get(0).id());
        assertEquals("Candidate", candidates.get(0).name());
        assertEquals("555-0100", candidates.get(0).phone());
        assertEquals("Waco", candidates.get(0).location());
        assertEquals("Engineer", candidates.get(0).headline());
        assertEquals("Candidate bio", candidates.get(0).bio());
        assertEquals(ApplicationStage.SHORTLISTED, candidates.get(0).stage());
        assertEquals(ApplicationStage.SHORTLISTED, candidates.get(0).history().get(2).getStage());
        assertTrue(service.listRecruiterApplications(outsider.getId()).isEmpty());
        assertEquals(ApplicationStage.SHORTLISTED, service.getApplicationDetails(application.getId(), applicant.getId()).stage());
        service.updateStage(application.getId(), recruiter.getId(), ApplicationStage.INTERVIEW);
        assertEquals(ApplicationStage.INTERVIEW, service.listRecruiterApplications(recruiter.getId()).get(0).stage());
    }
}
