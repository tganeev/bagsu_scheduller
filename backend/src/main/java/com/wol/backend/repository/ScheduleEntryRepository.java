package com.wol.backend.repository;

import com.wol.backend.entity.LessonType;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScheduleEntryRepository extends JpaRepository<ScheduleEntry, UUID> {

    List<ScheduleEntry> findByGroupId(UUID groupId);

    @Query("SELECT e FROM ScheduleEntry e LEFT JOIN FETCH e.timeSlot LEFT JOIN FETCH e.subject " +
            "WHERE e.group.id = :groupId AND e.status = com.wol.backend.entity.ScheduleStatus.PUBLISHED")
    List<ScheduleEntry> findPublishedByGroupId(@Param("groupId") UUID groupId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ScheduleEntry e WHERE e.group.id = :groupId")
    void deleteByGroupId(@Param("groupId") UUID groupId);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.teacher.id = :teacherId")
    List<UUID> findIdsByTeacherId(@Param("teacherId") UUID teacherId);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.room.id = :roomId")
    List<UUID> findIdsByRoomId(@Param("roomId") UUID roomId);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.timeSlot.id = :timeSlotId")
    List<UUID> findIdsByTimeSlotId(@Param("timeSlotId") UUID timeSlotId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ScheduleEntry e WHERE e.teacher.id = :teacherId")
    void deleteByTeacherId(@Param("teacherId") UUID teacherId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ScheduleEntry e WHERE e.room.id = :roomId")
    void deleteByRoomId(@Param("roomId") UUID roomId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ScheduleEntry e WHERE e.timeSlot.id = :timeSlotId")
    void deleteByTimeSlotId(@Param("timeSlotId") UUID timeSlotId);

    List<ScheduleEntry> findByDateAndGroupIdOrderByTimeSlotPairNumberAsc(LocalDate date, UUID groupId);

    List<ScheduleEntry> findByDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(
            LocalDate start, LocalDate end, UUID groupId);

    List<ScheduleEntry> findByVersionIdAndDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(
            UUID versionId, LocalDate start, LocalDate end, UUID groupId);

    List<ScheduleEntry> findByVersionIdAndDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
            UUID versionId, LocalDate start, LocalDate end, UUID groupId, ScheduleStatus status);

    List<ScheduleEntry> findByVersionIdAndDateBetweenOrderByDateAscTimeSlotPairNumberAsc(
            UUID versionId, LocalDate start, LocalDate end);

    List<ScheduleEntry> findByVersionId(UUID versionId);

    long countByVersionId(UUID versionId);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.version.id = :versionId")
    List<UUID> findIdsByVersionId(@Param("versionId") UUID versionId);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ScheduleEntry e WHERE e.version.id = :versionId")
    int deleteByVersionId(@Param("versionId") UUID versionId);

    @Query("SELECT e FROM ScheduleEntry e " +
            "LEFT JOIN FETCH e.timeSlot " +
            "LEFT JOIN FETCH e.group " +
            "LEFT JOIN FETCH e.subject " +
            "LEFT JOIN FETCH e.teacher " +
            "LEFT JOIN FETCH e.room " +
            "WHERE e.version.id = :versionId " +
            "ORDER BY e.date ASC, e.timeSlot.pairNumber ASC, e.group.name ASC")
    List<ScheduleEntry> findGraphByVersionId(@Param("versionId") UUID versionId);

    List<ScheduleEntry> findByDateBetweenAndTeacherIdOrderByDateAscTimeSlotPairNumberAsc(
            LocalDate start, LocalDate end, UUID teacherId);

    List<ScheduleEntry> findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
            LocalDate start, LocalDate end, UUID groupId, ScheduleStatus status);

    List<ScheduleEntry> findByDateAndTimeSlotId(LocalDate date, UUID timeSlotId);

    List<ScheduleEntry> findByDateBetween(LocalDate start, LocalDate end);

    List<ScheduleEntry> findByDateBetweenOrderByDateAscTimeSlotPairNumberAsc(LocalDate start, LocalDate end);

    List<ScheduleEntry> findByGroupIdAndSubjectId(UUID groupId, UUID subjectId);

    Optional<ScheduleEntry> findFirstByGroupIdAndSubjectIdAndDateAndTimeSlotId(
            UUID groupId, UUID subjectId, LocalDate date, UUID timeSlotId);

    List<ScheduleEntry> findByGroupIdAndDateBetweenOrderByDateAscTimeSlotPairNumberAsc(
            UUID groupId, LocalDate start, LocalDate end);

    List<ScheduleEntry> findByGroupIdAndTimeSlotPairNumberAndDateBetweenOrderByDateAsc(
            UUID groupId, Integer pairNumber, LocalDate start, LocalDate end);

    boolean existsByDateBetweenAndGroupId(LocalDate start, LocalDate end, UUID groupId);

    @Query("SELECT e FROM ScheduleEntry e " +
            "JOIN FETCH e.timeSlot JOIN FETCH e.group JOIN FETCH e.subject " +
            "JOIN FETCH e.teacher JOIN FETCH e.room " +
            "WHERE e.date BETWEEN :start AND :end AND e.group.id IN :groupIds " +
            "AND (:status IS NULL OR e.status = :status) " +
            "AND (:versionId IS NULL OR e.version.id = :versionId) " +
            "ORDER BY e.date ASC, e.timeSlot.pairNumber ASC")
    List<ScheduleEntry> findMasterView(@Param("groupIds") List<UUID> groupIds,
                                       @Param("start") LocalDate start,
                                       @Param("end") LocalDate end,
                                       @Param("status") ScheduleStatus status,
                                       @Param("versionId") UUID versionId);

    @Query("SELECT e FROM ScheduleEntry e " +
            "JOIN FETCH e.timeSlot JOIN FETCH e.group JOIN FETCH e.subject " +
            "JOIN FETCH e.teacher JOIN FETCH e.room " +
            "WHERE e.date BETWEEN :start AND :end AND e.group.faculty = :faculty " +
            "AND (:status IS NULL OR e.status = :status) " +
            "ORDER BY e.date ASC, e.timeSlot.pairNumber ASC")
    List<ScheduleEntry> findMasterViewByFaculty(@Param("faculty") String faculty,
                                                @Param("start") LocalDate start,
                                                @Param("end") LocalDate end,
                                                @Param("status") ScheduleStatus status);

    @Query("SELECT e FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end AND e.status = :status " +
            "AND (:groupIds IS NULL OR e.group.id IN :groupIds)")
    List<ScheduleEntry> findForPublish(@Param("start") LocalDate start,
                                       @Param("end") LocalDate end,
                                       @Param("status") ScheduleStatus status,
                                       @Param("groupIds") List<UUID> groupIds);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end " +
            "AND (:faculty IS NULL OR e.group.faculty = :faculty)")
    List<UUID> findIdsByDateRangeAndFaculty(@Param("start") LocalDate start,
                                            @Param("end") LocalDate end,
                                            @Param("faculty") String faculty);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end " +
            "AND (:faculty IS NULL OR e.group.faculty = :faculty) AND e.group.id IN :groupIds")
    List<UUID> findIdsByDateRangeFacultyAndGroups(@Param("start") LocalDate start,
                                                  @Param("end") LocalDate end,
                                                  @Param("faculty") String faculty,
                                                  @Param("groupIds") List<UUID> groupIds);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end AND e.status = :status " +
            "AND (:faculty IS NULL OR e.group.faculty = :faculty)")
    List<UUID> findIdsByDateRangeStatusAndFaculty(@Param("start") LocalDate start,
                                                  @Param("end") LocalDate end,
                                                  @Param("status") ScheduleStatus status,
                                                  @Param("faculty") String faculty);

    @Query("SELECT e.id FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end AND e.status = :status " +
            "AND e.group.id IN :groupIds")
    List<UUID> findIdsByDateRangeStatusAndGroups(@Param("start") LocalDate start,
                                                 @Param("end") LocalDate end,
                                                 @Param("status") ScheduleStatus status,
                                                 @Param("groupIds") List<UUID> groupIds);

    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE ScheduleEntry e SET e.status = :status WHERE e.version.id = :versionId")
    int updateStatusByVersionId(@Param("versionId") UUID versionId, @Param("status") ScheduleStatus status);

    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE ScheduleEntry e SET e.status = com.wol.backend.entity.ScheduleStatus.DRAFT WHERE e.version.id <> :versionId")
    int markOtherVersionsDraft(@Param("versionId") UUID versionId);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end AND e.status = :status " +
            "AND (:faculty IS NULL OR e.group.faculty = :faculty)")
    void deleteByDateRangeStatusAndFaculty(@Param("start") LocalDate start,
                                           @Param("end") LocalDate end,
                                           @Param("status") ScheduleStatus status,
                                           @Param("faculty") String faculty);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end AND e.status = :status " +
            "AND e.group.id IN :groupIds")
    void deleteByDateRangeStatusAndGroupIds(@Param("start") LocalDate start,
                                            @Param("end") LocalDate end,
                                            @Param("status") ScheduleStatus status,
                                            @Param("groupIds") List<UUID> groupIds);

    boolean existsByDateBetweenAndLessonType(LocalDate start, LocalDate end, LessonType lessonType);

    boolean existsByDateAndTimeSlotIdAndGroupIdAndSubjectIdAndTeacherId(LocalDate date, UUID timeSlotId, UUID groupId, UUID subjectId, UUID teacherId);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end " +
            "AND (:faculty IS NULL OR e.group.faculty = :faculty)")
    int deleteBulkByFacultyOrAll(@Param("start") LocalDate start,
                                 @Param("end") LocalDate end,
                                 @Param("faculty") String faculty);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM ScheduleEntry e WHERE e.date BETWEEN :start AND :end " +
            "AND (:faculty IS NULL OR e.group.faculty = :faculty) " +
            "AND e.group.id IN :groupIds")
    int deleteBulkByGroups(@Param("start") LocalDate start,
                           @Param("end") LocalDate end,
                           @Param("faculty") String faculty,
                           @Param("groupIds") List<UUID> groupIds);
}
