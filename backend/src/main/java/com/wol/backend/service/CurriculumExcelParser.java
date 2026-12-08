package com.wol.backend.service;

import com.wol.backend.dto.curriculum.CurriculumPlanItemRequest;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class CurriculumExcelParser {

    private static final Map<String, String> COLUMNS = buildColumns();

    public List<CurriculumPlanItemRequest> parse(MultipartFile file) {
        try (InputStream input = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null) return List.of();

            Map<String, Integer> columns = new HashMap<>();
            int headerRowIndex = -1;
            int bestMatches = 0;
            for (int rowIndex = sheet.getFirstRowNum();
                 rowIndex <= Math.min(sheet.getLastRowNum(), sheet.getFirstRowNum() + 10);
                 rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null) continue;
                Map<String, Integer> candidate = new HashMap<>();
                for (Cell cell : row) {
                    String key = COLUMNS.get(normalize(cellText(cell)));
                    if (key != null && !candidate.containsKey(key)) {
                        candidate.put(key, cell.getColumnIndex());
                    }
                }
                if (candidate.size() > bestMatches) {
                    bestMatches = candidate.size();
                    headerRowIndex = rowIndex;
                    columns = candidate;
                }
            }

            if (headerRowIndex < 0 || bestMatches < 2) {
                throw new IllegalArgumentException(
                        "Не удалось найти заголовок Excel. Ожидаются колонки: Индекс, Дисциплина, Кафедра, "
                                + "Семестр, Модуль, З.е., Всего часов, Лекции, Практика, Лабораторные, "
                                + "Самост., Контроль, Форма контроля");
            }

            List<CurriculumPlanItemRequest> items = new ArrayList<>();
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null) continue;
                String subject = value(row, columns, "subjectName", formatter);
                if (subject.isBlank()) continue;
                items.add(new CurriculumPlanItemRequest(
                        value(row, columns, "index", formatter),
                        subject,
                        value(row, columns, "department", formatter),
                        number(value(row, columns, "semester", formatter), null),
                        value(row, columns, "moduleType", formatter),
                        number(value(row, columns, "credits", formatter), 0),
                        number(value(row, columns, "totalHours", formatter), 0),
                        number(value(row, columns, "lectureHours", formatter), 0),
                        number(value(row, columns, "practiceHours", formatter), 0),
                        number(value(row, columns, "labHours", formatter), 0),
                        number(value(row, columns, "selfStudyHours", formatter), 0),
                        number(value(row, columns, "controlHours", formatter), 0),
                        value(row, columns, "assessmentForm", formatter)
                ));
            }
            return items;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Не удалось прочитать Excel: " + exception.getMessage());
        }
    }

    private String value(Row row, Map<String, Integer> columns, String key, DataFormatter formatter) {
        Integer index = columns.get(key);
        if (index == null) return "";
        Cell cell = row.getCell(index);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private String cellText(Cell cell) {
        if (cell == null) return "";
        return new DataFormatter(Locale.ROOT).formatCellValue(cell).trim();
    }

    private Integer number(String value, Integer fallback) {
        if (value == null || value.isBlank()) return fallback;
        String normalized = value.replace('\u00A0', ' ')
                .replace(" ", "")
                .replace(',', '.')
                .trim();
        try {
            return (int) Math.round(Double.parseDouble(normalized));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-zа-яё0-9]", "");
    }

    private static Map<String, String> buildColumns() {
        Map<String, String> map = new HashMap<>();
        aliases(map, "index", "индекс", "index", "код");
        aliases(map, "subjectName", "дисциплина", "наименование", "наименованиедисциплины",
                "subject", "subjectname", "discipline");
        aliases(map, "department", "кафедра", "department", "chair");
        aliases(map, "semester", "семестр", "semester");
        aliases(map, "moduleType", "модуль", "module", "moduletype", "модульпоиндексу");
        aliases(map, "credits", "зе", "кредиты", "зачетныеединицы", "credits", "credit");
        aliases(map, "totalHours", "всегочасов", "всего", "totalhours", "total");
        aliases(map, "lectureHours", "лекции", "лекциичасов", "lectures", "lecturehours");
        aliases(map, "practiceHours", "практика", "практики", "практические", "practice",
                "practicehours");
        aliases(map, "labHours", "лабораторные", "лабораторныеработы", "лабы", "lab", "labhours");
        aliases(map, "selfStudyHours", "самост", "самостоятельная", "самостоятельнаяработа",
                "самостоятельнаяработастудентов", "selfstudy", "selfstudyhours");
        aliases(map, "controlHours", "контроль", "часыконтроля", "control", "controlhours");
        aliases(map, "assessmentForm", "формаконтроля", "контрольформа", "assessment",
                "assessmentform");
        return Map.copyOf(map);
    }

    private static void aliases(Map<String, String> map, String key, String... values) {
        for (String value : values) {
            map.put(value, key);
        }
    }
}
