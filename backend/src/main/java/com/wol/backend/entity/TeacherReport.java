package com.wol.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "teacher_reports")
public class TeacherReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "teacher_id")
    private Teacher teacher;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "schedule_entry_id")
    private ScheduleEntry scheduleEntry;

    private LocalDate date;

    @Column(name = "is_conducted")
    private Boolean conducted = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private TeacherReportStatus status = TeacherReportStatus.NOT_CONDUCTED;

    private Integer actualHours;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @PrePersist
    @PreUpdate
    private void syncStatus() {
        if (status == null) {
            status = Boolean.TRUE.equals(conducted)
                    ? TeacherReportStatus.CONDUCTED
                    : TeacherReportStatus.NOT_CONDUCTED;
        } else {
            conducted = status == TeacherReportStatus.CONDUCTED;
        }
        updatedAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Teacher getTeacher() { return teacher; }
    public void setTeacher(Teacher teacher) { this.teacher = teacher; }
    public ScheduleEntry getScheduleEntry() { return scheduleEntry; }
    public void setScheduleEntry(ScheduleEntry scheduleEntry) { this.scheduleEntry = scheduleEntry; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public Boolean getConducted() { return conducted; }
    public void setConducted(Boolean conducted) {
        this.conducted = conducted;
        this.status = Boolean.TRUE.equals(conducted)
                ? TeacherReportStatus.CONDUCTED
                : TeacherReportStatus.NOT_CONDUCTED;
    }
    public TeacherReportStatus getStatus() { return status; }
    public void setStatus(TeacherReportStatus status) {
        this.status = status;
        this.conducted = status == TeacherReportStatus.CONDUCTED;
    }
    public Integer getActualHours() { return actualHours; }
    public void setActualHours(Integer actualHours) { this.actualHours = actualHours; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
}
