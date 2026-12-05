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
  Subject,
  Teacher,
  TimeSlot,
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
    "Content-Type": "application/json",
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

export const scheduleApi = {
  getGroups: () => fetchApi<Group[]>("/groups"),
  getTeachers: () => fetchApi<Teacher[]>("/teachers"),
  getSubjects: () => fetchApi<Subject[]>("/subjects"),
  getRooms: () => fetchApi<Room[]>("/rooms"),
  getTimeSlots: () => fetchApi<TimeSlot[]>("/time-slots"),

  getWeek: (groupId: string, weekStart: string, status?: ScheduleStatus) => {
    const params = new URLSearchParams({ groupId, weekStart });
    if (status) params.set("status", status);
    return fetchApi<ScheduleEntry[]>(`/schedule?${params.toString()}`);
  },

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

  getMasterView: (faculty: string, weekStart: string) => {
    const params = new URLSearchParams({ faculty, weekStart });
    return fetchApi<ScheduleEntry[]>(`/schedule/master-view?${params.toString()}`);
  },

  publish: (weekStart: string, groupId?: string, faculty?: string) =>
    fetchApi<PublishResponse>("/schedule/publish", {
      method: "POST",
      body: JSON.stringify({ weekStart, groupId, faculty }),
    }),
};
