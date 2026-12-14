package com.wol.backend.dto;

import java.time.LocalDate;
import java.util.Map;

public class GeneratorRequest {
    private String faculty;
    private java.util.List<String> faculties;
    private String studyForm;
    private java.util.List<String> studyForms;
    private String level;
    private java.util.List<String> levels;
    private Integer course;
    private java.util.List<Integer> courses;
    private LocalDate weekStart;
    private LocalDate startDate;
    private LocalDate endDate;
    private String group;
    private java.util.List<java.util.UUID> groupIds;
    private java.util.List<java.util.UUID> roomIds;
    private java.util.List<GroupRoomBinding> groupRoomBindings;
    private java.util.Map<String, java.util.List<Integer>> allowedPairsByStudyForm;
    private boolean avoidTeacherConflicts = true;
    private boolean avoidRoomConflicts = true;
    private boolean avoidGroupConflicts = true;
    private boolean respectRoomTypes = true;
    private boolean respectTeacherNorm = true;
    private boolean groupLecturesIntoStreams = true;
    private Integer maxPairsPerDayPerGroup = 5;
    private Map<String, Object> constraints;

    public GeneratorRequest() {}

    public GeneratorRequest(String faculty, LocalDate weekStart, boolean avoidTeacherConflicts,
                            boolean avoidRoomConflicts, boolean avoidGroupConflicts, boolean respectRoomTypes) {
        this.faculty = faculty;
        this.weekStart = weekStart;
        this.avoidTeacherConflicts = avoidTeacherConflicts;
        this.avoidRoomConflicts = avoidRoomConflicts;
        this.avoidGroupConflicts = avoidGroupConflicts;
        this.respectRoomTypes = respectRoomTypes;
    }

    public String faculty() { return faculty; }
    public java.util.List<String> faculties() { return faculties; }
    public String studyForm() { return studyForm; }
    public java.util.List<String> studyForms() { return studyForms; }
    public String level() { return level; }
    public java.util.List<String> levels() { return levels; }
    public Integer course() { return course; }
    public java.util.List<Integer> courses() { return courses; }
    public LocalDate weekStart() { return weekStart; }
    public LocalDate startDate() { return startDate; }
    public LocalDate endDate() { return endDate; }
    public String group() { return group; }
    public java.util.List<java.util.UUID> groupIds() { return groupIds; }
    public java.util.List<java.util.UUID> roomIds() { return roomIds; }
    public java.util.List<GroupRoomBinding> groupRoomBindings() { return groupRoomBindings; }
    public java.util.Map<String, java.util.List<Integer>> allowedPairsByStudyForm() { return allowedPairsByStudyForm; }
    public boolean avoidTeacherConflicts() { return avoidTeacherConflicts; }
    public boolean avoidRoomConflicts() { return avoidRoomConflicts; }
    public boolean avoidGroupConflicts() { return avoidGroupConflicts; }
    public boolean respectRoomTypes() { return respectRoomTypes; }
    public boolean respectTeacherNorm() { return respectTeacherNorm; }
    public boolean groupLecturesIntoStreams() { return groupLecturesIntoStreams; }
    public Integer maxPairsPerDayPerGroup() { return maxPairsPerDayPerGroup; }
    public Map<String, Object> constraints() { return constraints; }

    public String getFaculty() { return faculty; }
    public void setFaculty(String faculty) { this.faculty = faculty; }
    public java.util.List<String> getFaculties() { return faculties; }
    public void setFaculties(java.util.List<String> faculties) { this.faculties = faculties; }
    public String getStudyForm() { return studyForm; }
    public void setStudyForm(String studyForm) { this.studyForm = studyForm; }
    public java.util.List<String> getStudyForms() { return studyForms; }
    public void setStudyForms(java.util.List<String> studyForms) { this.studyForms = studyForms; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public java.util.List<String> getLevels() { return levels; }
    public void setLevels(java.util.List<String> levels) { this.levels = levels; }
    public Integer getCourse() { return course; }
    public void setCourse(Integer course) { this.course = course; }
    public java.util.List<Integer> getCourses() { return courses; }
    public void setCourses(java.util.List<Integer> courses) { this.courses = courses; }
    public LocalDate getWeekStart() { return weekStart; }
    public void setWeekStart(LocalDate weekStart) { this.weekStart = weekStart; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }
    public java.util.List<java.util.UUID> getGroupIds() { return groupIds; }
    public void setGroupIds(java.util.List<java.util.UUID> groupIds) { this.groupIds = groupIds; }
    public java.util.List<java.util.UUID> getRoomIds() { return roomIds; }
    public void setRoomIds(java.util.List<java.util.UUID> roomIds) { this.roomIds = roomIds; }
    public java.util.List<GroupRoomBinding> getGroupRoomBindings() { return groupRoomBindings; }
    public void setGroupRoomBindings(java.util.List<GroupRoomBinding> groupRoomBindings) { this.groupRoomBindings = groupRoomBindings; }
    public java.util.Map<String, java.util.List<Integer>> getAllowedPairsByStudyForm() { return allowedPairsByStudyForm; }
    public void setAllowedPairsByStudyForm(java.util.Map<String, java.util.List<Integer>> allowedPairsByStudyForm) { this.allowedPairsByStudyForm = allowedPairsByStudyForm; }
    public boolean isAvoidTeacherConflicts() { return avoidTeacherConflicts; }
    public void setAvoidTeacherConflicts(boolean avoidTeacherConflicts) { this.avoidTeacherConflicts = avoidTeacherConflicts; }
    public boolean isAvoidRoomConflicts() { return avoidRoomConflicts; }
    public void setAvoidRoomConflicts(boolean avoidRoomConflicts) { this.avoidRoomConflicts = avoidRoomConflicts; }
    public boolean isAvoidGroupConflicts() { return avoidGroupConflicts; }
    public void setAvoidGroupConflicts(boolean avoidGroupConflicts) { this.avoidGroupConflicts = avoidGroupConflicts; }
    public boolean isRespectRoomTypes() { return respectRoomTypes; }
    public void setRespectRoomTypes(boolean respectRoomTypes) { this.respectRoomTypes = respectRoomTypes; }
    public boolean isRespectTeacherNorm() { return respectTeacherNorm; }
    public void setRespectTeacherNorm(boolean respectTeacherNorm) { this.respectTeacherNorm = respectTeacherNorm; }
    public boolean isGroupLecturesIntoStreams() { return groupLecturesIntoStreams; }
    public void setGroupLecturesIntoStreams(boolean groupLecturesIntoStreams) { this.groupLecturesIntoStreams = groupLecturesIntoStreams; }
    public Integer getMaxPairsPerDayPerGroup() { return maxPairsPerDayPerGroup; }
    public void setMaxPairsPerDayPerGroup(Integer maxPairsPerDayPerGroup) { this.maxPairsPerDayPerGroup = maxPairsPerDayPerGroup; }
    public Map<String, Object> getConstraints() { return constraints; }
    public void setConstraints(Map<String, Object> constraints) { this.constraints = constraints; }

    public static class GroupRoomBinding {
        private java.util.List<java.util.UUID> groupIds;
        private java.util.List<java.util.UUID> roomIds;

        public GroupRoomBinding() {}

        public GroupRoomBinding(java.util.List<java.util.UUID> groupIds, java.util.List<java.util.UUID> roomIds) {
            this.groupIds = groupIds;
            this.roomIds = roomIds;
        }

        public java.util.List<java.util.UUID> getGroupIds() { return groupIds; }
        public void setGroupIds(java.util.List<java.util.UUID> groupIds) { this.groupIds = groupIds; }
        public java.util.List<java.util.UUID> getRoomIds() { return roomIds; }
        public void setRoomIds(java.util.List<java.util.UUID> roomIds) { this.roomIds = roomIds; }
    }
}
