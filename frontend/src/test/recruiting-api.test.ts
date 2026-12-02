
import {
    afterEach,
    beforeEach,
    describe,
    expect,
    it,
    vi,
} from "vitest";

import {
    loadApplicantApplications,
    loadRecruiterApplications,
    convertApplication,
    fetchSubmittedResume,
    toBackendStage,
    type Actor,
} from "@/lib/recruiting-api";

describe("KAN-80: My Applications real backend", () => {
    const applicant: Actor = {
        id: 1,
        name: "Test Applicant",
        email: "applicant@example.com",
        role: "Applicant",
        company: null,
    };

    const submission = {
        applicationId: 10,
        applicantId: 1,
        jobPostingId: 5,
        jobTitle: "Software Engineer",
        companyName: "Example Company",
        stage: "SUBMITTED",
        submittedAt: "2026-11-18T10:00:00",
        resumeFilename: "resume.pdf",
    };

    const tracking = {
        applicationId: 10,
        jobTitle: "Software Engineer",
        companyName: "Example Company",
        stage: "SUBMITTED",
        stageUpdatedAt: "2026-11-18T10:00:00",
        stageHistory: [
            {
                stage: "SUBMITTED",
                changedAt: "2026-11-18T10:00:00",
                changedByUserId: 1,
            },
        ],
    };

    // Mock a backend HTTP response
    const respond = (data: unknown, status = 200): Response =>
        ({
            ok: status >= 200 && status < 300,
            status,
            json: async () => data,
        }) as Response;

    beforeEach(() => {
        vi.stubGlobal("fetch", vi.fn());
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    // TEST 1: Successfully retrieve applications
    it("loads applications from real endpoints instead of demo", async () => {
        const mockFetch = vi.mocked(fetch);

        mockFetch
            .mockResolvedValueOnce(respond([submission]))
            .mockResolvedValueOnce(respond([tracking]));

        const apps = await loadApplicantApplications(applicant);

        expect(apps).toHaveLength(1);
        expect(apps[0].id).toBe(10);
        expect(apps[0].jobId).toBe(5);
        expect(apps[0].stage).toBe("SUBMITTED");
        expect(apps[0].resumeFilename).toBe("resume.pdf");
        expect(apps[0].history).toHaveLength(1);

        // Verify real application endpoint
        expect(mockFetch).toHaveBeenCalledWith(
            "/api/applications?applicantId=1",
            undefined
        );

        // Verify real tracking endpoint
        expect(mockFetch).toHaveBeenCalledWith(
            "/api/applications/tracking",
            {
                headers: {
                    "X-Applicant-Id": "1",
                },
            }
        );

        // Verify demo endpoint is NOT used
        expect(
            mockFetch.mock.calls.some(([url]) =>
                String(url).includes("/api/demo/applications")
            )
        ).toBe(false);
    });

    // TEST 2: Applicant sees updated stage after recruiter changes it
    it("shows updated stage after recruiter changes application status", async () => {
        const updatedTracking = {
            ...tracking,
            stage: "UNDER_REVIEW",
            stageUpdatedAt: "2026-11-18T11:00:00",
            stageHistory: [
                ...tracking.stageHistory,
                {
                    stage: "UNDER_REVIEW",
                    changedAt: "2026-11-18T11:00:00",
                    changedByUserId: 2,
                },
            ],
        };

        const mockFetch = vi.mocked(fetch);

        // First request: stage is SUBMITTED
        mockFetch
            .mockResolvedValueOnce(respond([submission]))
            .mockResolvedValueOnce(respond([tracking]))

            // Second request: recruiter has changed stage
            .mockResolvedValueOnce(respond([submission]))
            .mockResolvedValueOnce(respond([updatedTracking]));

        const before = await loadApplicantApplications(applicant);

        expect(before).toHaveLength(1);
        expect(before[0].stage).toBe("SUBMITTED");

        // Applicant refreshes and retrieves updated data
        const after = await loadApplicantApplications(applicant);

        expect(after).toHaveLength(1);
        expect(after[0].stage).toBe("UNDER_REVIEW");

        // Verify stage history also updates
        expect(after[0].history).toHaveLength(2);
        expect(after[0].history[1].stage).toBe("UNDER_REVIEW");
        expect(after[0].history[1].changedByUserId).toBe(2);
    });

    // TEST 3: Applicant has no applications
    it("returns empty list when applicant has no applications", async () => {
        const mockFetch = vi.mocked(fetch);

        mockFetch
            .mockResolvedValueOnce(respond([]))
            .mockResolvedValueOnce(respond([]));

        const apps = await loadApplicantApplications(applicant);

        expect(apps).toEqual([]);
        expect(mockFetch).toHaveBeenCalledTimes(2);
    });

    // TEST 4: Backend returns an error
    it("handles backend failure without returning fake data", async () => {
        const mockFetch = vi.mocked(fetch);

        mockFetch
            .mockResolvedValueOnce(
                respond({ message: "Forbidden" }, 403)
            )
            .mockResolvedValueOnce(respond([]));

        await expect(
            loadApplicantApplications(applicant)
        ).rejects.toThrow("Forbidden");

        // The application should not silently use demo data
        expect(
            mockFetch.mock.calls.some(([url]) =>
                String(url).includes("/api/demo/applications")
            )
        ).toBe(false);
    });
});


describe("KAN-78 and KAN-79: candidate pipeline", () => {
    afterEach(() => vi.unstubAllGlobals());
    it("loads candidates through the real recruiter endpoint and converts shortlisted history", async () => {
        const row = { id: 10, jobId: 5, name: "Candidate", email: "a@example.com", phone: "555-0100", location: "Waco", headline: "Engineer", bio: "Candidate bio", coverLetter: "Dear recruiter,\nI would like to apply.", stage: "SHORTLISTED", submittedAt: "2026-11-18T10:00:00", resumeFilename: "resume.pdf", history: [{ stage: "SHORTLISTED", changedAt: "2026-11-18T11:00:00", changedByUserId: 2 }] };
        const mockFetch = vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => [row] });
        vi.stubGlobal("fetch", mockFetch);
        const rows = await loadRecruiterApplications({ id: 2, name: "Recruiter", email: "r@example.com", role: "Recruiter", company: null });
        expect(mockFetch).toHaveBeenCalledExactlyOnceWith("/api/applications/candidates", { headers: { "X-Recruiter-Id": "2" } });
        expect(convertApplication(rows[0])).toMatchObject({ phone: "555-0100", location: "Waco", headline: "Engineer", bio: "Candidate bio", coverLetter: "Dear recruiter,\nI would like to apply." });
        expect(convertApplication(rows[0]).stage).toBe("Shortlisted");
        expect(convertApplication(rows[0]).history[0].stage).toBe("Shortlisted");
        expect(toBackendStage.Shortlisted).toBe("SHORTLISTED");
    });
});


describe("Submitted resume download", () => {
    afterEach(() => vi.unstubAllGlobals());

    it("retrieves the original PDF blob with the recruiter identity header", async () => {
        const pdf = new Blob(["%PDF-1.7"], { type: "application/pdf" });
        const mockFetch = vi.fn().mockResolvedValue({ ok: true, status: 200, blob: async () => pdf });
        vi.stubGlobal("fetch", mockFetch);

        expect(await fetchSubmittedResume(10, 2)).toBe(pdf);
        expect(mockFetch).toHaveBeenCalledExactlyOnceWith("/api/applications/10/resume", {
            headers: { "X-Recruiter-Id": "2" },
        });
    });

    it.each([
        [400, "This resume cannot be accessed. Refresh the candidate list and check your permissions."],
        [401, "Your session has ended. Sign in again to download the resume."],
        [403, "You do not have permission to download this resume."],
        [404, "No submitted resume file is available for this application."],
        [429, "Too many requests. Please wait a moment and try again."],
        [500, "Unable to download the resume right now. Please try again later."],
    ])("translates HTTP %s into a readable message", async (status, message) => {
        vi.stubGlobal("fetch", vi.fn().mockResolvedValue({ ok: false, status }));
        await expect(fetchSubmittedResume(10, 2)).rejects.toThrow(message);
    });

    it("handles network errors without exposing technical details", async () => {
        vi.stubGlobal("fetch", vi.fn().mockRejectedValue(new TypeError("Failed to fetch")));
        await expect(fetchSubmittedResume(10, 2)).rejects.toThrow("Check your connection and try again.");
    });

    it("rejects an empty resume file", async () => {
        vi.stubGlobal("fetch", vi.fn().mockResolvedValue({ ok: true, blob: async () => new Blob([]) }));
        await expect(fetchSubmittedResume(10, 2)).rejects.toThrow("The resume file could not be read.");
    });
});
