package com.wol.backend.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class CurriculumPlanServiceTest {

    @Autowired
    private CurriculumPlanService service;

    @Test
    void importsNestedPrototypeJsonAndDerivesModule() {
        String json = """
                {
                  "directionCode": "99.99.99",
                  "directionName": "Тестовое направление",
                  "profile": "Тестовый профиль",
                  "educationForm": "Очная",
                  "year": 2030,
                  "totalCredits": 240,
                  "courses": {
                    "1": {
                      "semesters": {
                        "1": [
                          {
                            "index": "Б1.О.01",
                            "subject": "Тестовая дисциплина",
                            "department": "Тестовая кафедра",
                            "credits": 3,
                            "totalHours": 108,
                            "lectureHours": 18,
                            "practiceHours": 18,
                            "labHours": 2,
                            "selfStudyHours": 70,
                            "controlHours": 0,
                            "assessmentForm": "Зачет"
                          }
                        ]
                      }
                    }
                  }
                }
                """;

        var imported = service.importJson(json, null);
        assertThat(imported).hasSize(1);
        assertThat(imported.getFirst().itemCount()).isEqualTo(1);
        assertThat(imported.getFirst().credits()).isEqualTo(3);
        assertThat(imported.getFirst().practiceHours()).isEqualTo(20);

        var detail = service.get(imported.getFirst().id());
        assertThat(detail.items()).hasSize(1);
        assertThat(detail.items().getFirst().index()).isEqualTo("Б1.О.01");
        assertThat(detail.items().getFirst().moduleType()).isEqualTo("Обязательная часть");
        assertThat(detail.items().getFirst().semester()).isEqualTo(1);

        var reimported = service.importJson(json, null);
        assertThat(reimported).hasSize(1);
        assertThat(reimported.getFirst().id()).isEqualTo(imported.getFirst().id());
    }

    @Test
    void importsExcelWithHeaderAliases() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("План");
            Row header = sheet.createRow(0);
            String[] headers = {"Индекс", "Дисциплина", "Кафедра", "Семестр", "З.е.",
                    "Всего часов", "Лекции", "Практика", "Самост.", "Контроль", "Форма контроля"};
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            Row row = sheet.createRow(1);
            Object[] values = {"Б1.В.01", "Excel дисциплина", "Кафедра Excel", 2, 4,
                    144, 20, 30, 58, 36, "Экзамен"};
            for (int i = 0; i < values.length; i++) {
                if (values[i] instanceof Number number) {
                    row.createCell(i).setCellValue(number.doubleValue());
                } else {
                    row.createCell(i).setCellValue(String.valueOf(values[i]));
                }
            }
            workbook.write(output);
            bytes = output.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file", "plan.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);

        var imported = service.importFile(file, null);
        assertThat(imported).hasSize(1);
        var detail = service.get(imported.getFirst().id());
        assertThat(detail.items()).hasSize(1);
        assertThat(detail.items().getFirst().subjectName()).isEqualTo("Excel дисциплина");
        assertThat(detail.items().getFirst().moduleType()).isEqualTo("Вариативная часть");
        assertThat(detail.items().getFirst().semester()).isEqualTo(2);
        assertThat(detail.items().getFirst().assessmentForm()).isEqualTo("Экзамен");
    }

    @Test
    void importsPlxStyleWorkbookWithTitleMetadataAndSemesterBlocks() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet title = workbook.createSheet("Титул");
            title.createRow(0).createCell(0).setCellValue("40.04.01");
            title.getRow(0).createCell(1).setCellValue("Юриспруденция");
            Row profile = title.createRow(1);
            profile.createCell(0).setCellValue("Программа магистратуры:");
            profile.createCell(1).setCellValue("Частное право и разрешение споров");
            title.createRow(2).createCell(0).setCellValue("Форма обучения: Очная");
            Row year = title.createRow(3);
            year.createCell(0).setCellValue("Год начала подготовки (по учебному плану)");
            year.createCell(1).setCellValue(2026);
            title.createRow(4).createCell(0).setCellValue("Квалификация: Магистр");

            Sheet sheet = workbook.createSheet("План");
            Row headersTop = sheet.createRow(0);
            headersTop.createCell(3).setCellValue("Формы пром. атт.");
            headersTop.createCell(7).setCellValue("з.е.");
            headersTop.createCell(10).setCellValue("Итого акад.часов");
            headersTop.createCell(15).setCellValue("Курс 1");
            headersTop.createCell(27).setCellValue("Курс 2");
            headersTop.createCell(39).setCellValue("Закрепленная кафедра");

            Row semesters = sheet.createRow(1);
            semesters.createCell(15).setCellValue("Семестр 1");
            semesters.createCell(21).setCellValue("Семестр 2");
            semesters.createCell(27).setCellValue("Семестр 3");

            Row header = sheet.createRow(2);
            String[] headers = {
                    "Считать в плане", "Индекс", "Наименование", "Экзамен", "Зачет", "Зачет с оц.", "КР",
                    "Экспертное", "Факт", "Часов в з.е.", "Экспертное", "По плану", "Конт. раб.", "СР",
                    "Контроль", "з.е.", "Лек", "Лаб", "Пр", "СР", "Контроль", "з.е.", "Лек", "Лаб",
                    "Пр", "СР", "Контроль", "з.е.", "Лек", "Лаб", "Пр", "СР", "Контроль", "Код",
                    "Наименование", "Компетенции"
            };
            for (int index = 0; index < headers.length; index++) {
                header.createCell(index).setCellValue(headers[index]);
            }

            Row first = sheet.createRow(3);
            first.createCell(0).setCellValue("+");
            first.createCell(1).setCellValue("Б1.О.01");
            first.createCell(2).setCellValue("Дисциплина 1");
            first.createCell(3).setCellValue(1);
            first.createCell(4).setCellValue(2);
            first.createCell(7).setCellValue(6);
            first.createCell(8).setCellValue(6);
            first.createCell(10).setCellValue(216);
            first.createCell(11).setCellValue(216);
            first.createCell(15).setCellValue(3);
            first.createCell(16).setCellValue(10);
            first.createCell(18).setCellValue(14);
            first.createCell(19).setCellValue(68);
            first.createCell(20).setCellValue(16);
            first.createCell(21).setCellValue(3);
            first.createCell(22).setCellValue(10);
            first.createCell(24).setCellValue(14);
            first.createCell(25).setCellValue(68);
            first.createCell(26).setCellValue(16);
            first.createCell(40).setCellValue("Кафедра 1");
            first.createCell(41).setCellValue("УК-1");

            Row section = sheet.createRow(4);
            section.createCell(0).setCellValue("Вариативная часть");

            Row second = sheet.createRow(5);
            second.createCell(1).setCellValue("Б1.В.01");
            second.createCell(2).setCellValue("Дисциплина 2");
            second.createCell(4).setCellValue(3);
            second.createCell(7).setCellValue(3);
            second.createCell(8).setCellValue(3);
            second.createCell(10).setCellValue(108);
            second.createCell(11).setCellValue(108);
            second.createCell(27).setCellValue(3);
            second.createCell(28).setCellValue(10);
            second.createCell(30).setCellValue(14);
            second.createCell(31).setCellValue(84);
            second.createCell(40).setCellValue("Кафедра 2");

            Sheet ignored = workbook.createSheet("ПланСвод");
            ignored.createRow(0).createCell(0).setCellValue("Сводные данные");

            workbook.write(output);
            bytes = output.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file", "plan.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);

        var result = service.importExcel(file, null);
        assertThat(result.importedItems()).isEqualTo(3);
        assertThat(result.semestersFound()).isEqualTo(3);
        assertThat(result.ignoredSheets()).contains("ПланСвод");
        assertThat(result.plan().directionCode()).isEqualTo("40.04.01");
        assertThat(result.plan().directionName()).isEqualTo("Юриспруденция");
        assertThat(result.plan().profile()).isEqualTo("Частное право и разрешение споров");
        assertThat(result.plan().educationForm()).isEqualTo("Очная");
        assertThat(result.plan().level()).isEqualTo("Магистратура");
        assertThat(result.plan().year()).isEqualTo(2026);
        assertThat(result.plan().totalCredits()).isEqualTo(9);
        assertThat(result.plan().items()).hasSize(3);

        var firstSemester = result.plan().items().stream()
                .filter(item -> item.subjectName().equals("Дисциплина 1") && item.semester() == 1)
                .findFirst()
                .orElseThrow();
        assertThat(firstSemester.credits()).isEqualTo(3);
        assertThat(firstSemester.totalHours()).isEqualTo(108);
        assertThat(firstSemester.assessmentForm()).isEqualTo("Экзамен");

        var secondSemester = result.plan().items().stream()
                .filter(item -> item.subjectName().equals("Дисциплина 1") && item.semester() == 2)
                .findFirst()
                .orElseThrow();
        assertThat(secondSemester.assessmentForm()).isEqualTo("Зачет");

        var thirdSemester = result.plan().items().stream()
                .filter(item -> item.subjectName().equals("Дисциплина 2"))
                .findFirst()
                .orElseThrow();
        assertThat(thirdSemester.semester()).isEqualTo(3);
        assertThat(thirdSemester.totalHours()).isEqualTo(108);
        assertThat(thirdSemester.moduleType()).isEqualTo("Вариативная часть");
    }


    @Test
    void importsProvidedPlxWorkbookWhenAvailable() throws Exception {
        Path sample;
        try (var files = Files.list(Path.of("."))) {
            sample = files.filter(path -> path.getFileName().toString().startsWith("УП ")
                            && path.getFileName().toString().endsWith(".xlsx"))
                    .findFirst()
                    .orElse(null);
        }
        Assumptions.assumeTrue(sample != null, "Пример PLX-файла не найден");
        MockMultipartFile file = new MockMultipartFile(
                "file", sample.getFileName().toString(),
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                Files.readAllBytes(sample));

        var result = service.importExcel(file, null);

        assertThat(result.plan().directionCode()).isEqualTo("40.04.01");
        assertThat(result.plan().directionName()).isEqualTo("Юриспруденция");
        assertThat(result.plan().profile()).isEqualTo("Частное право и разрешение споров");
        assertThat(result.plan().educationForm()).isEqualTo("Очная");
        assertThat(result.plan().year()).isEqualTo(2026);
        assertThat(result.plan().items()).isNotEmpty();
        assertThat(result.semestersFound()).isGreaterThanOrEqualTo(4);
        assertThat(result.plan().items().stream()
                .anyMatch(item -> "Б1.О.11".equals(item.index()) && item.semester() == 1))
                .isTrue();
        assertThat(result.plan().items().stream()
                .anyMatch(item -> "Б1.О.11".equals(item.index()) && item.semester() == 2))
                .isTrue();
    }


    @Test
    void skipsSectionHeadersUsesModuleContextAndDedupesOnReimport() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("План");
            Row header = sheet.createRow(0);
            String[] headers = {"Индекс", "Дисциплина", "Семестр", "З.е.", "Всего часов",
                    "Лекции", "Практика", "Самост.", "Контроль", "Форма контроля"};
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);

            Row section1 = sheet.createRow(1);
            section1.createCell(1).setCellValue("Обязательная часть");
            Row r2 = sheet.createRow(2);
            Object[] d1 = {"Б1.О.01", "Дисциплина 1", 1, 3, 108, 10, 10, 52, 36, "Зачет"};
            for (int i = 0; i < d1.length; i++) {
                if (d1[i] instanceof Number n) r2.createCell(i).setCellValue(n.doubleValue());
                else r2.createCell(i).setCellValue(String.valueOf(d1[i]));
            }
            Row continuation = sheet.createRow(3);
            continuation.createCell(1).setCellValue("продолжение названия"); // empty index
            Row section2 = sheet.createRow(4);
            section2.createCell(1).setCellValue("Часть, формируемая участниками образовательных отношений");
            Row r5 = sheet.createRow(5);
            Object[] d2 = {"Б1.В.01", "Дисциплина 2", 1, 2, 72, 8, 8, 32, 24, "Зачет"};
            for (int i = 0; i < d2.length; i++) {
                if (d2[i] instanceof Number n) r5.createCell(i).setCellValue(n.doubleValue());
                else r5.createCell(i).setCellValue(String.valueOf(d2[i]));
            }
            // duplicate row
            Row r6 = sheet.createRow(6);
            Object[] d2dup = {"Б1.В.01", "Дисциплина 2", 1, 2, 72, 8, 8, 32, 24, "Зачет"};
            for (int i = 0; i < d2dup.length; i++) {
                if (d2dup[i] instanceof Number n) r6.createCell(i).setCellValue(n.doubleValue());
                else r6.createCell(i).setCellValue(String.valueOf(d2dup[i]));
            }
            workbook.write(output);
            bytes = output.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile("file", "plan.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
        var first = service.importExcel(file, null);
        assertThat(first.importedItems()).isEqualTo(2);
        assertThat(first.plan().items()).extracting(com.wol.backend.dto.curriculum.CurriculumPlanItemDto::subjectName)
                .containsExactly("Дисциплина 1", "Дисциплина 2");
        assertThat(first.plan().items().get(0).moduleType()).isEqualTo("Обязательная часть");
        assertThat(first.plan().items().get(1).moduleType()).isEqualTo("Вариативная часть");

        var second = service.importExcel(file, null);
        var plans = service.list().stream()
                .filter(plan -> "Импортированный учебный план".equals(plan.directionName()))
                .toList();
        assertThat(plans).hasSize(1);
        assertThat(second.plan().items()).hasSize(2);
    }

}
