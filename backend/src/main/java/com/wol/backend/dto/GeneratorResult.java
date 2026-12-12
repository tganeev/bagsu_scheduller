package com.wol.backend.dto;

import java.util.List;
import java.util.UUID;

public class GeneratorResult {
    private int generatedCount;
    private int conflictsCount;
    private int unplacedCount;
    private List<String> unplaced;
    private String message;
    private List<String> appliedConstraints;
    private List<String> unplacedConstraints;
    private UUID versionId;
    private String versionName;
    private int mergedCount;
    private java.util.Map<String, Integer> unplacedReasons;

    public GeneratorResult() {}

    public GeneratorResult(int generatedCount, int conflictsCount, int unplacedCount,
                           List<String> unplaced, String message) {
        this(generatedCount, conflictsCount, unplacedCount, unplaced, message, List.of(), List.of(), null, null, 0, java.util.Map.of());
    }

    public GeneratorResult(int generatedCount, int conflictsCount, int unplacedCount,
                           List<String> unplaced, String message,
                           List<String> appliedConstraints, List<String> unplacedConstraints) {
        this(generatedCount, conflictsCount, unplacedCount, unplaced, message,
                appliedConstraints, unplacedConstraints, null, null, 0, java.util.Map.of());
    }

    public GeneratorResult(int generatedCount, int conflictsCount, int unplacedCount,
                           List<String> unplaced, String message,
                           List<String> appliedConstraints, List<String> unplacedConstraints,
                           UUID versionId, String versionName) {
        this(generatedCount, conflictsCount, unplacedCount, unplaced, message,
                appliedConstraints, unplacedConstraints, versionId, versionName, 0, java.util.Map.of());
    }

    public GeneratorResult(int generatedCount, int conflictsCount, int unplacedCount,
                           List<String> unplaced, String message,
                           List<String> appliedConstraints, List<String> unplacedConstraints,
                           UUID versionId, String versionName,
                           int mergedCount, java.util.Map<String, Integer> unplacedReasons) {
        this.generatedCount = generatedCount;
        this.conflictsCount = conflictsCount;
        this.unplacedCount = unplacedCount;
        this.unplaced = unplaced;
        this.message = message;
        this.appliedConstraints = appliedConstraints;
        this.unplacedConstraints = unplacedConstraints;
        this.versionId = versionId;
        this.versionName = versionName;
        this.mergedCount = mergedCount;
        this.unplacedReasons = unplacedReasons;
    }

    public int generatedCount() { return generatedCount; }
    public int conflictsCount() { return conflictsCount; }
    public int unplacedCount() { return unplacedCount; }
    public List<String> unplaced() { return unplaced; }
    public String message() { return message; }
    public List<String> appliedConstraints() { return appliedConstraints; }
    public List<String> unplacedConstraints() { return unplacedConstraints; }
    public UUID versionId() { return versionId; }
    public String versionName() { return versionName; }
    public int mergedCount() { return mergedCount; }
    public java.util.Map<String, Integer> unplacedReasons() { return unplacedReasons; }

    public int getGeneratedCount() { return generatedCount; }
    public void setGeneratedCount(int generatedCount) { this.generatedCount = generatedCount; }
    public int getConflictsCount() { return conflictsCount; }
    public void setConflictsCount(int conflictsCount) { this.conflictsCount = conflictsCount; }
    public int getUnplacedCount() { return unplacedCount; }
    public void setUnplacedCount(int unplacedCount) { this.unplacedCount = unplacedCount; }
    public List<String> getUnplaced() { return unplaced; }
    public void setUnplaced(List<String> unplaced) { this.unplaced = unplaced; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public List<String> getAppliedConstraints() { return appliedConstraints; }
    public void setAppliedConstraints(List<String> appliedConstraints) { this.appliedConstraints = appliedConstraints; }
    public List<String> getUnplacedConstraints() { return unplacedConstraints; }
    public void setUnplacedConstraints(List<String> unplacedConstraints) { this.unplacedConstraints = unplacedConstraints; }
    public UUID getVersionId() { return versionId; }
    public void setVersionId(UUID versionId) { this.versionId = versionId; }
    public String getVersionName() { return versionName; }
    public void setVersionName(String versionName) { this.versionName = versionName; }
    public int getMergedCount() { return mergedCount; }
    public void setMergedCount(int mergedCount) { this.mergedCount = mergedCount; }
    public java.util.Map<String, Integer> getUnplacedReasons() { return unplacedReasons; }
    public void setUnplacedReasons(java.util.Map<String, Integer> unplacedReasons) { this.unplacedReasons = unplacedReasons; }
}
