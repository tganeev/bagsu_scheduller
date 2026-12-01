package com.wol.backend.dto;

import java.util.List;
import java.util.UUID;

public record DashboardStatsResponse(
        long groupsCount,
        long teachersCount,
        long entriesThisWeek,
        List<ChartPoint> teacherWorkload,
        List<ChartPoint> lessonTypeDistribution,
        List<ChartPoint> dayLoad,
        List<CurriculumDeficit> curriculumDeficits,
        List<TeacherOverload> overloadedTeachers
) {
    public record ChartPoint(String name, long value) {}

    public record CurriculumDeficit(
            UUID groupId,
            String groupName,
            UUID subjectId,
            String subjectName,
            int plannedHours,
            int actualHours,
            int deficit
    ) {}

    public record TeacherOverload(
            UUID teacherId,
            String teacherName,
            long pairs,
            int limit
    ) {}
}
