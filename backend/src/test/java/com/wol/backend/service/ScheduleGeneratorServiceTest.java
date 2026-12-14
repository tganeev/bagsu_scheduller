package com.wol.backend.service;

import com.wol.backend.entity.CurriculumEntry;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.CurriculumPlanItem;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.Room;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.GroupRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class ScheduleGeneratorServiceTest {

    @Autowired
    private ScheduleGeneratorService service;
    @Autowired
    private GroupRepository groupRepository;
    @Autowired
    private CurriculumPlanRepository planRepository;

    @Test
    void usesAbsolutePlanSemesterWhenCalendarSemesterIsRelative() {
        CurriculumPlan plan = plan();
        plan.addItem(item("Дисциплина первого семестра", 1, 72));
        plan.addItem(item("Дисциплина третьего семестра", 3, 72));
        planRepository.save(plan);

        Group group = group("СГТ-21-8", 2, plan);

        List<CurriculumEntry> curricula = service.buildCurricula(List.of(group), 1);

        assertThat(curricula)
                .extracting(entry -> entry.getSubject().getName())
                .containsExactly("Дисциплина третьего семестра");
    }

    @Test
    void intersectsAllowedRoomsForMergedGroups() {
        Group first = group("СГТ-21-6", 2, null);
        Group second = group("СГТ-21-5", 2, null);
        Room firstRoom = room("101");
        Room sharedRoom = room("102");
        Room secondRoom = room("103");

        Map<UUID, Set<UUID>> allowed = Map.of(
                first.getId(), Set.of(firstRoom.getId(), sharedRoom.getId()),
                second.getId(), Set.of(sharedRoom.getId(), secondRoom.getId())
        );

        List<Room> result = ScheduleGeneratorService.allowedRoomsForGroups(
                List.of(first, second), List.of(firstRoom, sharedRoom, secondRoom), allowed);

        assertThat(result).extracting(Room::getNumber).containsExactly("102");
    }

    @Test
    void returnsAllRoomsWhenGroupHasNoRoomRestriction() {
        Group group = group("СГТ-21-4", 2, null);
        Room firstRoom = room("101");
        Room secondRoom = room("102");

        List<Room> result = ScheduleGeneratorService.allowedRoomsForGroups(
                List.of(group), List.of(firstRoom, secondRoom), Map.of());

        assertThat(result).containsExactly(firstRoom, secondRoom);
    }

    @Test
    void intersectsAllowedPairsForMergedGroupsByStudyForm() {
        Group fullTime = group("СГТ-21-3", 2, null);
        fullTime.setStudyForm("Очная");
        Group partTime = group("СГТ-21-2", 2, null);
        partTime.setStudyForm("Заочная");
        TimeSlot first = timeSlot(1);
        TimeSlot second = timeSlot(2);
        TimeSlot third = timeSlot(3);
        TimeSlot fourth = timeSlot(4);

        Map<String, Set<Integer>> allowed = Map.of(
                "очная", Set.of(1, 2),
                "заочная", Set.of(2, 3)
        );

        List<TimeSlot> result = ScheduleGeneratorService.allowedSlotsForGroups(
                List.of(fullTime, partTime), List.of(first, second, third, fourth), allowed);

        assertThat(result).extracting(TimeSlot::getPairNumber).containsExactly(2);
    }

    @Test
    void keepsPairRestrictionWhenOnlyOneMergedGroupIsRestricted() {
        Group restricted = group("СГТ-21-1", 2, null);
        restricted.setStudyForm("Очная");
        Group unrestricted = group("СГТ-21-0", 2, null);
        unrestricted.setStudyForm("Заочная");
        TimeSlot first = timeSlot(1);
        TimeSlot second = timeSlot(2);

        List<TimeSlot> result = ScheduleGeneratorService.allowedSlotsForGroups(
                List.of(restricted, unrestricted), List.of(first, second), Map.of("очная", Set.of(2)));

        assertThat(result).extracting(TimeSlot::getPairNumber).containsExactly(2);
    }

    @Test
    void mapsCalendarSemesterToPlanSemesterByCourse() {
        Group secondCourse = group("СГТ-21-7", 2, null);
        Group fourthCourse = group("СГТ-41-7", 4, null);

        assertThat(ScheduleGeneratorService.planSemesterFor(secondCourse, 1)).isEqualTo(3);
        assertThat(ScheduleGeneratorService.planSemesterFor(secondCourse, 2)).isEqualTo(4);
        assertThat(ScheduleGeneratorService.planSemesterFor(fourthCourse, 1)).isEqualTo(7);
    }

    private Group group(String name, int course, CurriculumPlan plan) {
        Group group = new Group();
        group.setName(name);
        group.setFaculty("Факультет генерации");
        group.setCourse(course);
        group.setStudyForm("Очная");
        group.setEducationLevel("BACHELOR");
        group.setCurriculumPlan(plan);
        return groupRepository.save(group);
    }

    private TimeSlot timeSlot(int pairNumber) {
        TimeSlot slot = new TimeSlot();
        slot.setId(UUID.randomUUID());
        slot.setPairNumber(pairNumber);
        slot.setStartTime(java.time.LocalTime.of(8 + pairNumber, 30));
        slot.setEndTime(java.time.LocalTime.of(9 + pairNumber, 50));
        return slot;
    }

    private Room room(String number) {
        Room room = new Room();
        room.setId(UUID.randomUUID());
        room.setNumber(number);
        room.setBuilding("Главный корпус");
        room.setCapacity(30);
        return room;
    }

    private CurriculumPlan plan() {
        CurriculumPlan plan = new CurriculumPlan();
        plan.setDirectionCode("00.00.00");
        plan.setDirectionName("Направление генерации");
        plan.setEducationForm("Очная");
        plan.setYear(2026);
        return plan;
    }

    private CurriculumPlanItem item(String subject, int semester, int hours) {
        CurriculumPlanItem item = new CurriculumPlanItem();
        item.setItemIndex("Т." + semester);
        item.setSubjectName(subject);
        item.setSemester(semester);
        item.setTotalHours(hours);
        item.setLectureHours(hours);
        item.setPracticeHours(0);
        item.setLabHours(0);
        item.setSelfStudyHours(0);
        item.setControlHours(0);
        return item;
    }
}
