export interface ChartPoint {
  name: string;
  value: number;
}

export interface CurriculumDeficit {
  groupId: string;
  groupName: string;
  subjectId: string;
  subjectName: string;
  plannedHours: number;
  actualHours: number;
  deficit: number;
}

export interface TeacherOverload {
  teacherId: string;
  teacherName: string;
  pairs: number;
  limit: number;
}

export interface DashboardStats {
  groupsCount: number;
  teachersCount: number;
  entriesThisWeek: number;
  teacherWorkload: ChartPoint[];
  lessonTypeDistribution: ChartPoint[];
  dayLoad: ChartPoint[];
  curriculumDeficits: CurriculumDeficit[];
  overloadedTeachers: TeacherOverload[];
}

export interface WorkloadItem {
  teacherId: string;
  teacherName: string;
  department: string;
  totalPairs: number;
  weeklyAverage: number;
  lecturePairs: number;
  practicePairs: number;
  labPairs: number;
}

export interface CurriculumItem {
  id: string;
  subjectId: string;
  subjectName: string;
  totalHours: number;
  lectureHours: number;
  practiceHours: number;
  actualLectureHours: number;
  actualPracticeHours: number;
  actualTotalHours: number;
  deficitHours: number;
}

export interface CurriculumResponse {
  groupId: string;
  groupName: string;
  items: CurriculumItem[];
}

export interface CurriculumPayload {
  groupId: string;
  subjectId: string;
  totalHours: number;
  lectureHours: number;
  practiceHours: number;
}
