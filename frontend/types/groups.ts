export interface GroupProgressPeriod {
  plannedHours: number;
  actualHours: number;
  totalPlanHours: number;
  plannedPercent: number;
  actualPercent: number;
  executionPercent: number;
}

export interface GroupProgressSummary {
  id: string;
  name: string;
  faculty: string;
  course: number;
  studyForm: string | null;
  educationLevel: 'BACHELOR' | 'MASTER' | string | null;
  curriculumPlanId: string | null;
  planCode: string | null;
  planName: string | null;
  planProfile: string | null;
  planEducationForm: string | null;
  planYear: number | null;
  currentSemester: number;
  week: GroupProgressPeriod;
  semester: GroupProgressPeriod;
  year: GroupProgressPeriod;
  total: GroupProgressPeriod;
  canPromote: boolean;
}

export interface GroupPlanItemProgress {
  id: string;
  index: string | null;
  subjectName: string;
  department: string | null;
  semester: number;
  moduleType: string;
  credits: number;
  totalHours: number;
  lectureHours: number;
  practiceHours: number;
  labHours: number;
  selfStudyHours: number;
  controlHours: number;
  assessmentForm: string;
  plannedHours: number;
  actualHours: number;
  plannedPercent: number;
  actualPercent: number;
  executionPercent: number;
}

export interface GroupProgressDetail extends GroupProgressSummary {
  items: GroupPlanItemProgress[];
}

export interface GroupCurriculumHours {
  total: number;
  lecture: number;
  practice: number;
  selfStudy: number;
  control: number;
}

export interface GroupCurriculumRow {
  id: string;
  index: string | null;
  subjectName: string;
  department: string | null;
  semester: number;
  moduleType: string;
  credits: number;
  assessmentForm: string;
  norm: GroupCurriculumHours;
  plan: GroupCurriculumHours;
  fact: GroupCurriculumHours;
  executionPercent: number;
}

export interface GroupCurriculum {
  items: GroupCurriculumRow[];
}

export interface GroupProgressPayload {
  name: string;
  faculty: string;
  course: number;
  studyForm: string;
  educationLevel: 'BACHELOR' | 'MASTER';
  curriculumPlanId: string | null;
}
