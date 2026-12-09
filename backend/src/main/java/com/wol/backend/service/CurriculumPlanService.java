package com.wol.backend.service;

import com.wol.backend.dto.curriculum.CurriculumImportResult;
import com.wol.backend.dto.curriculum.CurriculumPlanDetail;
import com.wol.backend.dto.curriculum.CurriculumPlanItemDto;
import com.wol.backend.dto.curriculum.CurriculumPlanItemRequest;
import com.wol.backend.dto.curriculum.CurriculumPlanRequest;
import com.wol.backend.dto.curriculum.CurriculumPlanSummary;
import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.CurriculumPlanItem;
import com.wol.backend.exception.NotFoundException;
import com.wol.backend.repository.CurriculumPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class CurriculumPlanService {

    private final CurriculumPlanRepository repository;
    private final ObjectMapper objectMapper;
    private final CurriculumExcelParser excelParser;
    private final CurriculumImportSettingsService importSettingsService;

    public CurriculumPlanService(CurriculumPlanRepository repository,
                                 ObjectMapper objectMapper,
                                 CurriculumExcelParser excelParser,
                                 CurriculumImportSettingsService importSettingsService) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.excelParser = excelParser;
        this.importSettingsService = importSettingsService;
    }

    @Transactional(readOnly = true)
    public List<CurriculumPlanSummary> list() {
        return repository.findAllByOrderByYearDescDirectionCodeAsc().stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public CurriculumPlanDetail get(UUID id) {
        return toDetail(find(id));
    }

    @Transactional
    public CurriculumPlanSummary create(CurriculumPlanRequest request) {
        CurriculumPlan plan = new CurriculumPlan();
        applyMetadata(plan, request.directionCode(), request.directionName(), request.profile(),
                request.educationForm(), request.level(), request.year(), request.totalCredits());
        replaceItems(plan, request.items() == null ? List.of() : request.items());
        applyDefaultTotalCredits(plan);
        return toSummary(repository.save(plan));
    }

    @Transactional
    public CurriculumPlanSummary update(UUID id, CurriculumPlanRequest request) {
        CurriculumPlan plan = find(id);
        applyMetadata(plan, request.directionCode(), request.directionName(), request.profile(),
                request.educationForm(), request.level(), request.year(), request.totalCredits());
        replaceItems(plan, request.items() == null ? List.of() : request.items());
        applyDefaultTotalCredits(plan);
        return toSummary(repository.save(plan));
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(find(id));
    }

    @Transactional
    public List<CurriculumPlanSummary> importJson(String json, UUID targetId) {
        try {
            return importNode(objectMapper.readTree(json), targetId);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Не удалось разобрать JSON учебного плана: " + exception.getMessage());
        }
    }

    @Transactional
    public List<CurriculumPlanSummary> importFile(MultipartFile file, UUID targetId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Файл не выбран");
        }
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        if (name.endsWith(".json")) {
            try (InputStream input = file.getInputStream()) {
                return importNode(objectMapper.readTree(input), targetId);
            } catch (IOException exception) {
                throw new IllegalArgumentException("Не удалось прочитать JSON: " + exception.getMessage());
            } catch (RuntimeException exception) {
                throw new IllegalArgumentException("Не удалось разобрать JSON учебного плана: " + exception.getMessage());
            }
        }
        if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
            CurriculumExcelParser.ParsedPlan parsed = parseExcel(file);
            CurriculumPlan plan = saveParsed(parsed, targetId);
            return List.of(toSummary(plan));
        }
        throw new IllegalArgumentException("Поддерживаются файлы .json, .xlsx и .xls");
    }

    @Transactional
    public CurriculumImportResult importExcel(MultipartFile file, UUID targetId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Файл не выбран");
        }
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        if (!name.endsWith(".xlsx") && !name.endsWith(".xls")) {
            throw new IllegalArgumentException("Для импорта Excel выберите файл .xlsx или .xls");
        }
        CurriculumExcelParser.ParsedPlan parsed = parseExcel(file);
        CurriculumPlan plan = saveParsed(parsed, targetId);
        return new CurriculumImportResult(
                toDetail(plan),
                plan.getItems().size(),
                parsed.semestersFound(),
                parsed.ignoredSheets(),
                parsed.warnings()
        );
    }

    private CurriculumExcelParser.ParsedPlan parseExcel(MultipartFile file) {
        var settings = importSettingsService.get();
        CurriculumExcelParser.ParsedPlan parsed = excelParser.parse(
                file, settings.titleSheetName(), settings.planSheetName());
        if (parsed.items().isEmpty()) {
            throw new IllegalArgumentException("В Excel-файле не найдено ни одной дисциплины");
        }
        return parsed;
    }

    private CurriculumPlan saveParsed(CurriculumExcelParser.ParsedPlan parsed, UUID targetId) {
        CurriculumPlan plan = targetId != null
                ? find(targetId)
                : findMatching(parsed).orElseGet(CurriculumPlan::new);
        boolean isNew = plan.getId() == null;
        if (isNew) {
            plan.setDirectionName("Импортированный учебный план");
            plan.setEducationForm("Очная");
            plan.setYear(Year.now().getValue());
        }
        applyMetadata(plan, parsed.directionCode(), parsed.directionName(), parsed.profile(),
                parsed.educationForm(), parsed.level(), parsed.year(), null);
        replaceItems(plan, parsed.items());
        applyDefaultTotalCredits(plan);
        return repository.save(plan);
    }

    private Optional<CurriculumPlan> findMatching(CurriculumExcelParser.ParsedPlan parsed) {
        if (parsed.directionCode() != null && parsed.directionName() != null && parsed.year() != null) {
            return repository.findByDirectionCodeAndDirectionNameAndProfileAndYear(
                    parsed.directionCode(), parsed.directionName(), parsed.profile(), parsed.year());
        }
        if (parsed.directionCode() == null && parsed.directionName() == null && parsed.year() == null) {
            return repository.findByDirectionCodeAndDirectionNameAndProfileAndYear(
                    null, "Импортированный учебный план", null, Year.now().getValue());
        }
        return Optional.empty();
    }

    @Transactional
    public List<CurriculumPlanSummary> importNode(JsonNode root, UUID targetId) {
        List<JsonNode> planNodes = collectPlanNodes(root);
        if (planNodes.isEmpty()) {
            throw new IllegalArgumentException("В файле не найден учебный план");
        }
        if (targetId != null && planNodes.size() > 1) {
            throw new IllegalArgumentException("Для обновления одного плана ожидается один объект плана");
        }

        List<CurriculumPlanSummary> result = new ArrayList<>();
        for (JsonNode node : planNodes) {
            PlanData data = parsePlan(node);
            if (data.items().isEmpty()) {
                throw new IllegalArgumentException("В учебном плане не найдено ни одной дисциплины");
            }
            CurriculumPlan plan = targetId != null
                    ? find(targetId)
                    : findMatching(data).orElseGet(CurriculumPlan::new);
            applyMetadata(plan, data.directionCode(), data.directionName(), data.profile(),
                    data.educationForm(), data.level(), data.year(), data.totalCredits());
            replaceItems(plan, data.items());
            applyDefaultTotalCredits(plan);
            result.add(toSummary(repository.save(plan)));
        }
        return result;
    }

    private Optional<CurriculumPlan> findMatching(PlanData data) {
        if (data.directionCode() == null || data.directionName() == null || data.year() == null) {
            return Optional.empty();
        }
        return repository.findByDirectionCodeAndDirectionNameAndProfileAndYear(
                data.directionCode(), data.directionName(), data.profile(), data.year());
    }

    private List<JsonNode> collectPlanNodes(JsonNode root) {
        if (root == null || root.isNull()) {
            return List.of();
        }
        if (root.isArray()) {
            List<JsonNode> result = new ArrayList<>();
            for (JsonNode node : root) result.add(node);
            return result;
        }
        for (String field : List.of("curriculums", "plans", "studyPlans")) {
            JsonNode array = root.get(field);
            if (array != null && array.isArray()) {
                List<JsonNode> result = new ArrayList<>();
                for (JsonNode node : array) result.add(node);
                return result;
            }
        }
        JsonNode plan = root.get("plan");
        if (plan != null && plan.isObject()) {
            return List.of(plan);
        }
        return List.of(root);
    }

    private PlanData parsePlan(JsonNode root) {
        String directionCode = firstText(root, "directionCode", "code", "direction_code");
        String directionName = firstText(root, "directionName", "name", "direction_name");
        String profile = firstText(root, "profile");
        String educationForm = firstText(root, "educationForm", "education_form");
        String level = firstText(root, "level", "educationLevel", "qualification");
        Integer year = firstInt(root, "year", "admissionYear");
        Integer totalCredits = firstInt(root, "totalCredits", "total_credits");

        List<CurriculumPlanItemRequest> items = new ArrayList<>();
        JsonNode directItems = root.get("items");
        if (directItems != null && directItems.isArray()) {
            for (JsonNode item : directItems) {
                items.add(parseItem(item, firstInt(item, "semester")));
            }
        } else {
            JsonNode semesters = root.get("semesters");
            if (semesters != null && semesters.isObject()) {
                parseSemesterMap(semesters, items);
            }
            JsonNode courses = root.get("courses");
            if (courses != null && courses.isObject()) {
                for (Map.Entry<String, JsonNode> course : courses.properties()) {
                    JsonNode courseNode = course.getValue();
                    if (courseNode == null || courseNode.isNull()) continue;
                    JsonNode courseSemesters = courseNode.get("semesters");
                    if (courseSemesters != null && courseSemesters.isObject()) {
                        parseSemesterMap(courseSemesters, items);
                    } else if (courseNode.isObject()) {
                        parseSemesterMap(courseNode, items);
                    } else if (courseNode.isArray()) {
                        for (JsonNode item : courseNode) {
                            items.add(parseItem(item, firstInt(item, "semester")));
                        }
                    }
                }
            }
        }
        return new PlanData(directionCode, directionName, profile, educationForm, level, year, totalCredits, items);
    }

    private void parseSemesterMap(JsonNode semesters, List<CurriculumPlanItemRequest> items) {
        for (Map.Entry<String, JsonNode> semester : semesters.properties()) {
            int semesterNumber = parseInt(semester.getKey(), 0);
            JsonNode node = semester.getValue();
            if (node == null || node.isNull()) continue;
            if (node.isArray()) {
                for (JsonNode item : node) {
                    items.add(parseItem(item, semesterNumber > 0 ? semesterNumber : null));
                }
            } else if (node.isObject()) {
                items.add(parseItem(node, semesterNumber > 0 ? semesterNumber : null));
            }
        }
    }

    private CurriculumPlanItemRequest parseItem(JsonNode node, Integer semesterFallback) {
        String index = firstText(node, "index", "itemIndex", "code");
        String subject = firstText(node, "subjectName", "subject", "name", "discipline");
        String department = firstText(node, "department", "chair");
        Integer semester = firstInt(node, "semester");
        if (semester == null) semester = semesterFallback;
        String module = firstText(node, "moduleType", "module");
        Integer credits = firstInt(node, "credits", "credit");
        Integer totalHours = firstInt(node, "totalHours", "total");
        Integer lectureHours = firstInt(node, "lectureHours", "lectures");
        Integer practiceHours = firstInt(node, "practiceHours", "practice");
        Integer labHours = firstInt(node, "labHours", "lab");
        Integer selfStudyHours = firstInt(node, "selfStudyHours", "selfStudy");
        Integer controlHours = firstInt(node, "controlHours", "control");
        String assessment = firstText(node, "assessmentForm", "assessment");
        return new CurriculumPlanItemRequest(index, subject, department, semester, module, credits,
                totalHours, lectureHours, practiceHours, labHours, selfStudyHours, controlHours, assessment);
    }

    private void replaceItems(CurriculumPlan plan, List<CurriculumPlanItemRequest> requests) {
        plan.clearItems();
        for (CurriculumPlanItemRequest request : dedupe(requests)) {
            if (request == null) continue;
            CurriculumPlanItem item = new CurriculumPlanItem();
            item.setItemIndex(clean(request.index()));
            item.setSubjectName(defaultText(request.subjectName(), "Без названия"));
            item.setDepartment(clean(request.department()));
            item.setSemester(Math.max(1, safe(request.semester(), 1)));
            item.setModuleType(moduleType(request.moduleType(), request.index()));
            item.setCredits(safe(request.credits(), 0));
            item.setTotalHours(safe(request.totalHours(), 0));
            item.setLectureHours(safe(request.lectureHours(), 0));
            item.setPracticeHours(safe(request.practiceHours(), 0));
            item.setLabHours(safe(request.labHours(), 0));
            item.setSelfStudyHours(safe(request.selfStudyHours(), 0));
            item.setControlHours(safe(request.controlHours(), 0));
            item.setAssessmentForm(defaultText(request.assessmentForm(), "Зачет"));
            plan.addItem(item);
        }
    }

    private List<CurriculumPlanItemRequest> dedupe(List<CurriculumPlanItemRequest> requests) {
        Map<String, CurriculumPlanItemRequest> unique = new java.util.LinkedHashMap<>();
        for (CurriculumPlanItemRequest request : requests) {
            if (request == null) continue;
            String key = normalize(request.index()) + "|" + normalize(request.subjectName()) + "|"
                    + Math.max(1, safe(request.semester(), 1));
            unique.putIfAbsent(key, request);
        }
        return List.copyOf(unique.values());
    }

    private void applyMetadata(CurriculumPlan plan, String directionCode, String directionName,
                               String profile, String educationForm, String level,
                               Integer year, Integer totalCredits) {
        if (directionCode != null) plan.setDirectionCode(clean(directionCode));
        if (directionName != null) plan.setDirectionName(defaultText(directionName, "Без названия"));
        if (profile != null) plan.setProfile(clean(profile));
        if (educationForm != null) plan.setEducationForm(defaultText(educationForm, "Очная"));
        if (level != null) plan.setLevel(clean(level));
        if (year != null) plan.setYear(year);
        if (totalCredits != null) plan.setTotalCredits(totalCredits);
        if (plan.getDirectionName() == null) plan.setDirectionName("Без названия");
        if (plan.getEducationForm() == null) plan.setEducationForm("Очная");
    }

    private void applyDefaultTotalCredits(CurriculumPlan plan) {
        if (plan.getTotalCredits() == null || plan.getTotalCredits() <= 0) {
            plan.setTotalCredits(plan.getItems().stream().mapToInt(item -> safe(item.getCredits(), 0)).sum());
        }
    }

    private CurriculumPlan find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Учебный план не найден"));
    }

    private CurriculumPlanSummary toSummary(CurriculumPlan plan) {
        List<CurriculumPlanItem> items = plan.getItems();
        return new CurriculumPlanSummary(
                plan.getId(),
                plan.getDirectionCode(),
                plan.getDirectionName(),
                plan.getProfile(),
                plan.getEducationForm(),
                plan.getLevel(),
                plan.getYear(),
                plan.getTotalCredits(),
                items.size(),
                sum(items, CurriculumPlanItem::getCredits),
                sum(items, CurriculumPlanItem::getTotalHours),
                sum(items, CurriculumPlanItem::getLectureHours),
                sum(items, CurriculumPlanItem::getPracticeHours) + sum(items, CurriculumPlanItem::getLabHours),
                sum(items, CurriculumPlanItem::getSelfStudyHours)
        );
    }

    private CurriculumPlanDetail toDetail(CurriculumPlan plan) {
        List<CurriculumPlanItemDto> items = plan.getItems().stream()
                .map(item -> new CurriculumPlanItemDto(
                        item.getId(),
                        item.getItemIndex(),
                        item.getSubjectName(),
                        item.getDepartment(),
                        item.getSemester(),
                        item.getModuleType(),
                        item.getCredits(),
                        item.getTotalHours(),
                        item.getLectureHours(),
                        item.getPracticeHours(),
                        item.getLabHours(),
                        item.getSelfStudyHours(),
                        item.getControlHours(),
                        item.getAssessmentForm()))
                .toList();
        return new CurriculumPlanDetail(
                plan.getId(),
                plan.getDirectionCode(),
                plan.getDirectionName(),
                plan.getProfile(),
                plan.getEducationForm(),
                plan.getLevel(),
                plan.getYear(),
                plan.getTotalCredits(),
                items
        );
    }

    private int sum(List<CurriculumPlanItem> items,
                    java.util.function.Function<CurriculumPlanItem, Integer> getter) {
        return items.stream().mapToInt(item -> safe(getter.apply(item), 0)).sum();
    }

    private int safe(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private String clean(String value) {
        return value == null ? null : value.trim();
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-zа-яё0-9]", "");
    }

    private String defaultText(String value, String fallback) {
        String cleaned = clean(value);
        return cleaned == null || cleaned.isBlank() ? fallback : cleaned;
    }

    private String moduleType(String provided, String index) {
        String cleaned = clean(provided);
        if (cleaned != null && !cleaned.isBlank()) {
            return cleaned.trim();
        }
        String code = Optional.ofNullable(index).orElse("").trim().toUpperCase(Locale.ROOT);
        if (code.startsWith("Б1.О")) return "Обязательная часть";
        if (code.startsWith("Б1.В")) return "Вариативная часть";
        if (code.startsWith("Б2")) return "Практика";
        if (code.startsWith("Б3")) return "Государственная итоговая аттестация";
        if (code.startsWith("ФТД")) return "Факультативы";
        return "Без модуля";
    }



    private String firstText(JsonNode node, String... keys) {
        if (node == null) return null;
        for (String key : keys) {
            JsonNode value = node.get(key);
            if (value != null && !value.isNull() && value.isValueNode()) {
                String text = value.asText();
                if (text != null && !text.isBlank()) return text.trim();
            }
        }
        return null;
    }

    private Integer firstInt(JsonNode node, String... keys) {
        if (node == null) return null;
        for (String key : keys) {
            JsonNode value = node.get(key);
            if (value == null || value.isNull()) continue;
            if (value.isNumber()) return value.asInt();
            Integer parsed = parseInt(value.asText(), null);
            if (parsed != null) return parsed;
        }
        return null;
    }

    private Integer parseInt(String value, Integer fallback) {
        if (value == null) return fallback;
        String normalized = value.trim().replace(',', '.');
        if (normalized.isBlank()) return fallback;
        try {
            return (int) Math.round(Double.parseDouble(normalized));
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private record PlanData(
            String directionCode,
            String directionName,
            String profile,
            String educationForm,
            String level,
            Integer year,
            Integer totalCredits,
            List<CurriculumPlanItemRequest> items
    ) {
    }
}
