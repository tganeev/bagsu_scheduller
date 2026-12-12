export type EducationForm = "FULL_TIME" | "PART_TIME" | "EVENING";

export type CalendarPeriodType =
  | "THEORY"
  | "SESSION"
  | "PRACTICE"
  | "HOLIDAY"
  | "HOLIDAY_DAY";

export interface DirectionOption {
  code: string;
  name: string;
}

export interface CalendarPeriod {
  id: string;
  type: CalendarPeriodType;
  startDate: string;
  endDate: string;
}

export interface AcademicCalendar {
  id: string;
  academicYear: string;
  course: number;
  educationForm: EducationForm;
  directionCode: string;
  semester: number;
  startDate: string;
  endDate: string;
  studyWeeks: number;
  periods: CalendarPeriod[];
}

export interface CalendarPeriodPayload {
  type: CalendarPeriodType;
  startDate: string;
  endDate: string;
}

export interface AcademicCalendarPayload {
  academicYear: string;
  course: number;
  educationForm: EducationForm;
  directionCode: string;
  semester: number;
  startDate: string;
  endDate: string;
  periods: CalendarPeriodPayload[];
}

export interface CalendarInfo {
  allowed: boolean;
  message: string;
  studyWeeks: number | null;
  teacherNorm: number;
  taskCount: number;
  teacherCount: number;
  roomCount: number;
  calendars: Array<{
    directionCode: string;
    course: number;
    semester: number;
    educationForm: EducationForm;
    studyWeeks: number;
    theoryStart: string | null;
    theoryEnd: string | null;
    hasTheoryInPeriod: boolean;
    blockedReason: string | null;
  }>;
}
