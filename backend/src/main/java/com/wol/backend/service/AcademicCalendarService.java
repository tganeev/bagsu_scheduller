package com.wol.backend.service;

import com.wol.backend.dto.calendar.AcademicCalendarDto;
import com.wol.backend.dto.calendar.AcademicCalendarRequest;
import com.wol.backend.dto.calendar.CalendarPeriodDto;
import com.wol.backend.dto.calendar.CalendarPeriodRequest;
import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.CalendarPeriod;
import com.wol.backend.entity.CalendarPeriodType;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.Group;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.AcademicCalendarRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class AcademicCalendarService {

    private final AcademicCalendarRepository academicCalendarRepository;

    public AcademicCalendarService(AcademicCalendarRepository academicCalendarRepository) {
        this.academicCalendarRepository = academicCalendarRepository;
    }

    @Transactional(readOnly = true)
    public List<AcademicCalendarDto> list(String academicYear, Integer course) {
        List<AcademicCalendar> calendars;
        if (academicYear != null && !academicYear.isBlank() && course != null) {
            calendars = academicCalendarRepository.findByAcademicYearAndCourseOrderByDirectionCodeAscSemesterAsc(
                    academicYear.trim(), course);
        } else {
            calendars = academicCalendarRepository.findAllByOrderByAcademicYearDescCourseAscDirectionCodeAscSemesterAsc();
        }
        return calendars.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public AcademicCalendarDto get(UUID id) {
        return toDto(find(id));
    }

    @Transactional
    public AcademicCalendarDto create(AcademicCalendarRequest request) {
        AcademicCalendar calendar = new AcademicCalendar();
        apply(calendar, request);
        return toDto(academicCalendarRepository.save(calendar));
    }

    @Transactional
    public AcademicCalendarDto update(UUID id, AcademicCalendarRequest request) {
        AcademicCalendar calendar = find(id);
        apply(calendar, request);
        return toDto(academicCalendarRepository.save(calendar));
    }

    @Transactional
    public void delete(UUID id) {
        academicCalendarRepository.delete(find(id));
    }

    @Transactional(readOnly = true)
    public Optional<AcademicCalendar> findForGroup(Group group, LocalDate date) {
        if (group == null || date == null) return Optional.empty();
        String academicYear = academicYearFor(date);
        int semester = semesterFor(date);
        String directionCode = directionCode(group);
        if (!directionCode.isBlank()) {
            Optional<AcademicCalendar> exact = academicCalendarRepository
                    .findFirstByAcademicYearAndCourseAndSemesterAndDirectionCode(
                            academicYear, group.getCourse(), semester, directionCode);
            if (exact.isPresent()) return exact;
        }
        return academicCalendarRepository.findFirstByAcademicYearAndCourseAndSemesterOrderByDirectionCodeAsc(
                academicYear, group.getCourse(), semester);
    }

    @Transactional(readOnly = true)
    public Optional<AcademicCalendar> findForGroup(Group group, LocalDate date, int semester) {
        if (group == null || date == null) return Optional.empty();
        String academicYear = academicYearFor(date);
        String directionCode = directionCode(group);
        if (!directionCode.isBlank()) {
            Optional<AcademicCalendar> exact = academicCalendarRepository
                    .findFirstByAcademicYearAndCourseAndSemesterAndDirectionCode(
                            academicYear, group.getCourse(), semester, directionCode);
            if (exact.isPresent()) return exact;
        }
        return academicCalendarRepository.findFirstByAcademicYearAndCourseAndSemesterOrderByDirectionCodeAsc(
                academicYear, group.getCourse(), semester);
    }

    public String blockedReason(AcademicCalendar calendar, LocalDate start, LocalDate end) {
        Set<CalendarPeriodType> types = new LinkedHashSet<>();
        for (CalendarPeriod period : calendar.getPeriods()) {
            if (period.getType() == CalendarPeriodType.THEORY
                    || period.getStartDate() == null || period.getEndDate() == null) continue;
            if (overlaps(period.getStartDate(), period.getEndDate(), start, end)) {
                types.add(period.getType());
            }
        }
        if (types.contains(CalendarPeriodType.SESSION)) return "Сессия";
        if (types.contains(CalendarPeriodType.PRACTICE)) return "Практика";
        if (types.contains(CalendarPeriodType.HOLIDAY)) return "Каникулы";
        if (types.contains(CalendarPeriodType.HOLIDAY_DAY)) return "Праздничный день";
        return "Не учебный период";
    }

    public List<LocalDate> theoryWeekStarts(AcademicCalendar calendar) {
        Set<LocalDate> weeks = new LinkedHashSet<>();
        for (CalendarPeriod period : calendar.getPeriods()) {
            if (period.getType() != CalendarPeriodType.THEORY
                    || period.getStartDate() == null || period.getEndDate() == null) continue;
            for (LocalDate date = period.getStartDate(); !date.isAfter(period.getEndDate()); date = date.plusDays(1)) {
                weeks.add(date.with(DayOfWeek.MONDAY));
            }
        }
        return weeks.stream().sorted().toList();
    }

    public int studyWeeks(AcademicCalendar calendar) {
        return theoryWeekStarts(calendar).size();
    }

    public List<LocalDate> allowedTheoryDates(AcademicCalendar calendar, LocalDate start, LocalDate end) {
        Set<LocalDate> blocked = new HashSet<>();
        for (CalendarPeriod period : calendar.getPeriods()) {
            if (period.getType() == CalendarPeriodType.THEORY
                    || period.getStartDate() == null || period.getEndDate() == null) continue;
            for (LocalDate date = period.getStartDate(); !date.isAfter(period.getEndDate()); date = date.plusDays(1)) {
                blocked.add(date);
            }
        }
        List<LocalDate> dates = new ArrayList<>();
        for (CalendarPeriod period : calendar.getPeriods()) {
            if (period.getType() != CalendarPeriodType.THEORY
                    || period.getStartDate() == null || period.getEndDate() == null) continue;
            LocalDate from = period.getStartDate().isBefore(start) ? start : period.getStartDate();
            LocalDate to = period.getEndDate().isAfter(end) ? end : period.getEndDate();
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                if (date.getDayOfWeek() != DayOfWeek.SUNDAY && !blocked.contains(date)) {
                    dates.add(date);
                }
            }
        }
        return dates.stream().distinct().sorted().toList();
    }

    public int weekNumber(AcademicCalendar calendar, LocalDate date) {
        List<LocalDate> starts = theoryWeekStarts(calendar);
        LocalDate monday = date.with(DayOfWeek.MONDAY);
        int index = starts.indexOf(monday);
        if (index >= 0) return index + 1;
        long between = ChronoUnit.WEEKS.between(
                starts.isEmpty() ? monday : starts.get(0), monday);
        return Math.max(1, (int) between + 1);
    }

    public int allocatedPairs(int totalPairs, int weeks, int weekNumber) {
        if (totalPairs <= 0 || weeks <= 0 || weekNumber <= 0) return 0;
        int current = (int) Math.floor((double) totalPairs * weekNumber / weeks);
        int previous = (int) Math.floor((double) totalPairs * (weekNumber - 1) / weeks);
        return Math.max(0, current - previous);
    }

    public static int semesterFor(LocalDate date) {
        Month month = date.getMonth();
        return (month.getValue() >= Month.SEPTEMBER.getValue() || month == Month.JANUARY) ? 1 : 2;
    }

    public static String academicYearFor(LocalDate date) {
        int year = date.getYear();
        return date.getMonthValue() >= Month.AUGUST.getValue()
                ? year + "/" + (year + 1)
                : (year - 1) + "/" + year;
    }

    public static boolean isTheoryPeriodType(CalendarPeriodType type) {
        return type == CalendarPeriodType.THEORY;
    }

    private AcademicCalendar find(UUID id) {
        return academicCalendarRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Учебный календарь не найден"));
    }

    private void apply(AcademicCalendar calendar, AcademicCalendarRequest request) {
        if (request == null) throw new IllegalArgumentException("Пустой запрос календаря");
        if (request.academicYear() == null || request.academicYear().isBlank()) {
            throw new IllegalArgumentException("Укажите учебный год");
        }
        if (request.course() == null || request.course() < 1 || request.course() > 6) {
            throw new IllegalArgumentException("Укажите корректный курс");
        }
        if (request.semester() == null || (request.semester() != 1 && request.semester() != 2)) {
            throw new IllegalArgumentException("Семестр должен быть 1 или 2");
        }
        if (request.startDate() == null || request.endDate() == null || request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Некорректные даты семестра");
        }
        calendar.setAcademicYear(request.academicYear().trim());
        calendar.setCourse(request.course());
        calendar.setDirectionCode(request.directionCode() == null ? "" : request.directionCode().trim());
        calendar.setSemester(request.semester());
        calendar.setStartDate(request.startDate());
        calendar.setEndDate(request.endDate());

        List<CalendarPeriodRequest> periods = request.periods() == null ? List.of() : request.periods();
        for (CalendarPeriodRequest item : periods) {
            if (item == null || item.type() == null || item.startDate() == null || item.endDate() == null) {
                throw new IllegalArgumentException("Заполните тип и даты всех периодов");
            }
            if (item.endDate().isBefore(item.startDate())) {
                throw new IllegalArgumentException("Дата окончания периода раньше даты начала");
            }
        }
        calendar.clearPeriods();
        for (CalendarPeriodRequest item : periods) {
            CalendarPeriod period = new CalendarPeriod();
            period.setType(item.type());
            period.setStartDate(item.startDate());
            period.setEndDate(item.endDate());
            calendar.addPeriod(period);
        }
    }

    private AcademicCalendarDto toDto(AcademicCalendar calendar) {
        List<CalendarPeriodDto> periods = calendar.getPeriods().stream()
                .sorted(Comparator.comparing(CalendarPeriod::getStartDate))
                .map(period -> new CalendarPeriodDto(
                        period.getId(), period.getType(), period.getStartDate(), period.getEndDate()))
                .toList();
        return new AcademicCalendarDto(
                calendar.getId(),
                calendar.getAcademicYear(),
                calendar.getCourse(),
                calendar.getDirectionCode(),
                calendar.getSemester(),
                calendar.getStartDate(),
                calendar.getEndDate(),
                studyWeeks(calendar),
                periods
        );
    }

    private String directionCode(Group group) {
        CurriculumPlan plan = group.getCurriculumPlan();
        return plan == null || plan.getDirectionCode() == null ? "" : plan.getDirectionCode().trim();
    }

    private boolean overlaps(LocalDate start1, LocalDate end1, LocalDate start2, LocalDate end2) {
        return !start1.isAfter(end2) && !end1.isBefore(start2);
    }
}
