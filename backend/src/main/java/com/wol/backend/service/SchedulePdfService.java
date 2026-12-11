package com.wol.backend.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.wol.backend.entity.Group;
import com.wol.backend.entity.ScheduleEntry;
import com.wol.backend.entity.ScheduleStatus;
import com.wol.backend.entity.TimeSlot;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.GroupRepository;
import com.wol.backend.repository.ScheduleEntryRepository;
import com.wol.backend.repository.TimeSlotRepository;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class SchedulePdfService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final String[] DAY_NAMES = {"Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"};

    private final ScheduleEntryRepository scheduleEntryRepository;
    private final GroupRepository groupRepository;
    private final TimeSlotRepository timeSlotRepository;

    public SchedulePdfService(ScheduleEntryRepository scheduleEntryRepository,
                              GroupRepository groupRepository,
                              TimeSlotRepository timeSlotRepository) {
        this.scheduleEntryRepository = scheduleEntryRepository;
        this.groupRepository = groupRepository;
        this.timeSlotRepository = timeSlotRepository;
    }

    @Transactional(readOnly = true)
    public byte[] generate(UUID groupId, String faculty, Integer course,
                           LocalDate startDate, LocalDate endDate, LocalDate weekStart,
                           UUID versionId, ScheduleStatus status) {
        return generate(groupId, faculty, null, course, null, null, null, null, null, startDate, endDate, weekStart, versionId, status);
    }

    @Transactional(readOnly = true)
    public byte[] generate(UUID groupId, String faculty, java.util.List<String> faculties,
                           Integer course, java.util.List<Integer> courses,
                           String level, java.util.List<String> levels,
                           String form, java.util.List<String> forms,
                           LocalDate startDate, LocalDate endDate, LocalDate weekStart,
                           UUID versionId, ScheduleStatus status) {
        LocalDate start = startDate != null ? startDate
                : weekStart != null ? weekStart.with(DayOfWeek.MONDAY) : LocalDate.now().with(DayOfWeek.MONDAY);
        LocalDate end = endDate != null ? endDate
                : weekStart != null ? start.plusDays(5) : start.plusDays(6);
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Дата окончания не может быть раньше даты начала");
        }
        ScheduleStatus effectiveStatus = versionId != null ? status
                : status != null ? status : ScheduleStatus.PUBLISHED;

        List<Group> groups;
        List<ScheduleEntry> entries;
        if (groupId != null) {
            Group group = groupRepository.findById(groupId)
                    .orElseThrow(() -> new NotFoundException("Group not found"));
            groups = List.of(group);
            entries = versionId != null
                    ? scheduleEntryRepository
                    .findByVersionIdAndDateBetweenAndGroupIdOrderByDateAscTimeSlotPairNumberAsc(
                            versionId, start, end, groupId)
                    : scheduleEntryRepository
                    .findByDateBetweenAndGroupIdAndStatusOrderByDateAscTimeSlotPairNumberAsc(
                            start, end, groupId, effectiveStatus);
        } else {
            groups = resolveGroups(faculty, faculties, course, courses, level, levels, form, forms);
            if (groups.isEmpty()) {
                throw new NotFoundException("Groups not found");
            }
            List<UUID> groupIds = groups.stream().map(Group::getId).toList();
            entries = scheduleEntryRepository.findMasterView(groupIds, start, end, effectiveStatus, versionId);
        }

        List<TimeSlot> slots = timeSlotRepository.findAllByOrderByPairNumberAsc();
        return render(groups, slots, entries, start, end);
    }

    private List<Group> resolveGroups(String faculty, Integer course) {
        return resolveGroups(faculty, null, course, null, null, null, null, null);
    }

    private List<Group> resolveGroups(String faculty, java.util.List<String> faculties,
                                      Integer course, java.util.List<Integer> courses,
                                      String level, java.util.List<String> levels,
                                      String form, java.util.List<String> forms) {
        java.util.List<String> facultyFilter = normalizeFilter(faculties, faculty);
        java.util.List<Integer> courseFilter = normalizeCourses(courses, course);
        java.util.List<String> levelFilter = normalizeFilter(levels, level);
        java.util.List<String> formFilter = normalizeFilter(forms, form);
        return groupRepository.findAll().stream()
                .filter(group -> facultyFilter.isEmpty() || facultyFilter.stream().anyMatch(v -> equalsName(v, group.getFaculty())))
                .filter(group -> courseFilter.isEmpty() || (group.getCourse() != null && courseFilter.contains(group.getCourse())))
                .filter(group -> levelFilter.isEmpty() || levelFilter.stream().anyMatch(v -> equalsName(v, group.getEducationLevel())))
                .filter(group -> formFilter.isEmpty() || formFilter.stream().anyMatch(v -> equalsName(v, group.getStudyForm())))
                .sorted(Comparator.comparing(group -> group.getName() == null ? "" : group.getName()))
                .toList();
    }

    private java.util.List<String> normalizeFilter(java.util.List<String> values, String single) {
        java.util.List<String> result = new java.util.ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    for (String part : value.split(",")) {
                        if (!part.isBlank()) result.add(part.trim());
                    }
                }
            }
        }
        if (result.isEmpty() && single != null && !single.isBlank()) {
            for (String part : single.split(",")) {
                if (!part.isBlank()) result.add(part.trim());
            }
        }
        return result;
    }

    private java.util.List<Integer> normalizeCourses(java.util.List<Integer> values, Integer single) {
        java.util.List<Integer> result = new java.util.ArrayList<>();
        if (values != null) {
            for (Integer value : values) {
                if (value != null) result.add(value);
            }
        }
        if (result.isEmpty() && single != null) result.add(single);
        return result;
    }

    private byte[] render(List<Group> groups, List<TimeSlot> slots, List<ScheduleEntry> entries,
                          LocalDate start, LocalDate end) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            Document document = new Document(PageSize.A4.rotate(), 18, 18, 18, 18);
            PdfWriter.getInstance(document, output);
            document.open();

            Font titleFont = font(14);
            Font textFont = font(8);
            Font smallFont = font(7);
            Font headerFont = font(8);

            Paragraph title = new Paragraph("Расписание занятий", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            Paragraph period = new Paragraph(start.format(DATE_FORMAT) + " — " + end.format(DATE_FORMAT), textFont);
            period.setAlignment(Element.ALIGN_CENTER);
            period.setSpacingAfter(8);
            document.add(period);

            List<LocalDate> dates = new ArrayList<>();
            for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
                if (date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                    dates.add(date);
                }
            }
            if (slots.isEmpty() || groups.isEmpty()) {
                document.add(new Paragraph("Нет данных для отображения", textFont));
                document.close();
                return output.toByteArray();
            }

            Map<String, List<ScheduleEntry>> byCell = entries.stream()
                    .filter(entry -> entry.getDate() != null && entry.getTimeSlot() != null && entry.getGroup() != null)
                    .collect(Collectors.groupingBy(entry ->
                            entry.getDate() + "|" + entry.getTimeSlot().getId() + "|" + entry.getGroup().getId()));

            PdfPTable table = new PdfPTable(2 + groups.size());
            table.setWidthPercentage(100);
            table.setWidths(widths(groups.size()));
            header(table, "День", headerFont);
            header(table, "Пара", headerFont);
            for (Group group : groups) {
                header(table, group.getName(), headerFont);
            }

            for (LocalDate date : dates) {
                for (int slotIndex = 0; slotIndex < slots.size(); slotIndex++) {
                    TimeSlot slot = slots.get(slotIndex);
                    if (slotIndex == 0) {
                        String day = DAY_NAMES[Math.min(date.getDayOfWeek().getValue() - 1, DAY_NAMES.length - 1)]
                                + "\n" + date.format(DATE_FORMAT);
                        PdfPCell dayCell = cell(day, smallFont, true);
                        dayCell.setRowspan(slots.size());
                        dayCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                        table.addCell(dayCell);
                    }
                    String time = (slot.getPairNumber() == null ? "" : slot.getPairNumber()) + "\n"
                            + slot.getStartTime() + "–" + slot.getEndTime();
                    PdfPCell slotCell = cell(time, smallFont, true);
                    slotCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                    table.addCell(slotCell);

                    for (Group group : groups) {
                        List<ScheduleEntry> cellEntries = byCell.getOrDefault(
                                date + "|" + slot.getId() + "|" + group.getId(), List.of());
                        table.addCell(cell(entryText(cellEntries), smallFont, false));
                    }
                }
            }

            document.add(table);
            document.close();
            return output.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось сформировать PDF: " + e.getMessage(), e);
        }
    }

    private float[] widths(int groupCount) {
        float[] widths = new float[2 + groupCount];
        widths[0] = 1.4f;
        widths[1] = 1.4f;
        for (int i = 2; i < widths.length; i++) {
            widths[i] = 3.2f;
        }
        return widths;
    }

    private void header(PdfPTable table, String text, Font font) {
        PdfPCell cell = cell(text == null ? "" : text, font, true);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        table.addCell(cell);
    }

    private PdfPCell cell(String text, Font font, boolean shaded) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setPadding(3);
        cell.setVerticalAlignment(Element.ALIGN_TOP);
        if (shaded) {
            cell.setGrayFill(0.9f);
        }
        return cell;
    }

    private String entryText(List<ScheduleEntry> entries) {
        if (entries.isEmpty()) {
            return "";
        }
        return entries.stream().map(entry -> {
            String type = switch (entry.getLessonType() == null ? "" : entry.getLessonType().name()) {
                case "LECTURE" -> "ЛК";
                case "LAB" -> "ЛБ";
                default -> "ПЗ";
            };
            String teacher = teacherName(entry);
            String room = entry.getRoom() == null || entry.getRoom().getNumber() == null
                    ? "" : entry.getRoom().getNumber();
            return safe(entry.getSubject() == null ? "" : entry.getSubject().getName())
                    + "\n" + type + " " + teacher + (room.isBlank() ? "" : " · " + room);
        }).collect(Collectors.joining("\n\n"));
    }

    private String teacherName(ScheduleEntry entry) {
        if (entry.getTeacher() == null) {
            return "";
        }
        String firstName = entry.getTeacher().getFirstName() == null ? "" : entry.getTeacher().getFirstName();
        String middleName = entry.getTeacher().getMiddleName() == null ? "" : entry.getTeacher().getMiddleName();
        String initials = (firstName.isBlank() ? "" : firstName.substring(0, 1) + ".")
                + (middleName.isBlank() ? "" : middleName.substring(0, 1) + ".");
        return (entry.getTeacher().getLastName() == null ? "" : entry.getTeacher().getLastName())
                + (initials.isBlank() ? "" : " " + initials);
    }

    private String safe(String value) {
        return value == null ? "" : value.replace('\n', ' ').trim();
    }

    private Font font(float size) {
        try (InputStream input = new ClassPathResource("fonts/DejaVuSans.ttf").getInputStream()) {
            BaseFont baseFont = BaseFont.createFont(
                    "DejaVuSans.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED,
                    true, input.readAllBytes(), null);
            return new Font(baseFont, size);
        } catch (Exception e) {
            return new Font(Font.HELVETICA, size);
        }
    }

    private boolean equalsName(String first, String second) {
        return normalize(first).equals(normalize(second));
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
    }
}
