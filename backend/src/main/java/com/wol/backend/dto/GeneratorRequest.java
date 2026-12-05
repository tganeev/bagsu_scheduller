package com.wol.backend.dto;

import java.time.LocalDate;
import java.util.Map;

public class GeneratorRequest {
    private String faculty;
    private LocalDate weekStart;
    private LocalDate endDate;
    private String group;
    private boolean avoidTeacherConflicts = true;
    private boolean avoidRoomConflicts = true;
    private boolean avoidGroupConflicts = true;
    private boolean respectRoomTypes = true;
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
    public LocalDate weekStart() { return weekStart; }
    public LocalDate endDate() { return endDate; }
    public String group() { return group; }
    public boolean avoidTeacherConflicts() { return avoidTeacherConflicts; }
    public boolean avoidRoomConflicts() { return avoidRoomConflicts; }
    public boolean avoidGroupConflicts() { return avoidGroupConflicts; }
    public boolean respectRoomTypes() { return respectRoomTypes; }
    public Map<String, Object> constraints() { return constraints; }

    public String getFaculty() { return faculty; }
    public void setFaculty(String faculty) { this.faculty = faculty; }
    public LocalDate getWeekStart() { return weekStart; }
    public void setWeekStart(LocalDate weekStart) { this.weekStart = weekStart; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }
    public boolean isAvoidTeacherConflicts() { return avoidTeacherConflicts; }
    public void setAvoidTeacherConflicts(boolean avoidTeacherConflicts) { this.avoidTeacherConflicts = avoidTeacherConflicts; }
    public boolean isAvoidRoomConflicts() { return avoidRoomConflicts; }
    public void setAvoidRoomConflicts(boolean avoidRoomConflicts) { this.avoidRoomConflicts = avoidRoomConflicts; }
    public boolean isAvoidGroupConflicts() { return avoidGroupConflicts; }
    public void setAvoidGroupConflicts(boolean avoidGroupConflicts) { this.avoidGroupConflicts = avoidGroupConflicts; }
    public boolean isRespectRoomTypes() { return respectRoomTypes; }
    public void setRespectRoomTypes(boolean respectRoomTypes) { this.respectRoomTypes = respectRoomTypes; }
    public Map<String, Object> getConstraints() { return constraints; }
    public void setConstraints(Map<String, Object> constraints) { this.constraints = constraints; }
}
