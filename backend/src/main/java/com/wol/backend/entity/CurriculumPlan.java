package com.wol.backend.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "curriculum_plans")
public class CurriculumPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String directionCode;
    private String directionName;
    private String profile;
    private String educationForm;
    private String level;
    @Column(name = "admission_year")
    private Integer year;
    private Integer totalCredits;

    @OneToMany(mappedBy = "curriculum", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("semester ASC, itemIndex ASC")
    private List<CurriculumPlanItem> items = new ArrayList<>();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getDirectionCode() { return directionCode; }
    public void setDirectionCode(String directionCode) { this.directionCode = directionCode; }
    public String getDirectionName() { return directionName; }
    public void setDirectionName(String directionName) { this.directionName = directionName; }
    public String getProfile() { return profile; }
    public void setProfile(String profile) { this.profile = profile; }
    public String getEducationForm() { return educationForm; }
    public void setEducationForm(String educationForm) { this.educationForm = educationForm; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year = year; }
    public Integer getTotalCredits() { return totalCredits; }
    public void setTotalCredits(Integer totalCredits) { this.totalCredits = totalCredits; }
    public List<CurriculumPlanItem> getItems() { return items; }
    public void setItems(List<CurriculumPlanItem> items) { this.items = items; }

    public void clearItems() {
        items.clear();
    }

    public void addItem(CurriculumPlanItem item) {
        item.setCurriculum(this);
        items.add(item);
    }
}
