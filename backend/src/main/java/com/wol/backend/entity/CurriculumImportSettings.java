package com.wol.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "curriculum_import_settings")
public class CurriculumImportSettings {

    @Id
    private Long id = 1L;

    @Column(nullable = false)
    private String titleSheetName = "Титул";

    @Column(nullable = false)
    private String planSheetName = "План";

    @Column(length = 2000)
    private String ignoredSheets = "";

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitleSheetName() { return titleSheetName; }
    public void setTitleSheetName(String titleSheetName) { this.titleSheetName = titleSheetName; }
    public String getPlanSheetName() { return planSheetName; }
    public void setPlanSheetName(String planSheetName) { this.planSheetName = planSheetName; }
    public String getIgnoredSheets() { return ignoredSheets; }
    public void setIgnoredSheets(String ignoredSheets) { this.ignoredSheets = ignoredSheets; }
}
