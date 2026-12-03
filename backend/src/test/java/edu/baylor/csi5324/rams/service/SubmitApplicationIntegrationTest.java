package edu.baylor.csi5324.rams.service;

import edu.baylor.csi5324.rams.domain.*;
import edu.baylor.csi5324.rams.repository.*;
import edu.baylor.csi5324.rams.web.SubmitApplicationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:submit-application;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
@Transactional
class SubmitApplicationIntegrationTest {

    @Autowired ApplicationService service;
    @Autowired JobPostingService jobPostingService;
    @Autowired java.time.Clock clock;
    @Autowired ApplicationRepository applications;
    @Autowired ApplicantRepository applicants;
    @Autowired ResumeRepository resumes;
    @Autowired CompanyRepository companies;
    @Autowired RecruiterRepository recruiters;
    @Autowired JobPostingRepository jobs;
    @Autowired PasswordEncoder encoder;

    private Applicant applicant;
    private Resume resume;
    private JobPosting job;
    private Recruiter recruiter;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();

        applicant = applicants.save(new Applicant(
                "submit-applicant-" + suffix + "@example.com",
                encoder.encode("Applicant test password"),
                "Integration Applicant",
                AccountStatus.ACTIVE));

        resume = resumes.save(new Resume(
                applicant,
                "resume.pdf",
                new byte[] {1, 2, 3}));

        Company company = companies.save(
                new Company("Integration Co " + suffix));

        recruiter = recruiters.save(new Recruiter(
                "submit-recruiter-" + suffix + "@example.com",
                encoder.encode("Recruiter test password"),
                "Integration Recruiter",
                company,
                AccountStatus.ACTIVE));

        job = new JobPosting(
                new PostingDetails(
                        "Integration Job",
                        "Integration description",
                        "Waco, TX",
                        "FULL_TIME",
                        LocalDate.now().plusYears(2)),
                recruiter,
                LocalDateTime.now());

        job.markPublished(recruiter, LocalDateTime.now());
        job = jobs.saveAndFlush(job);
    }

    // Test 1: Successful application submission and persistence.
    @Test
    void submitPersistsRecordAndHistoryReadsSameApplication() {

        var result = service.submitApplication(
                new SubmitApplicationRequest(
                        applicant.getId(),
                        job.getId(),
                        resume.getId(),
                        "Hello!"));

        assertEquals(ApplicationStage.SUBMITTED, result.stage());

        Application saved = applications
                .findById(result.applicationId())
                .orElseThrow();

        assertArrayEquals(
                new byte[] {1, 2, 3},
                saved.getSubmittedResume());

        assertEquals("Hello!", saved.getCoverLetter());

        assertEquals(
                result.applicationId(),
                service.listApplications(applicant.getId())
                        .getFirst().applicationId());
    }

    // Test 2: Duplicate applications must be rejected.
    @Test
    void rejectsDuplicateApplication() {

        service.submitApplication(
                new SubmitApplicationRequest(
                        applicant.getId(),
                        job.getId(),
                        resume.getId(),
                        "First application"));

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.submitApplication(
                        new SubmitApplicationRequest(
                                applicant.getId(),
                                job.getId(),
                                resume.getId(),
                                "Duplicate application")));

        assertEquals(
                "You have already applied to this job.",
                exception.getMessage());

        assertEquals(
                1,
                applications.findByApplicantId(
                        applicant.getId()).size());
    }

    // Test 3: Applications to closed jobs must be rejected.
    @Test
    void rejectsApplicationToClosedJob() {

        job.closePosting();
        jobs.saveAndFlush(job);

        assertEquals(PostingStatus.CLOSED, job.getStatus());

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.submitApplication(
                        new SubmitApplicationRequest(
                                applicant.getId(),
                                job.getId(),
                                resume.getId(),
                                "Application to closed job")));

        assertEquals(
                "Job posting is not open for applications.",
                exception.getMessage());

        assertTrue(
                applications.findByApplicantId(
                        applicant.getId()).isEmpty());
    }
    // Helper: Create an expired posting that is still PUBLISHED.
    private void expireJob() {
        job.updateDetails(new PostingDetails(
                "Integration Job",
                "Integration description",
                "Waco, TX",
                "FULL_TIME",
                LocalDate.now(clock).minusDays(1)));

        jobs.saveAndFlush(job);

        assertEquals(PostingStatus.PUBLISHED, job.getStatus());
        assertTrue(job.getClosingDate().isBefore(LocalDate.now(clock)));
    }

    // Test 4: Applications to expired jobs must be rejected.
    @Test
    void rejectsApplicationToExpiredJob() {

        expireJob();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.submitApplication(
                        new SubmitApplicationRequest(
                                applicant.getId(),
                                job.getId(),
                                resume.getId(),
                                "Application to expired job")));

        assertEquals(
                "Job posting is not open for applications.",
                exception.getMessage());

        assertTrue(
                applications.findByApplicantId(
                        applicant.getId()).isEmpty());
    }

    // Test 5: Recruiters can close expired postings.
    @Test
    void recruiterCanCloseExpiredJob() {

        expireJob();

        JobPosting closed = jobPostingService.close(
                job.getId(),
                recruiter);

        assertEquals(PostingStatus.CLOSED, closed.getStatus());

        jobs.flush();

        assertEquals(
                PostingStatus.CLOSED,
                jobs.findById(job.getId())
                        .orElseThrow()
                        .getStatus());
    }
}