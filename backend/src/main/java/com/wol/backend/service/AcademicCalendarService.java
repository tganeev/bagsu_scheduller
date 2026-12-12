package com.wol.backend.service;

import com.wol.backend.dto.calendar.AcademicCalendarDto;
import com.wol.backend.dto.calendar.AcademicCalendarRequest;
import com.wol.backend.dto.calendar.CalendarPeriodDto;
import com.wol.backend.dto.calendar.CalendarPeriodRequest;
import com.wol.backend.dto.calendar.DirectionOptionDto;
import com.wol.backend.entity.AcademicCalendar;
import com.wol.backend.entity.CalendarPeriod;
import com.wol.backend.entity.CalendarPeriodType;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.EducationForm;
import com.wol.backend.entity.Group;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.AcademicCalendarRepository;
import com.wol.backend.repository.CurriculumPlanRepository;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class AcademicCalendarService {

    private final AcademicCalendarRepository academicCalendarRepository;
    private final CurriculumPlanRepository curriculumPlanRepository;

    public AcademicCalendarService(AcademicCalendarRepository academicCalendarRepository,
                                   CurriculumPlanRepository curriculumPlanRepository) {
        this.academicCalendarRepository = academicCalendarRepository;
        this.curriculumPlanRepository = curriculumPlanRepository;
    }

    @Transactional(readOnly = true)
    public List<DirectionOptionDto> directions() {
        Map<String, String> result = new java.util.TreeMap<>();
        for (CurriculumPlan plan : curriculumPlanRepository.findAll()) {
            if (plan.getDirectionCode() == null || plan.getDirectionCode().isBlank()) continue;
            String code = plan.getDirectionCode().trim();
            String name = plan.getDirectionName() == null || plan.getDirectionName().isBlank()
                    ? code
                    : plan.getDirectionName().trim();
            result.putIfAbsent(code, name);
        }
        for (AcademicCalendar calendar : academicCalendarRepository.findAll()) {
            if (calendar.getDirectionCode() == null || calendar.getDirectionCode().isBlank()) continue;
            String code = calendar.getDirectionCode().trim();
            result.putIfAbsent(code, code);
        }
        return result.entrySet().stream()
                .map(entry -> new DirectionOptionDto(entry.getKey(), entry.getValue()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AcademicCalendarDto> list(String academicYear, Integer course, EducationForm educationForm) {
        List<AcademicCalendar> calendars;
        if (academicYear != null && !academicYear.isBlank() && course != null) {
            calendars = educationForm == null
                    ? academicCalendarRepository.findByAcademicYearAndCourseOrderByDirectionCodeAscSemesterAsc(
                            academicYear.trim(), course)
                    : academicCalendarRepository.findByAcademicYearAndCourseAndEducationFormOrderByDirectionCodeAscSemesterAsc(
                            academicYear.trim(), course, educationForm);
        } else {
            calendars = academicCalendarRepository.findAllByOrderByAcademicYearDescCourseAscDirectionCodeAscSemesterAsc();
            if (educationForm != null) {
                calendars = calendars.stream()
                        .filter(calendar -> calendar.getEducationForm() == educationForm)
                        .toList();
            }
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
        return findForGroup(group, date, semesterFor(date));
    }

    @Transactional(readOnly = true)
    public Optional<AcademicCalendar> findForGroup(Group group, LocalDate date, int semester) {
        if (group == null || date == null) return Optional.empty();
        String academicYear = academicYearFor(date);
        String directionCode = directionCode(group);
        EducationForm educationForm = educationFormFor(group.getStudyForm());
        Optional<AcademicCalendar> exact = academicCalendarRepository
                .findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
                        academicYear, group.getCourse(), semester, educationForm, directionCode);
        if (exact.isPresent()) return exact;
        if (!directionCode.isBlank()) {
            return academicCalendarRepository
                    .findFirstByAcademicYearAndCourseAndSemesterAndEducationFormAndDirectionCode(
                            academicYear, group.getCourse(), semester, educationForm, "");
        }
        return Optional.empty();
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
        if (request.directionCode() == null || request.directionCode().isBlank()) {
            throw new IllegalArgumentException("Укажите направление");
        }
        if (request.semester() == null || (request.semester() != 1 && request.semester() != 2)) {
            throw new IllegalArgumentException("Семестр должен быть 1 или 2");
        }
        if (request.startDate() == null || request.endDate() == null || request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("Некорректные даты семестра");
        }
        calendar.setAcademicYear(request.academicYear().trim());
        calendar.setCourse(request.course());
        calendar.setEducationForm(request.educationForm() == null ? EducationForm.FULL_TIME : request.educationForm());
        calendar.setDirectionCode(request.directionCode().trim());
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
            if (item.startDate().isBefore(request.startDate()) || item.endDate().isAfter(request.endDate())) {
                throw new IllegalArgumentException("Период \"" + item.type().getLabel() + "\" выходит за границы семестра");
            }
        }
        validateNoOverlapsAndGaps(request.startDate(), request.endDate(), periods);

        calendar.clearPeriods();
        for (CalendarPeriodRequest item : periods) {
            CalendarPeriod period = new CalendarPeriod();
            period.setType(item.type());
            period.setStartDate(item.startDate());
            period.setEndDate(item.endDate());
            calendar.addPeriod(period);
        }
    }

    private void validateNoOverlapsAndGaps(LocalDate startDate, LocalDate endDate,
                                           List<CalendarPeriodRequest> periods) {
        List<CalendarPeriodRequest> sorted = periods.stream()
                .sorted(Comparator.comparing(CalendarPeriodRequest::startDate)
                        .thenComparing(CalendarPeriodRequest::endDate))
                .toList();
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("Добавьте периоды графика: нет ни одного периода на семестр");
        }

        LocalDate cursor = startDate;
        for (int i = 0; i < sorted.size(); i++) {
            CalendarPeriodRequest current = sorted.get(i);
            if (current.startDate().isAfter(cursor)) {
                throw new IllegalArgumentException("В графике есть незаполненные дни: "
                        + formatDate(cursor) + " — " + formatDate(current.startDate().minusDays(1)));
            }
            if (current.startDate().isBefore(cursor)) {
                CalendarPeriodRequest previous = sorted.get(i - 1);
                throw new IllegalArgumentException("Периоды пересекаются: \""
                        + previous.type().getLabel() + "\" и \"" + current.type().getLabel() + "\"");
            }
            cursor = current.endDate().plusDays(1);
            if (cursor.isAfter(endDate.plusDays(1))) break;
        }
        if (!cursor.isAfter(endDate)) {
            throw new IllegalArgumentException("В графике есть незаполненные дни: "
                    + formatDate(cursor) + " — " + formatDate(endDate));
        }
    }

    private String formatDate(LocalDate date) {
        return date.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"));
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
                calendar.getEducationForm() == null ? EducationForm.FULL_TIME : calendar.getEducationForm(),
                calendar.getDirectionCode(),
                calendar.getSemester(),
                calendar.getStartDate(),
                calendar.getEndDate(),
                studyWeeks(calendar),
                periods
        );
    }

    public static EducationForm educationFormFor(String studyForm) {
        return EducationForm.fromLabel(studyForm);
    }

    private String directionCode(Group group) {
        CurriculumPlan plan = group.getCurriculumPlan();
        return plan == null || plan.getDirectionCode() == null ? "" : plan.getDirectionCode().trim();
    }

    private boolean overlaps(LocalDate start1, LocalDate end1, LocalDate start2, LocalDate end2) {
        return !start1.isAfter(end2) && !end1.isBefore(start2);
    }
}
