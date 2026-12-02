package edu.baylor.csi5324.rams.web;

import edu.baylor.csi5324.rams.domain.Application;
import edu.baylor.csi5324.rams.domain.ApplicationStage;
import edu.baylor.csi5324.rams.domain.StageRecord;
import java.time.LocalDateTime;
import java.util.List;

/** Candidate pipeline read model, without resume binary content. */
public record RecruiterApplicationResponse(Long id, Long jobId, String name,
        String email, String phone, String location, String headline, String bio, ApplicationStage stage, LocalDateTime submittedAt,
        String resumeFilename, String coverLetter, List<StageRecord> history) {
    public static RecruiterApplicationResponse from(Application application) {
        var profile = application.getApplicant().getDetails();
        return new RecruiterApplicationResponse(application.getId(),
                application.getJobPosting().getId(), application.getApplicant().getName(),
                profile.email(), profile.phone(), profile.location(), profile.headline(), profile.bio(),
                application.getStage(),
                application.getSubmitDate(), application.getResumeFilename(),
                application.getCoverLetter(), application.getStageHistory());
    }
}
