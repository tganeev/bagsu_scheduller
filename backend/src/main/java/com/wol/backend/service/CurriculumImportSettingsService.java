package com.wol.backend.service;

import com.wol.backend.dto.curriculum.CurriculumImportSettingsDto;
import com.wol.backend.entity.CurriculumImportSettings;
import com.wol.backend.repository.CurriculumImportSettingsRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class CurriculumImportSettingsService {

    private static final Long SETTINGS_ID = 1L;

    private final CurriculumImportSettingsRepository repository;

    public CurriculumImportSettingsService(CurriculumImportSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public CurriculumImportSettingsDto get() {
        CurriculumImportSettings settings = repository.findById(SETTINGS_ID)
                .orElseGet(() -> repository.save(defaultSettings()));
        return toDto(settings);
    }

    @Transactional
    public CurriculumImportSettingsDto update(CurriculumImportSettingsDto request) {
        CurriculumImportSettings settings = repository.findById(SETTINGS_ID)
                .orElseGet(() -> repository.save(defaultSettings()));
        if (request.titleSheetName() != null && !request.titleSheetName().isBlank()) {
            settings.setTitleSheetName(request.titleSheetName().trim());
        }
        if (request.planSheetName() != null && !request.planSheetName().isBlank()) {
            settings.setPlanSheetName(request.planSheetName().trim());
        }
        settings.setIgnoredSheets(joinIgnored(request.ignoredSheets()));
        return toDto(repository.save(settings));
    }

    public byte[] template() {
        CurriculumImportSettingsDto settings = get();
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            buildTitleSheet(workbook, settings.titleSheetName());
            buildPlanSheet(workbook, settings.planSheetName());
            buildInstructionSheet(workbook);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось сформировать шаблон Excel", exception);
        }
    }

    private void buildTitleSheet(Workbook workbook, String sheetName) {
        Sheet sheet = workbook.createSheet(sheetName);
        writeRow(sheet.createRow(0), "40.04.01", "Юриспруденция");
        writeRow(sheet.createRow(1), "Программа магистратуры:", "Профиль программы");
        writeRow(sheet.createRow(2), "Форма обучения:", "Очная");
        Row yearRow = sheet.createRow(3);
        yearRow.createCell(0).setCellValue("Год начала подготовки (по учебному плану):");
        yearRow.createCell(1).setCellValue(2026);
        writeRow(sheet.createRow(4), "Квалификация:", "Магистр");
        sheet.setColumnWidth(0, 46 * 256);
        sheet.setColumnWidth(1, 42 * 256);
    }

    private void buildPlanSheet(Workbook workbook, String sheetName) {
        Sheet sheet = workbook.createSheet(sheetName);
        String[] headers = {
                "Индекс", "Дисциплина", "Кафедра", "Семестр", "З.е.", "Всего часов",
                "Лекции", "Лабораторные", "Практика", "Самост.", "Контроль", "Форма контроля"
        };
        Row header = sheet.createRow(0);
        for (int index = 0; index < headers.length; index++) {
            header.createCell(index).setCellValue(headers[index]);
        }
        Row sample = sheet.createRow(1);
        Object[] values = {
                "Б1.О.01", "Пример дисциплины", "Кафедра", 1, 4, 144,
                18, 0, 36, 54, 36, "Экзамен"
        };
        for (int index = 0; index < values.length; index++) {
            if (values[index] instanceof Number number) {
                sample.createCell(index).setCellValue(number.doubleValue());
            } else {
                sample.createCell(index).setCellValue(String.valueOf(values[index]));
            }
        }
        for (int index = 0; index < headers.length; index++) {
            sheet.setColumnWidth(index, Math.max(14, headers[index].length() + 4) * 256);
        }
    }

    private void buildInstructionSheet(Workbook workbook) {
        Sheet sheet = workbook.createSheet("Инструкция");
        String[] lines = {
                "Как заполнить файл для импорта учебного плана",
                "1. Лист «Титул» содержит код и название направления, профиль, форму обучения, год начала подготовки и квалификацию.",
                "2. Лист «План» содержит дисциплины: индекс, наименование, кафедру, семестр, з.е., часы и форму контроля.",
                "3. Остальные листы (ПланСвод, Компетенции, Практики и др.) при импорте игнорируются.",
                "4. Поддерживаются как простые таблицы, так и форматы с блоками «Курс / Семестр» и объединёнными ячейками.",
                "5. Если дисциплина изучается в нескольких семестрах, часы можно указать в колонках соответствующего семестра."
        };
        for (int index = 0; index < lines.length; index++) {
            sheet.createRow(index).createCell(0).setCellValue(lines[index]);
        }
        sheet.setColumnWidth(0, 120 * 256);
    }

    private void writeRow(Row row, String first, String second) {
        row.createCell(0).setCellValue(first);
        row.createCell(1).setCellValue(second);
    }

    private CurriculumImportSettings defaultSettings() {
        CurriculumImportSettings settings = new CurriculumImportSettings();
        settings.setId(SETTINGS_ID);
        settings.setTitleSheetName("Титул");
        settings.setPlanSheetName("План");
        settings.setIgnoredSheets("");
        return settings;
    }

    private CurriculumImportSettingsDto toDto(CurriculumImportSettings settings) {
        return new CurriculumImportSettingsDto(
                settings.getTitleSheetName(),
                settings.getPlanSheetName(),
                splitIgnored(settings.getIgnoredSheets())
        );
    }

    private String joinIgnored(List<String> ignoredSheets) {
        if (ignoredSheets == null || ignoredSheets.isEmpty()) return "";
        List<String> values = new ArrayList<>();
        for (String value : ignoredSheets) {
            if (value == null) continue;
            for (String part : value.split("[,;\\n\\r]+")) {
                String cleaned = part.trim();
                if (!cleaned.isBlank() && !values.contains(cleaned)) {
                    values.add(cleaned);
                }
            }
        }
        return String.join("\n", values);
    }

    private List<String> splitIgnored(String ignoredSheets) {
        if (ignoredSheets == null || ignoredSheets.isBlank()) return List.of();
        return Arrays.stream(ignoredSheets.split("[,\\n\\r;]+"))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
    }
}
