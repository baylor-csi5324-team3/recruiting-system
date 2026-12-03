package edu.baylor.csi5324.rams.web;

import jakarta.validation.constraints.NotNull;

/** Confirmed materials for the Submit Job Application use case. */
public record SubmitApplicationRequest(
        @NotNull(message = "Applicant ID is required.")
        Long applicantId,

        @NotNull(message = "Job posting ID is required.")
        Long jobPostingId,

        @NotNull(message = "Please select or upload a resume.")
        Long resumeId,

        String coverLetter) {}