package com.wol.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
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

    private Integer actualHours;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Teacher getTeacher() { return teacher; }
    public void setTeacher(Teacher teacher) { this.teacher = teacher; }
    public ScheduleEntry getScheduleEntry() { return scheduleEntry; }
    public void setScheduleEntry(ScheduleEntry scheduleEntry) { this.scheduleEntry = scheduleEntry; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public Boolean getConducted() { return conducted; }
    public void setConducted(Boolean conducted) { this.conducted = conducted; }
    public Integer getActualHours() { return actualHours; }
    public void setActualHours(Integer actualHours) { this.actualHours = actualHours; }
}
