package com.wol.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "public_schedule_settings")
public class PublicScheduleSettings {

    @Id
    private Long id = 1L;

    @Column(nullable = false)
    private String defaultView = "faculty";

    @Column
    private String defaultLevel = "BACHELOR";

    @Column
    private String defaultForm = "Очная";

    @Column
    private String defaultFaculty = "";

    @Column(columnDefinition = "TEXT")
    private String buttonsJson;

    @Column(name = "bot_api_enabled")
    private Boolean botApiEnabled = Boolean.TRUE;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getDefaultView() { return defaultView; }
    public void setDefaultView(String defaultView) { this.defaultView = defaultView; }
    public String getDefaultLevel() { return defaultLevel; }
    public void setDefaultLevel(String defaultLevel) { this.defaultLevel = defaultLevel; }
    public String getDefaultForm() { return defaultForm; }
    public void setDefaultForm(String defaultForm) { this.defaultForm = defaultForm; }
    public String getDefaultFaculty() { return defaultFaculty; }
    public void setDefaultFaculty(String defaultFaculty) { this.defaultFaculty = defaultFaculty; }
    public String getButtonsJson() { return buttonsJson; }
    public void setButtonsJson(String buttonsJson) { this.buttonsJson = buttonsJson; }
    public Boolean getBotApiEnabled() { return botApiEnabled; }
    public void setBotApiEnabled(Boolean botApiEnabled) { this.botApiEnabled = botApiEnabled; }
    public boolean isBotApiEnabled() { return !Boolean.FALSE.equals(botApiEnabled); }
}
