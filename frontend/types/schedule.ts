export type LessonType = "LECTURE" | "PRACTICE" | "LAB";

export type ScheduleStatus = "DRAFT" | "PUBLISHED";

export interface Teacher {
  id: string;
  lastName: string;
  firstName: string;
  middleName?: string | null;
  department: string;
  maxPairsPerWeek?: number | null;
}

export interface Group {
  id: string;
  name: string;
  faculty: string;
  course: number;
  studyForm?: string | null;
  educationLevel?: 'BACHELOR' | 'MASTER' | string | null;
}

export interface Subject {
  id: string;
  name: string;
}

export interface Room {
  id: string;
  number: string;
  building?: string | null;
  capacity?: number | null;
}

export interface TimeSlot {
  id: string;
  pairNumber: number;
  startTime: string;
  endTime: string;
}

export interface ScheduleEntry {
  id: string;
  date: string;
  timeSlot: TimeSlot;
  group: Group;
  subject: Subject;
  teacher: Teacher;
  room: Room;
  lessonType: LessonType;
  status: ScheduleStatus;
  versionId?: string | null;
}

export interface ScheduleVersion {
  id: string;
  versionNumber?: number | null;
  name: string;
  createdAt: string;
  status: ScheduleStatus;
  isActive: boolean;
  periodStart?: string | null;
  periodEnd?: string | null;
  entriesCount?: number;
  hasReport?: boolean;
}

export interface ScheduleEntryPayload {
  date: string;
  timeSlotId: string;
  groupId: string;
  subjectId: string;
  teacherId: string;
  roomId: string;
  lessonType: LessonType;
  status?: ScheduleStatus;
  versionId?: string | null;
}

export interface ConflictCheckPayload {
  date: string;
  timeSlotId: string;
  teacherId?: string;
  roomId?: string;
  excludeId?: string;
}

export interface ConflictResponse {
  conflict: boolean;
  conflicts: string[];
  message: string;
}

export interface PublishResponse {
  published: number;
  message: string;
}

export const LESSON_TYPE_LABEL: Record<LessonType, string> = {
  LECTURE: "ЛК",
  PRACTICE: "ПЗ",
  LAB: "ЛБ",
};


export interface ScheduleGraphNode {
  id: string;
  label: string;
  status: "CONFLICT" | "CONDUCTED" | "PUBLISHED" | "DRAFT";
  groupId: string | null;
  teacherId: string | null;
  groupName: string;
  subjectName: string;
  teacherName: string;
  roomName: string;
  date: string;
  pairNumber: number | null;
  time: string;
  lessonType: LessonType | null;
  conducted: boolean;
  conflicts: string[];
}

export interface ScheduleGraphEdge {
  id: string;
  from: string;
  to: string;
  type: "HARD" | "SOFT";
  label: string;
}

export interface ScheduleGraphConflictHub {
  id: string;
  label: string;
  resourceLabels: string[];
  entryIds: string[];
}

export interface ScheduleGraphResponse {
  versionId: string | null;
  versionName: string | null;
  versionStatus: ScheduleStatus | null;
  nodes: ScheduleGraphNode[];
  edges: ScheduleGraphEdge[];
  conflictHubs?: ScheduleGraphConflictHub[];
}

export interface JointLectureCandidate {
  key: string;
  label: string;
  subjectName: string;
  teacherName: string;
  roomName: string;
  date: string;
  pairNumber: number | null;
  time: string;
  entryIds: string[];
  groupNames: string[];
}
