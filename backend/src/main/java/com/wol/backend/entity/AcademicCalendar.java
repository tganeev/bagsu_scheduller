package com.wol.backend.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "academic_calendars")
public class AcademicCalendar {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String academicYear;
    private Integer course;

    @Enumerated(EnumType.STRING)
    private EducationForm educationForm;
    private String directionCode;
    private Integer semester;
    private LocalDate startDate;
    private LocalDate endDate;

    @OneToMany(mappedBy = "calendar", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("startDate ASC")
    private List<CalendarPeriod> periods = new ArrayList<>();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getAcademicYear() { return academicYear; }
    public void setAcademicYear(String academicYear) { this.academicYear = academicYear; }
    public Integer getCourse() { return course; }
    public void setCourse(Integer course) { this.course = course; }
    public EducationForm getEducationForm() { return educationForm; }
    public void setEducationForm(EducationForm educationForm) { this.educationForm = educationForm; }
    public String getDirectionCode() { return directionCode; }
    public void setDirectionCode(String directionCode) { this.directionCode = directionCode; }
    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public List<CalendarPeriod> getPeriods() { return periods; }
    public void setPeriods(List<CalendarPeriod> periods) { this.periods = periods; }

    public void clearPeriods() {
        periods.clear();
    }

    public void addPeriod(CalendarPeriod period) {
        period.setCalendar(this);
        periods.add(period);
    }
}
