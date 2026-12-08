package com.wol.backend.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;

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
        assertThat(detail.items().getFirst().moduleType()).isEqualTo("Обязательная");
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
        assertThat(detail.items().getFirst().moduleType()).isEqualTo("Вариативная");
        assertThat(detail.items().getFirst().semester()).isEqualTo(2);
        assertThat(detail.items().getFirst().assessmentForm()).isEqualTo("Экзамен");
    }
}
