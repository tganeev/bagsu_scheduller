// frontend/lib/api.ts
import type {
  ConflictCheckPayload,
  ConflictResponse,
  Group,
  PublishResponse,
  Room,
  ScheduleEntry,
  ScheduleEntryPayload,
  ScheduleStatus,
  ScheduleVersion,
  Subject,
  Teacher,
  TimeSlot,
  ScheduleGraphResponse,
} from "@/types/schedule";

const API_BASE_URL =
  (process.env.NEXT_PUBLIC_API_BASE || "/api").replace(/\/$/, "");

export class ApiError extends Error {
  status: number;
  conflicts: string[];

  constructor(message: string, status: number, conflicts: string[] = []) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.conflicts = conflicts;
  }
}

export async function fetchApi<T = unknown>(
  endpoint: string,
  options: RequestInit = {}
): Promise<T> {
  const token = typeof window !== "undefined" ? localStorage.getItem("token") : null;

  const headers: HeadersInit = {
    ...(options.body instanceof FormData ? {} : { "Content-Type": "application/json" }),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };

  const response = await fetch(`${API_BASE_URL}${endpoint}`, {
    ...options,
    headers,
  });

  if (!response.ok) {
    const errorData = await response.json().catch(() => ({}));
    throw new ApiError(
      errorData.message || "API request failed",
      response.status,
      errorData.conflicts || []
    );
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  return text ? (JSON.parse(text) as T) : (undefined as T);
}


export function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  try {
    const link = document.createElement("a");
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
  } finally {
    URL.revokeObjectURL(url);
  }
}

export async function fetchApiBlob(
  endpoint: string,
  options: RequestInit = {}
): Promise<Blob> {
  const token = typeof window !== "undefined" ? localStorage.getItem("token") : null;
  const headers: HeadersInit = {
    ...(options.body instanceof FormData ? {} : { "Content-Type": "application/json" }),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };
  const response = await fetch(`${API_BASE_URL}${endpoint}`, { ...options, headers });
  if (!response.ok) {
    const errorData = await response.json().catch(() => ({}));
    throw new ApiError(
      errorData.message || "API request failed",
      response.status,
      errorData.conflicts || []
    );
  }
  return response.blob();
}

export const scheduleApi = {
  getGroups: (params?: { level?: string; form?: string; faculty?: string; levels?: string[]; forms?: string[]; faculties?: string[] }) => {
    const query = new URLSearchParams();
    if (params?.level) query.set("level", params.level);
    if (params?.form) query.set("form", params.form);
    if (params?.faculty) query.set("faculty", params.faculty);
    for (const value of params?.levels ?? []) query.append("levels", value);
    for (const value of params?.forms ?? []) query.append("forms", value);
    for (const value of params?.faculties ?? []) query.append("faculties", value);
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return fetchApi<Group[]>(`/groups${suffix}`);
  },
  getFaculties: (params?: { level?: string; form?: string }) => {
    const query = new URLSearchParams();
    if (params?.level) query.set("level", params.level);
    if (params?.form) query.set("form", params.form);
    const suffix = query.toString() ? `?${query.toString()}` : "";
    return fetchApi<string[]>(`/admin/faculties${suffix}`);
  },

  getPublicScheduleSettings: () => fetchApi<import("@/types/admin").PublicScheduleSettings>("/public/schedule-settings"),
  getTeachers: () => fetchApi<Teacher[]>("/teachers"),
  getSubjects: () => fetchApi<Subject[]>("/subjects"),
  getRooms: () => fetchApi<Room[]>("/rooms"),
  getTimeSlots: () => fetchApi<TimeSlot[]>("/time-slots"),

  getWeek: (groupId: string, weekStart: string, status?: ScheduleStatus, versionId?: string) => {
    const params = new URLSearchParams({ groupId, weekStart });
    if (status) params.set("status", status);
    if (versionId) params.set("versionId", versionId);
    return fetchApi<ScheduleEntry[]>(`/schedule?${params.toString()}`);
  },

  getVersions: () => fetchApi<ScheduleVersion[]>("/schedule/versions"),

  getVersionManagement: () => fetchApi<ScheduleVersion[]>("/admin/schedule/versions"),

  getVersionReport: (versionId: string) =>
    fetchApi<Record<string, unknown>>(`/admin/schedule/versions/${versionId}/report`),

  deleteVersion: (versionId: string) =>
    fetchApi<void>(`/admin/schedule/versions/${versionId}`, { method: "DELETE" }),

  getGraph: (versionId?: string) => {
    const params = new URLSearchParams();
    if (versionId) params.set("versionId", versionId);
    const suffix = params.toString() ? `?${params.toString()}` : "";
    return fetchApi<ScheduleGraphResponse>(`/admin/schedule/graph${suffix}`);
  },

  getJointLectureCandidates: (versionId?: string) => {
    const params = new URLSearchParams();
    if (versionId) params.set("versionId", versionId);
    const suffix = params.toString() ? `?${params.toString()}` : "";
    return fetchApi<import("@/types/schedule").JointLectureCandidate[]>(`/admin/schedule/graph/joint-lectures${suffix}`);
  },

  mergeJointLecture: (entryIds: string[]) =>
    fetchApi<import("@/types/schedule").JointLectureCandidate>("/admin/schedule/joint-lectures/merge", {
      method: "POST",
      body: JSON.stringify({ entryIds }),
    }),

  publishVersion: (versionId: string) =>
    fetchApi<PublishResponse>(`/schedule/versions/${versionId}/publish`, { method: "POST" }),

  create: (payload: ScheduleEntryPayload) =>
    fetchApi<ScheduleEntry>("/schedule", {
      method: "POST",
      body: JSON.stringify(payload),
    }),

  update: (id: string, payload: ScheduleEntryPayload) =>
    fetchApi<ScheduleEntry>(`/schedule/${id}`, {
      method: "PUT",
      body: JSON.stringify(payload),
    }),

  remove: (id: string) =>
    fetchApi<void>(`/schedule/${id}`, { method: "DELETE" }),

  checkConflict: (payload: ConflictCheckPayload) =>
    fetchApi<ConflictResponse>("/schedule/check-conflict", {
      method: "POST",
      body: JSON.stringify(payload),
    }),

  getMasterView: (filters: {
    faculty?: string;
    faculties?: string[];
    course?: number;
    courses?: number[];
    level?: string;
    levels?: string[];
    form?: string;
    forms?: string[];
    weekStart?: string;
    startDate?: string;
    endDate?: string;
    status?: ScheduleStatus;
    versionId?: string;
  }) => {
    const params = new URLSearchParams();
    if (filters.weekStart) params.set("weekStart", filters.weekStart);
    if (filters.startDate) params.set("startDate", filters.startDate);
    if (filters.endDate) params.set("endDate", filters.endDate);
    if (filters.faculty) params.set("faculty", filters.faculty);
    for (const value of filters.faculties ?? []) params.append("faculties", value);
    if (filters.course) params.set("course", String(filters.course));
    for (const value of filters.courses ?? []) params.append("courses", String(value));
    if (filters.level) params.set("level", filters.level);
    for (const value of filters.levels ?? []) params.append("levels", value);
    if (filters.form) params.set("form", filters.form);
    for (const value of filters.forms ?? []) params.append("forms", value);
    if (filters.status) params.set("status", filters.status);
    if (filters.versionId) params.set("versionId", filters.versionId);
    return fetchApi<ScheduleEntry[]>(`/schedule/master-view?${params.toString()}`);
  },

  downloadPdf: (filters: {
    groupId?: string;
    faculty?: string;
    faculties?: string[];
    course?: number;
    courses?: number[];
    level?: string;
    levels?: string[];
    form?: string;
    forms?: string[];
    weekStart?: string;
    startDate?: string;
    endDate?: string;
    versionId?: string;
    status?: ScheduleStatus;
  }) => {
    const params = new URLSearchParams();
    if (filters.groupId) params.set("groupId", filters.groupId);
    if (filters.faculty) params.set("faculty", filters.faculty);
    for (const value of filters.faculties ?? []) params.append("faculties", value);
    if (filters.course) params.set("course", String(filters.course));
    for (const value of filters.courses ?? []) params.append("courses", String(value));
    if (filters.level) params.set("level", filters.level);
    for (const value of filters.levels ?? []) params.append("levels", value);
    if (filters.form) params.set("form", filters.form);
    for (const value of filters.forms ?? []) params.append("forms", value);
    if (filters.weekStart) params.set("weekStart", filters.weekStart);
    if (filters.startDate) params.set("startDate", filters.startDate);
    if (filters.endDate) params.set("endDate", filters.endDate);
    if (filters.versionId) params.set("versionId", filters.versionId);
    if (filters.status) params.set("status", filters.status);
    return fetchApiBlob(`/public/schedule/pdf?${params.toString()}`);
  },

  publish: (weekStart: string, groupId?: string, faculty?: string, course?: number) =>
    fetchApi<PublishResponse>("/schedule/publish", {
      method: "POST",
      body: JSON.stringify({ weekStart, groupId, faculty, course }),
    }),

  bulkDelete: (payload: {
    startDate: string;
    endDate: string;
    faculty?: string;
    groupIds?: string[];
  }) => {
    const params = new URLSearchParams({
      startDate: payload.startDate,
      endDate: payload.endDate,
    });
    if (payload.faculty) params.set("faculty", payload.faculty);
    payload.groupIds?.forEach((groupId) => params.append("groupIds", groupId));
    return fetchApi<{ deleted: number; message: string }>(
      `/schedule/bulk?${params.toString()}`,
      { method: "DELETE" }
    );
  },
};
