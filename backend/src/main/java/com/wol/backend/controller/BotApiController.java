package com.wol.backend.controller;

import com.wol.backend.service.BotApiService;
import com.wol.backend.service.BotTextFormatter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/public/bot")
@Tag(name = "Bot API", description = "Публичное API расписания для Telegram, MAX, VK и веб-виджетов")
public class BotApiController {

    private static final MediaType TEXT_UTF8 = new MediaType("text", "plain", StandardCharsets.UTF_8);

    private final BotApiService service;
    private final BotTextFormatter textFormatter;

    public BotApiController(BotApiService service, BotTextFormatter textFormatter) {
        this.service = service;
        this.textFormatter = textFormatter;
    }

    @Operation(
            summary = "Список групп",
            description = """
                    Возвращает группы для меню выбора в чат-боте.
                    Параметр format=json отдаёт массив, format=text — готовую строку для отправки в чат.
                    """,
            parameters = @Parameter(name = "format", description = "Формат ответа: json или text", example = "json")
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Список групп", content = {
                    @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "JSON",
                            value = """
                                    [{"id":"3f3a9d8e-2b1c-4d5e-8f90-123456789abc","name":"ОГБ-11-3","course":1,"form":"Очная"}]
                                    """)),
                    @Content(mediaType = "text/plain", examples = @ExampleObject(
                            name = "Text",
                            value = "Доступные группы: ОГБ-11-3, ОГБ-21-3"))
            }),
            @ApiResponse(responseCode = "403", description = "Bot API отключён в настройках"),
            @ApiResponse(responseCode = "429", description = "Превышен лимит запросов")
    })
    @GetMapping("/groups")
    public ResponseEntity<?> groups(
            @RequestParam(defaultValue = "json") String format) {
        service.assertEnabled();
        if (isText(format)) {
            return text(textFormatter.groups(service.groups()));
        }
        return json(service.groups());
    }

    @Operation(
            summary = "Расписание группы на день",
            description = "Возвращает пары указанной группы на конкретную дату. Для простых ботов используйте format=text.",
            parameters = {
                    @Parameter(name = "groupId", description = "Идентификатор группы", required = true,
                            example = "3f3a9d8e-2b1c-4d5e-8f90-123456789abc"),
                    @Parameter(name = "date", description = "Дата в формате YYYY-MM-DD", required = true,
                            example = "2026-12-14"),
                    @Parameter(name = "format", description = "Формат ответа: json или text", example = "json")
            }
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Расписание на день", content = {
                    @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "JSON",
                            value = """
                                    {
                                      "date": "2026-12-14",
                                      "dayOfWeek": "Понедельник",
                                      "group": "ОГБ-11-3",
                                      "lessons": [
                                        {
                                          "pairNumber": 1,
                                          "time": "08:30–10:00",
                                          "subject": "Математика",
                                          "teacher": "Кондратьев Д.В.",
                                          "room": "415",
                                          "type": "ПЗ"
                                        }
                                      ]
                                    }
                                    """)),
                    @Content(mediaType = "text/plain", examples = @ExampleObject(
                            name = "Text",
                            value = """
                                    📅 ОГБ-11-3 | Понедельник, 14 декабря

                                    🕒 1 пара (08:30–10:00)
                                    📚 Математика (ПЗ)
                                    👨‍🏫 Кондратьев Д.В. | 🚪 ауд. 415
                                    """))
            }),
            @ApiResponse(responseCode = "400", description = "Некорректная дата или отсутствует параметр"),
            @ApiResponse(responseCode = "403", description = "Bot API отключён в настройках"),
            @ApiResponse(responseCode = "404", description = "Группа не найдена"),
            @ApiResponse(responseCode = "429", description = "Превышен лимит запросов")
    })
    @GetMapping("/schedule/day")
    public ResponseEntity<?> day(
            @RequestParam UUID groupId,
            @RequestParam LocalDate date,
            @RequestParam(defaultValue = "json") String format) {
        service.assertEnabled();
        if (isText(format)) {
            return text(textFormatter.day(service.day(groupId, date)));
        }
        return json(service.day(groupId, date));
    }

    @Operation(
            summary = "Расписание группы на неделю",
            description = """
                    Возвращает расписание на неделю, начиная с понедельника недели, в которую попадает startDate.
                    В ответе 7 дней. Для простых ботов используйте format=text.
                    """,
            parameters = {
                    @Parameter(name = "groupId", description = "Идентификатор группы", required = true,
                            example = "3f3a9d8e-2b1c-4d5e-8f90-123456789abc"),
                    @Parameter(name = "startDate", description = "Любая дата недели в формате YYYY-MM-DD", required = true,
                            example = "2026-12-14"),
                    @Parameter(name = "format", description = "Формат ответа: json или text", example = "json")
            }
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Расписание на неделю", content = {
                    @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "JSON",
                            value = """
                                    [
                                      {
                                        "date": "2026-12-14",
                                        "dayOfWeek": "Понедельник",
                                        "group": "ОГБ-11-3",
                                        "lessons": [
                                          {
                                            "pairNumber": 1,
                                            "time": "08:30–10:00",
                                            "subject": "Математика",
                                            "teacher": "Кондратьев Д.В.",
                                            "room": "415",
                                            "type": "ПЗ"
                                          }
                                        ]
                                      }
                                    ]
                                    """)),
                    @Content(mediaType = "text/plain", examples = @ExampleObject(
                            name = "Text",
                            value = """
                                    🗓 Неделя 14–20 декабря

                                    📅 ОГБ-11-3 | Понедельник, 14 декабря

                                    🕒 1 пара (08:30–10:00)
                                    📚 Математика (ПЗ)
                                    👨‍🏫 Кондратьев Д.В. | 🚪 ауд. 415
                                    """))
            }),
            @ApiResponse(responseCode = "400", description = "Некорректная дата или отсутствует параметр"),
            @ApiResponse(responseCode = "403", description = "Bot API отключён в настройках"),
            @ApiResponse(responseCode = "404", description = "Группа не найдена"),
            @ApiResponse(responseCode = "429", description = "Превышен лимит запросов")
    })
    @GetMapping("/schedule/week")
    public ResponseEntity<?> week(
            @RequestParam UUID groupId,
            @RequestParam LocalDate startDate,
            @RequestParam(defaultValue = "json") String format) {
        service.assertEnabled();
        if (isText(format)) {
            return text(textFormatter.week(service.week(groupId, startDate)));
        }
        return json(service.week(groupId, startDate));
    }

    @Operation(
            summary = "Расписание преподавателя на день",
            description = """
                    Возвращает пары преподавателя на указанную дату. В каждой паре дополнительно указывается группа.
                    Для простых ботов используйте format=text.
                    """,
            parameters = {
                    @Parameter(name = "teacherId", description = "Идентификатор преподавателя", required = true,
                            example = "3f3a9d8e-2b1c-4d5e-8f90-123456789abc"),
                    @Parameter(name = "date", description = "Дата в формате YYYY-MM-DD", required = true,
                            example = "2026-12-14"),
                    @Parameter(name = "format", description = "Формат ответа: json или text", example = "json")
            }
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Расписание преподавателя", content = {
                    @Content(mediaType = "application/json", examples = @ExampleObject(
                            name = "JSON",
                            value = """
                                    {
                                      "date": "2026-12-14",
                                      "dayOfWeek": "Понедельник",
                                      "teacher": "Кондратьев Д.В.",
                                      "lessons": [
                                        {
                                          "pairNumber": 1,
                                          "time": "08:30–10:00",
                                          "subject": "Математика",
                                          "teacher": "Кондратьев Д.В.",
                                          "room": "415",
                                          "type": "ПЗ",
                                          "group": "ОГБ-11-3"
                                        }
                                      ]
                                    }
                                    """)),
                    @Content(mediaType = "text/plain", examples = @ExampleObject(
                            name = "Text",
                            value = """
                                    📅 Кондратьев Д.В. | Понедельник, 14 декабря

                                    🕒 1 пара (08:30–10:00)
                                    📚 Математика (ПЗ)
                                    👥 ОГБ-11-3
                                    👨‍🏫 Кондратьев Д.В. | 🚪 ауд. 415
                                    """))
            }),
            @ApiResponse(responseCode = "400", description = "Некорректная дата или отсутствует параметр"),
            @ApiResponse(responseCode = "403", description = "Bot API отключён в настройках"),
            @ApiResponse(responseCode = "404", description = "Преподаватель не найден"),
            @ApiResponse(responseCode = "429", description = "Превышен лимит запросов")
    })
    @GetMapping("/schedule/teacher")
    public ResponseEntity<?> teacher(
            @RequestParam UUID teacherId,
            @RequestParam LocalDate date,
            @RequestParam(defaultValue = "json") String format) {
        service.assertEnabled();
        if (isText(format)) {
            return text(textFormatter.day(service.teacherDay(teacherId, date)));
        }
        return json(service.teacherDay(teacherId, date));
    }

    private boolean isText(String format) {
        return "text".equalsIgnoreCase(format);
    }

    private ResponseEntity<?> json(Object body) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private ResponseEntity<String> text(String body) {
        return ResponseEntity.ok().contentType(TEXT_UTF8).body(body);
    }
}
