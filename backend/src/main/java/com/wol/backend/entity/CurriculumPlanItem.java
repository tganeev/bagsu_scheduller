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

import java.util.UUID;

@Entity
@Table(name = "curriculum_plan_items")
public class CurriculumPlanItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "curriculum_id", nullable = false)
    private CurriculumPlan curriculum;

    @Column(name = "item_index")
    private String itemIndex;

    private String subjectName;
    private String department;
    private Integer semester;
    private String moduleType;
    private Integer credits;
    private Integer totalHours;
    private Integer lectureHours;
    private Integer practiceHours;
    private Integer labHours;
    private Integer selfStudyHours;
    private Integer controlHours;
    private String assessmentForm;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public CurriculumPlan getCurriculum() { return curriculum; }
    public void setCurriculum(CurriculumPlan curriculum) { this.curriculum = curriculum; }
    public String getItemIndex() { return itemIndex; }
    public void setItemIndex(String itemIndex) { this.itemIndex = itemIndex; }
    public String getSubjectName() { return subjectName; }
    public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }
    public String getModuleType() { return moduleType; }
    public void setModuleType(String moduleType) { this.moduleType = moduleType; }
    public Integer getCredits() { return credits; }
    public void setCredits(Integer credits) { this.credits = credits; }
    public Integer getTotalHours() { return totalHours; }
    public void setTotalHours(Integer totalHours) { this.totalHours = totalHours; }
    public Integer getLectureHours() { return lectureHours; }
    public void setLectureHours(Integer lectureHours) { this.lectureHours = lectureHours; }
    public Integer getPracticeHours() { return practiceHours; }
    public void setPracticeHours(Integer practiceHours) { this.practiceHours = practiceHours; }
    public Integer getLabHours() { return labHours; }
    public void setLabHours(Integer labHours) { this.labHours = labHours; }
    public Integer getSelfStudyHours() { return selfStudyHours; }
    public void setSelfStudyHours(Integer selfStudyHours) { this.selfStudyHours = selfStudyHours; }
    public Integer getControlHours() { return controlHours; }
    public void setControlHours(Integer controlHours) { this.controlHours = controlHours; }
    public String getAssessmentForm() { return assessmentForm; }
    public void setAssessmentForm(String assessmentForm) { this.assessmentForm = assessmentForm; }
}
