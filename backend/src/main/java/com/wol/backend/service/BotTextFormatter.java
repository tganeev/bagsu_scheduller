package com.wol.backend.service;

import com.wol.backend.dto.bot.BotDayScheduleResponse;
import com.wol.backend.dto.bot.BotGroupResponse;
import com.wol.backend.dto.bot.BotLessonResponse;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class BotTextFormatter {

    private static final String[] MONTHS_GENITIVE = {
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря"
    };
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    public String groups(List<BotGroupResponse> groups) {
        if (groups.isEmpty()) {
            return "Группы не найдены.";
        }
        return "Доступные группы: " + groups.stream()
                .map(BotGroupResponse::name)
                .collect(Collectors.joining(", "));
    }

    public String day(BotDayScheduleResponse day) {
        StringBuilder result = new StringBuilder();
        result.append("📅 ")
                .append(title(day))
                .append(" | ")
                .append(day.dayOfWeek())
                .append(", ")
                .append(formatDate(day.date()));
        appendLessons(result, day.lessons(), day.teacher() != null);
        return result.toString();
    }

    public String week(List<BotDayScheduleResponse> days) {
        if (days.isEmpty()) {
            return "На выбранную неделю расписание не найдено.";
        }
        String range = formatRange(days.getFirst().date(), days.getLast().date());
        StringBuilder result = new StringBuilder("🗓 Неделя ").append(range);
        for (BotDayScheduleResponse day : days) {
            result.append("\n\n").append(day(day));
        }
        return result.toString();
    }

    private void appendLessons(StringBuilder result, List<BotLessonResponse> lessons, boolean teacherView) {
        if (lessons.isEmpty()) {
            result.append("\n\n🎉 На этот день занятий нет");
            return;
        }
        for (BotLessonResponse lesson : lessons) {
            result.append("\n\n🕒 ").append(lesson.pairNumber()).append(" пара (").append(lesson.time()).append(")\n");
            result.append("📚 ").append(lesson.subject()).append(" (").append(lesson.type()).append(")\n");
            if (teacherView && lesson.group() != null) {
                result.append("👥 ").append(lesson.group()).append("\n");
            }
            result.append("👨‍🏫 ").append(lesson.teacher()).append(" | 🚪 ауд. ").append(lesson.room());
        }
    }

    private String title(BotDayScheduleResponse day) {
        return day.group() != null ? day.group() : day.teacher();
    }

    private String formatDate(LocalDate date) {
        return date.getDayOfMonth() + " " + MONTHS_GENITIVE[date.getMonthValue() - 1];
    }

    private String formatRange(LocalDate start, LocalDate end) {
        if (start.getMonth() == end.getMonth()) {
            return start.getDayOfMonth() + "–" + end.getDayOfMonth() + " " + MONTHS_GENITIVE[start.getMonthValue() - 1];
        }
        return formatDate(start) + " – " + formatDate(end);
    }

    public String formatTime(java.time.LocalTime start, java.time.LocalTime end) {
        if (start == null || end == null) {
            return "—";
        }
        return TIME_FORMAT.format(start) + "–" + TIME_FORMAT.format(end);
    }
}
