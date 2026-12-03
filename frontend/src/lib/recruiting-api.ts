import type { Application, Job, Stage, Role } from '@/features/recruiting/data';

export type Actor = { id: number; name: string; email: string; role: Role; company: string | null };
export type UserProfile = { name: string; email: string; phone: string; location: string; headline: string; bio: string; resume: string };
export type AccountRow = { id: number; name: string; email: string; role: Role; active: boolean };
/** One user from GET /api/accounts and GET /api/accounts/directory. */
export type BackendUser = { id: number; name: string; email: string; role: 'APPLICANT' | 'RECRUITER' | 'ADMINISTRATOR'; company: string | null; active: boolean };
export const fromBackendRole = (r: BackendUser['role']): Role => r === 'RECRUITER' ? 'Recruiter' : r === 'ADMINISTRATOR' ? 'Administrator' : 'Applicant';
export type BackendJob = { id: number; title: string; description: string; qualifications: string | null; companyName: string; location: string; employmentType: string; closingDate: string; postedDate: string | null; status: 'DRAFT' | 'PUBLISHED' | 'CLOSED' };

export type BackendSavedJob = {
  savedJobId: number;
  jobPostingId: number;
  jobTitle: string;
  companyName: string;
  location: string;
  employmentType: string;
  description: string;
  qualifications: string | null;
  postedDate: string | null;
  status: 'DRAFT' | 'PUBLISHED' | 'CLOSED';
  closingDate: string;
  savedAt: string;
  open: boolean;
};

export type BackendApplication = { id: number; jobId: number; name: string; email: string; phone?: string | null; location?: string | null; headline?: string | null; bio?: string | null; coverLetter?: string | null; stage: string; submittedAt: string; resumeFilename: string | null; history: { stage: string; changedAt: string; changedByUserId: number | null }[] };

export async function api<T>(url: string, options?: RequestInit): Promise<T> {
  const res = await fetch(url, options);
  if (!res.ok) {
    let message = `HTTP ${res.status}: ${url}`;
    try {
      const value: unknown = await res.json();
      if (value && typeof value === 'object') {
        const e = value as Record<string, unknown>;
        message = String(e['message'] ?? e['error'] ?? message);
      }
    } catch { /* not a JSON API error */ }
    throw new Error(message);
  }
  if (res.status === 204) {
    return undefined as T;
  }

  return res.json() as Promise<T>;
}

/** Fetch the binary snapshot and translate failures into user-facing messages. */
export async function fetchSubmittedResume(applicationId: number, recruiterId: number): Promise<Blob> {
  let response: Response;
  try {
    response = await fetch(`/api/applications/${applicationId}/resume`, {
      headers: { 'X-Recruiter-Id': String(recruiterId) },
    });
  } catch {
    throw new Error('Unable to connect to the server. Check your connection and try again.');
  }
  if (!response.ok) {
    switch (response.status) {
      case 400:
        // The existing backend reports business-rule violations as bad requests.
        throw new Error('This resume cannot be accessed. Refresh the candidate list and check your permissions.');
      case 401:
        throw new Error('Your session has ended. Sign in again to download the resume.');
      case 403:
        throw new Error('You do not have permission to download this resume.');
      case 404:
        throw new Error('No submitted resume file is available for this application.');
      case 429:
        throw new Error('Too many requests. Please wait a moment and try again.');
      default:
        throw new Error('Unable to download the resume right now. Please try again later.');
    }
  }
  try {
    const blob = await response.blob();
    if (blob.size === 0) throw new Error('Empty file');
    return blob;
  } catch {
    throw new Error('The resume file could not be read. Please try downloading it again.');
  }
}

export function bodyJson(data: unknown, headers?: Record<string, string>): RequestInit {
  return { headers: { 'Content-Type': 'application/json', ...headers }, body: JSON.stringify(data) };
}

export const toBackendStage: Record<Stage, string> = {
  'Submitted': 'SUBMITTED', 'Under review': 'UNDER_REVIEW', 'Shortlisted': 'SHORTLISTED', 'Interview': 'INTERVIEW', 'Offer': 'OFFER',
  'Accepted': 'ACCEPTED', 'Declined': 'DECLINED', 'Rejected': 'REJECTED', 'Withdrawn': 'WITHDRAWN'
};
export const fromBackendStage = (s: string): Stage => ({
  SUBMITTED: 'Submitted', UNDER_REVIEW: 'Under review', SHORTLISTED: 'Shortlisted', INTERVIEW: 'Interview', OFFER: 'Offer',
  ACCEPTED: 'Accepted', DECLINED: 'Declined', REJECTED: 'Rejected', WITHDRAWN: 'Withdrawn'
} as Record<string, Stage>)[s] ?? 'Submitted';
export const toBackendType = (s: string) => ({ 'Full-time': 'FULL_TIME', 'Part-time': 'PART_TIME',
  'Internship': 'INTERNSHIP', 'Contract': 'CONTRACT' } as Record<string, string>)[s] ?? s;
export const fromBackendType = (s: string) => ({ FULL_TIME: 'Full-time', PART_TIME: 'Part-time',
  INTERNSHIP: 'Internship', CONTRACT: 'Contract' } as Record<string, string>)[s] ?? s;
export function convertJob(job: BackendJob): Job {
  const expired =
    job.status === "PUBLISHED" && job.closingDate < new Date().toISOString().slice(0, 10);
  return {
    id: job.id,
    title: job.title,
    company: job.companyName,
    logo: job.companyName
      .trim()
      .split(/\s+/)
      .map((x) => x[0])
      .slice(0, 2)
      .join("")
      .toUpperCase(),
    color: "green",
    location: job.location,
    type: fromBackendType(job.employmentType),
    mode: "Not specified",
    salary: "Not disclosed",
    category: "Not specified",
    level: "Not specified",
    posted: job.postedDate ? new Date(job.postedDate).toLocaleDateString("en-US") : "Not published",
    closes: job.closingDate,
    status:
      job.status === "DRAFT"
        ? "Draft"
        : job.status === "CLOSED"
          ? "Closed"
          : expired
            ? "Expired"
            : "Open",
    description: job.description,
    qualifications: job.qualifications ?? "",
  };
}

export function convertSavedJob(row: BackendSavedJob): Job {
  const job = convertJob({
    id: row.jobPostingId,
    title: row.jobTitle,
    description: row.description,
    qualifications: row.qualifications,
    companyName: row.companyName,
    location: row.location,
    employmentType: row.employmentType,
    closingDate: row.closingDate,
    postedDate: row.postedDate,
    status: row.status
  });

  return {
    ...job,
    status:
      row.status === "DRAFT"
        ? "Draft"
        : row.status === "CLOSED"
          ? "Closed"
          : row.open
            ? "Open"
            : "Expired",
  };
}

export function convertApplication(row: BackendApplication): Application {
  return {
    id: row.id,
    jobId: row.jobId,
    name: row.name,
    email: row.email,
    phone: row.phone ?? null,
    location: row.location ?? null,
    headline: row.headline ?? null,
    bio: row.bio ?? null,
    coverLetter: row.coverLetter ?? null,
    stage: fromBackendStage(row.stage),
    date: new Date(row.submittedAt).toLocaleDateString("en-US", {
      month: "short",
      day: "numeric",
      year: "numeric",
    }),
    resume: row.resumeFilename ?? "",
    history: row.history.map((h) => ({
      stage: fromBackendStage(h.stage),
      date: new Date(h.changedAt).toLocaleString("en-US"),
      actor: h.changedByUserId ? `User #${h.changedByUserId}` : "System",
    })),
  };
}

export type SubmittedApplication = {
  applicationId: number;
  applicantId: number;
  jobPostingId: number;
  jobTitle: string;
  companyName: string;
  stage: string;
  submittedAt: string;
  resumeFilename: string | null;
};

export type ApplicationTracking = {
  applicationId: number;
  jobTitle: string;
  companyName: string;
  stage: string;
  stageUpdatedAt: string | null;
  stageHistory: {
    stage: string;
    changedAt: string;
    changedByUserId: number | null;
  }[];
};

export async function loadApplicantApplications(
    actor: Actor
): Promise<BackendApplication[]> {
  const [submitted, tracking] = await Promise.all([
    api<SubmittedApplication[]>(
        `/api/applications?applicantId=${actor.id}`
    ),
    api<ApplicationTracking[]>(
        "/api/applications/tracking",
        {
          headers: {
            "X-Applicant-Id": String(actor.id),
          },
        }
    ),
  ]);

  const trackingById = new Map(
      tracking.map(item => [item.applicationId, item])
  );

  return submitted.map(item => {
    const details = trackingById.get(item.applicationId);

    return {
      id: item.applicationId,
      jobId: item.jobPostingId,
      name: actor.name,
      email: actor.email,
      stage: details?.stage ?? item.stage,
      submittedAt: item.submittedAt,
      resumeFilename: item.resumeFilename,
      history: details?.stageHistory ?? [],
    };
  });
}

/** Read the authenticated recruiter's company candidate pipeline. */
export function loadRecruiterApplications(actor: Actor): Promise<BackendApplication[]> {
  return api<BackendApplication[]>('/api/applications/candidates', {
    headers: { 'X-Recruiter-Id': String(actor.id) },
  });
}
