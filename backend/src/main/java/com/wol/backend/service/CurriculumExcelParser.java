package com.wol.backend.service;

import com.wol.backend.dto.curriculum.CurriculumPlanItemRequest;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class CurriculumExcelParser {

    private static final Pattern DIRECTION_CODE = Pattern.compile("(?<!\\d)(\\d{2}\\.\\d{2}\\.\\d{2})(?!\\d)");
    private static final Pattern YEAR = Pattern.compile("\\b(20\\d{2})\\b");
    private static final Pattern SEMESTER_IN_HEADER = Pattern.compile("(?iu)сем(?:естр)?\\s*(\\d+)");

    private static final Set<Field> BLOCK_FIELDS = EnumSet.of(
            Field.CREDITS, Field.LECTURE, Field.LAB, Field.PRACTICE, Field.SELF, Field.CONTROL
    );

    public record ParsedPlan(
            String directionCode,
            String directionName,
            String profile,
            String educationForm,
            Integer year,
            String level,
            List<CurriculumPlanItemRequest> items,
            int semestersFound,
            List<String> ignoredSheets,
            List<String> warnings
    ) {
    }

    public ParsedPlan parse(MultipartFile file, String titleSheetName, String planSheetName) {
        try (InputStream input = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(input)) {
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            Sheet titleSheet = findSheet(workbook, titleSheetName);
            if (titleSheet == null) {
                titleSheet = findSheet(workbook, "Титул");
            }
            Sheet planSheet = findSheet(workbook, planSheetName);
            if (planSheet == null) {
                planSheet = findSheet(workbook, "План");
            }
            if (planSheet == null) {
                planSheet = firstPlanLikeSheet(workbook, titleSheet);
            }
            if (planSheet == null) {
                throw new IllegalArgumentException("В Excel-файле не найден лист с учебным планом");
            }

            TitleData title = titleSheet == null
                    ? new TitleData(null, null, null, null, null, null)
                    : parseTitle(titleSheet, formatter);
            List<String> warnings = new ArrayList<>();
            if (titleSheet == null) {
                warnings.add("Лист «Титул» не найден — сведения о направлении не импортированы.");
            }
            if (title.directionCode() == null) {
                warnings.add("Не удалось определить код направления.");
            }
            if (title.directionName() == null) {
                warnings.add("Не удалось определить название направления.");
            }

            List<CurriculumPlanItemRequest> items = parsePlan(planSheet, formatter);
            if (items.isEmpty()) {
                throw new IllegalArgumentException("В Excel-файле не найдено ни одной дисциплины");
            }

            List<String> ignoredSheets = new ArrayList<>();
            for (int index = 0; index < workbook.getNumberOfSheets(); index++) {
                Sheet sheet = workbook.getSheetAt(index);
                if (sheet != null && sheet != titleSheet && sheet != planSheet) {
                    ignoredSheets.add(sheet.getSheetName());
                }
            }

            int semestersFound = (int) items.stream()
                    .map(CurriculumPlanItemRequest::semester)
                    .filter(semester -> semester != null && semester > 0)
                    .distinct()
                    .count();

            return new ParsedPlan(
                    title.directionCode(),
                    title.directionName(),
                    title.profile(),
                    title.educationForm(),
                    title.year(),
                    title.level(),
                    items,
                    semestersFound,
                    ignoredSheets,
                    warnings
            );
        } catch (IOException exception) {
            throw new IllegalArgumentException("Не удалось прочитать Excel: " + exception.getMessage());
        }
    }

    private Sheet findSheet(Workbook workbook, String name) {
        if (name == null || name.isBlank()) return null;
        String target = normalize(name);
        for (int index = 0; index < workbook.getNumberOfSheets(); index++) {
            Sheet sheet = workbook.getSheetAt(index);
            if (sheet != null && normalize(sheet.getSheetName()).equals(target)) {
                return sheet;
            }
        }
        return null;
    }

    private Sheet firstPlanLikeSheet(Workbook workbook, Sheet titleSheet) {
        for (int index = 0; index < workbook.getNumberOfSheets(); index++) {
            Sheet sheet = workbook.getSheetAt(index);
            if (sheet == null || sheet == titleSheet) continue;
            String name = normalize(sheet.getSheetName());
            if (name.equals("план")) return sheet;
        }
        for (int index = 0; index < workbook.getNumberOfSheets(); index++) {
            Sheet sheet = workbook.getSheetAt(index);
            if (sheet == null || sheet == titleSheet) continue;
            String name = normalize(sheet.getSheetName());
            if (name.contains("план") && !name.contains("свод") && !name.contains("график")) {
                return sheet;
            }
        }
        for (int index = 0; index < workbook.getNumberOfSheets(); index++) {
            Sheet sheet = workbook.getSheetAt(index);
            if (sheet != null && sheet != titleSheet) return sheet;
        }
        return null;
    }

    private TitleData parseTitle(Sheet sheet, DataFormatter formatter) {
        Map<String, String> merged = mergedValues(sheet, formatter);
        int maxColumns = maxColumns(sheet);
        String directionCode = null;
        String directionName = null;
        String profile = null;
        String educationForm = null;
        Integer year = null;
        String level = null;

        for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            List<CellText> rowTexts = rowTexts(sheet, rowIndex, maxColumns, formatter, merged);
            for (CellText cell : rowTexts) {
                String text = cell.text();
                String normalized = normalize(text);
                if (normalized.isBlank()) continue;

                Matcher codeMatcher = DIRECTION_CODE.matcher(text);
                if (codeMatcher.find()) {
                    String rest = cleanName(text.substring(codeMatcher.end()));
                    boolean hasName = hasLetters(rest);
                    if (hasName) {
                        directionCode = codeMatcher.group(1);
                        directionName = rest;
                    } else if (directionCode == null || directionName == null) {
                        if (directionCode == null) {
                            directionCode = codeMatcher.group(1);
                        }
                        String right = firstTextRight(rowTexts, cell.column());
                        if (right != null && directionName == null) {
                            directionName = cleanName(right);
                        }
                    }
                }

                if (profile == null && isProfileLabel(normalized)) {
                    String value = afterColon(text);
                    if (!hasLetters(value)) {
                        value = firstTextRight(rowTexts, cell.column());
                    }
                    if (hasLetters(value) && !isProfileLabel(normalize(value))) {
                        profile = cleanName(value);
                    }
                }

                if (educationForm == null && normalized.contains("формаобучения")) {
                    String value = afterColon(text);
                    if (!hasLetters(value)) {
                        value = firstTextRight(rowTexts, cell.column());
                    }
                    if (hasLetters(value)) {
                        educationForm = normalizeEducationForm(value);
                    }
                }

                if (year == null && (normalized.contains("годначалаподготовки")
                        || normalized.contains("годнабора")
                        || normalized.contains("годначала"))) {
                    Integer found = firstYear(rowTexts, cell.column());
                    if (found != null) {
                        year = found;
                    }
                }
                if (year == null && normalized.contains("год")) {
                    Matcher yearMatcher = YEAR.matcher(text);
                    if (yearMatcher.find()) {
                        year = Integer.parseInt(yearMatcher.group(1));
                    }
                }

                if (level == null) {
                    if (normalized.contains("магистратур") || normalized.contains("магистр")) {
                        level = "Магистратура";
                    } else if (normalized.contains("бакалавриат") || normalized.contains("бакалавр")) {
                        level = "Бакалавриат";
                    } else if (normalized.contains("специалитет") || normalized.contains("специалист")) {
                        level = "Специалитет";
                    } else if (normalized.contains("аспирантур")) {
                        level = "Аспирантура";
                    }
                }
            }
        }

        return new TitleData(directionCode, directionName, profile, educationForm, year, level);
    }

    private boolean isProfileLabel(String normalized) {
        return normalized.contains("программамагистратуры")
                || normalized.contains("программабакалавриата")
                || normalized.contains("программаспециалитета")
                || normalized.contains("образовательнаяпрограмма")
                || normalized.equals("профиль")
                || normalized.contains("профиль")
                || normalized.contains("направленность");
    }

    private String firstTextRight(List<CellText> rowTexts, int column) {
        for (CellText cell : rowTexts) {
            if (cell.column() <= column) continue;
            if (cell.column() > column + 8) break;
            String text = cell.text();
            if (!text.isBlank() && hasLetters(text) && !text.equals("—") && !text.equals("-")) {
                return text;
            }
        }
        return null;
    }

    private Integer firstYear(List<CellText> rowTexts, int column) {
        for (CellText cell : rowTexts) {
            if (cell.column() <= column) continue;
            if (cell.column() > column + 12) break;
            Matcher matcher = YEAR.matcher(cell.text());
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
        }
        return null;
    }

    private List<CurriculumPlanItemRequest> parsePlan(Sheet sheet, DataFormatter formatter) {
        Map<String, String> merged = mergedValues(sheet, formatter);
        int headerBottom = findHeaderRow(sheet, formatter, merged);
        if (headerBottom < 0) {
            throw new IllegalArgumentException(
                    "Не удалось найти заголовок Excel. Ожидается лист «План» с колонками "
                            + "«Индекс», «Наименование», семестрами и часами нагрузки."
            );
        }
        int headerTop = Math.max(0, headerBottom - 2);
        int maxColumns = Math.max(maxColumns(sheet), maxColumnsInRows(sheet, headerTop, headerBottom));
        List<ColumnInfo> columns = analyzeColumns(sheet, formatter, merged, headerTop, headerBottom, maxColumns);
        propagateSemesters(columns);

        boolean blockLayout = columns.stream()
                .anyMatch(column -> column.semester() != null && BLOCK_FIELDS.contains(column.field()));
        if (blockLayout) {
            List<CurriculumPlanItemRequest> items = parseBlockRows(sheet, formatter, merged, headerBottom, columns);
            if (!items.isEmpty()) {
                return items;
            }
        }
        return parseGenericRows(sheet, formatter, merged, headerBottom, columns);
    }

    private int findHeaderRow(Sheet sheet, DataFormatter formatter, Map<String, String> merged) {
        int bestRow = -1;
        int bestMatches = 0;
        int maxColumns = maxColumns(sheet);
        int lastRow = Math.min(sheet.getLastRowNum(), sheet.getFirstRowNum() + 30);
        for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= lastRow; rowIndex++) {
            int matches = 0;
            for (int column = 0; column < maxColumns; column++) {
                if (isHeaderAlias(normalize(textAt(sheet, rowIndex, column, formatter, merged)))) {
                    matches++;
                }
            }
            if (matches > bestMatches) {
                bestMatches = matches;
                bestRow = rowIndex;
            }
        }
        return bestMatches >= 3 ? bestRow : -1;
    }

    private boolean isHeaderAlias(String normalized) {
        if (normalized.isBlank()) return false;
        return normalized.equals("индекс")
                || normalized.equals("index")
                || normalized.equals("дисциплина")
                || normalized.contains("наименование")
                || normalized.equals("семестр")
                || normalized.equals("зе")
                || normalized.equals("лек")
                || normalized.equals("лаб")
                || normalized.equals("пр")
                || normalized.equals("ср")
                || normalized.equals("контроль")
                || normalized.equals("экзамен")
                || normalized.equals("зачет")
                || normalized.equals("кр")
                || normalized.contains("кафедра")
                || normalized.contains("формаконтроля")
                || normalized.contains("всего")
                || normalized.contains("модуль");
    }

    private List<ColumnInfo> analyzeColumns(Sheet sheet, DataFormatter formatter, Map<String, String> merged,
                                            int headerTop, int headerBottom, int maxColumns) {
        List<ColumnInfo> columns = new ArrayList<>();
        for (int column = 0; column < maxColumns; column++) {
            StringBuilder combined = new StringBuilder();
            for (int row = headerTop; row <= headerBottom; row++) {
                combined.append(normalize(textAt(sheet, row, column, formatter, merged)));
            }
            String bottom = normalize(textAt(sheet, headerBottom, column, formatter, merged));
            String assessmentForm = assessmentForm(bottom);
            Field field = classify(bottom, combined.toString(), assessmentForm);
            Integer semester = extractSemester(sheet, formatter, merged, headerTop, headerBottom, column);
            columns.add(new ColumnInfo(column, field, assessmentForm, semester));
        }
        return columns;
    }

    private Field classify(String bottom, String combined, String assessmentForm) {
        if (bottom.isBlank()) return null;
        if (bottom.contains("индекс")) return Field.INDEX;
        if (bottom.contains("дисциплина")) return Field.SUBJECT;
        if (bottom.contains("наименование")) {
            return combined.contains("кафедра") ? Field.DEPARTMENT : Field.SUBJECT;
        }
        if (bottom.contains("кафедра")) return Field.DEPARTMENT;
        if (bottom.contains("формаконтроля")) return Field.ASSESSMENT_FORM;
        if (bottom.contains("модуль")) return Field.MODULE;
        if (assessmentForm != null) return Field.ASSESSMENT_FORM;
        if (bottom.contains("семестр")) return Field.SEMESTER;
        if (bottom.equals("зе") || bottom.contains("зачетныеединицы") || bottom.contains("кредит")) {
            return Field.CREDITS;
        }
        if (bottom.contains("всего") || bottom.contains("поплану") || bottom.equals("итого")) {
            return Field.TOTAL_HOURS;
        }
        if (bottom.contains("лек")) return Field.LECTURE;
        if (bottom.contains("лаб")) return Field.LAB;
        if (bottom.contains("практик") || bottom.equals("пр")) return Field.PRACTICE;
        if (bottom.contains("самост") || bottom.equals("ср")) return Field.SELF;
        if (bottom.contains("контроль") || bottom.equals("контр")) return Field.CONTROL;
        return null;
    }

    private String assessmentForm(String bottom) {
        if (bottom == null || bottom.isBlank()) return null;
        if (bottom.contains("экзамен")) return "Экзамен";
        if (bottom.contains("зачетсоц") || bottom.contains("зачетсоценкой")
                || (bottom.contains("зачет") && bottom.contains("оц"))) {
            return "Зачет с оценкой";
        }
        if (bottom.contains("зачет")) return "Зачет";
        if (bottom.equals("кр") || bottom.contains("курсовая") || bottom.contains("курсовой")) {
            return "Курсовая работа";
        }
        return null;
    }

    private Integer extractSemester(Sheet sheet, DataFormatter formatter, Map<String, String> merged,
                                     int headerTop, int headerBottom, int column) {
        for (int row = headerTop; row <= headerBottom; row++) {
            String text = textAt(sheet, row, column, formatter, merged);
            Matcher matcher = SEMESTER_IN_HEADER.matcher(text);
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
        }
        return null;
    }

    private void propagateSemesters(List<ColumnInfo> columns) {
        Integer current = null;
        for (ColumnInfo column : columns) {
            if (column.semester() != null) {
                current = column.semester();
            } else if (current != null && BLOCK_FIELDS.contains(column.field())) {
                column.setSemester(current);
            }
        }
    }

    private List<CurriculumPlanItemRequest> parseBlockRows(Sheet sheet, DataFormatter formatter,
                                                            Map<String, String> merged, int headerBottom,
                                                            List<ColumnInfo> columns) {
        Integer indexColumn = firstColumn(columns, Field.INDEX);
        Integer subjectColumn = firstColumn(columns, Field.SUBJECT);
        if (subjectColumn == null) {
            return List.of();
        }
        Integer departmentColumn = firstColumn(columns, Field.DEPARTMENT);
        List<ColumnInfo> blockColumns = columns.stream()
                .filter(column -> column.semester() != null && BLOCK_FIELDS.contains(column.field()))
                .toList();
        List<ColumnInfo> assessmentColumns = columns.stream()
                .filter(column -> column.assessmentForm() != null)
                .toList();
        Integer genericCredits = firstColumn(columns, Field.CREDITS);
        Integer genericTotal = firstColumn(columns, Field.TOTAL_HOURS);
        Integer genericLecture = firstColumn(columns, Field.LECTURE);
        Integer genericLab = firstColumn(columns, Field.LAB);
        Integer genericPractice = firstColumn(columns, Field.PRACTICE);
        Integer genericSelf = firstColumn(columns, Field.SELF);
        Integer genericControl = firstColumn(columns, Field.CONTROL);

        List<CurriculumPlanItemRequest> items = new ArrayList<>();
        String currentBlock = "";
        String currentPart = "";
        for (int rowIndex = headerBottom + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            String subject = rawTextAt(sheet, rowIndex, subjectColumn, formatter);
            String index = indexColumn == null ? "" : rawTextAt(sheet, rowIndex, indexColumn, formatter);
            String sectionCandidate = !subject.isBlank() ? subject : (!index.isBlank() ? index : firstNonEmptyBefore(sheet, rowIndex, Math.max(subjectColumn, 0) + 1, formatter, merged));
            if (sectionCandidate.isBlank()) {
                sectionCandidate = firstNonEmptyBefore(sheet, rowIndex, Math.max(subjectColumn, 0) + 1, formatter, merged);
            }
            boolean disciplineRow = isDisciplineIndex(index);

            if (!disciplineRow) {
                if (looksLikeSection(sectionCandidate)) {
                    String[] ctx = applySectionContext(cleanSectionName(sectionCandidate), currentBlock, currentPart);
                    currentBlock = ctx[0];
                    currentPart = ctx[1];
                }
                continue;
            }
            if (subject.isBlank() || looksLikeSection(subject)) {
                continue;
            }

            String department = departmentColumn == null
                    ? ""
                    : textAt(sheet, rowIndex, departmentColumn, formatter, merged);
            String moduleType = composeModule(currentBlock, currentPart);

            Map<Integer, SemesterBlock> blocks = new TreeMap<>();
            for (ColumnInfo column : blockColumns) {
                String raw = textAt(sheet, rowIndex, column.index(), formatter, merged);
                if (raw.isBlank()) continue;
                int value = number(raw, 0);
                SemesterBlock block = blocks.computeIfAbsent(column.semester(), key -> new SemesterBlock());
                block.hasData = true;
                switch (column.field()) {
                    case CREDITS -> block.credits = value;
                    case LECTURE -> block.lecture = value;
                    case LAB -> block.lab = value;
                    case PRACTICE -> block.practice = value;
                    case SELF -> block.self = value;
                    case CONTROL -> block.control = value;
                    default -> {
                    }
                }
            }

            Map<Integer, String> assessments = new TreeMap<>();
            for (ColumnInfo column : assessmentColumns) {
                String raw = textAt(sheet, rowIndex, column.index(), formatter, merged);
                if (raw.isBlank()) continue;
                for (Integer semester : parseSemesterCell(raw)) {
                    assessments.merge(semester, column.assessmentForm(), (left, right) ->
                            left.contains(right) ? left : left + ", " + right);
                }
            }

            if (blocks.isEmpty()) {
                int credits = genericNumber(sheet, rowIndex, genericCredits, formatter, merged);
                int total = genericNumber(sheet, rowIndex, genericTotal, formatter, merged);
                int lecture = genericNumber(sheet, rowIndex, genericLecture, formatter, merged);
                int lab = genericNumber(sheet, rowIndex, genericLab, formatter, merged);
                int practice = genericNumber(sheet, rowIndex, genericPractice, formatter, merged);
                int self = genericNumber(sheet, rowIndex, genericSelf, formatter, merged);
                int control = genericNumber(sheet, rowIndex, genericControl, formatter, merged);
                int semester = assessments.keySet().stream().findFirst().orElse(1);
                items.add(new CurriculumPlanItemRequest(
                        index, subject, department, semester, moduleType,
                        credits, total, lecture, practice, lab, self, control,
                        assessments.getOrDefault(semester, "")
                ));
                continue;
            }

            for (Map.Entry<Integer, SemesterBlock> entry : blocks.entrySet()) {
                SemesterBlock block = entry.getValue();
                int computedTotal = block.lecture + block.lab + block.practice + block.self + block.control;
                int total = computedTotal > 0
                        ? computedTotal
                        : genericNumber(sheet, rowIndex, genericTotal, formatter, merged);
                int credits = block.credits > 0
                        ? block.credits
                        : (blocks.size() == 1
                        ? genericNumber(sheet, rowIndex, genericCredits, formatter, merged)
                        : Math.max(0, Math.round(total / 36f)));
                if (credits == 0 && total == 0 && !block.hasData) continue;
                items.add(new CurriculumPlanItemRequest(
                        index, subject, department, entry.getKey(), moduleType,
                        credits, total, block.lecture, block.practice, block.lab,
                        block.self, block.control, assessments.getOrDefault(entry.getKey(), "")
                ));
            }
        }
        return items;
    }

    private List<CurriculumPlanItemRequest> parseGenericRows(Sheet sheet, DataFormatter formatter,
                                                             Map<String, String> merged, int headerBottom,
                                                             List<ColumnInfo> columns) {
        Map<Field, Integer> mapping = new HashMap<>();
        for (ColumnInfo column : columns) {
            if (column.field() != null && column.field() != Field.ASSESSMENT_FORM) {
                mapping.putIfAbsent(column.field(), column.index());
            } else if (column.field() == Field.ASSESSMENT_FORM && column.assessmentForm() == null) {
                mapping.putIfAbsent(Field.ASSESSMENT_FORM, column.index());
            }
        }
        Integer subjectColumn = mapping.get(Field.SUBJECT);
        if (subjectColumn == null) {
            return List.of();
        }

        Integer indexColumn = mapping.get(Field.INDEX);
        Integer moduleColumn = mapping.get(Field.MODULE);
        List<CurriculumPlanItemRequest> items = new ArrayList<>();
        String currentBlock = "";
        String currentPart = "";
        for (int rowIndex = headerBottom + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            String subject = rawTextAt(sheet, rowIndex, subjectColumn, formatter);
            String index = indexColumn == null ? "" : rawTextAt(sheet, rowIndex, indexColumn, formatter);
            String module = moduleColumn == null ? "" : textAt(sheet, rowIndex, moduleColumn, formatter, merged);
            String sectionCandidate = !subject.isBlank() ? subject : (!index.isBlank() ? index : (!module.isBlank() ? module : firstNonEmptyBefore(sheet, rowIndex, subjectColumn, formatter, merged)));
            boolean disciplineRow = isDisciplineIndex(index);

            if (!disciplineRow) {
                if (looksLikeSection(sectionCandidate)) {
                    String[] ctx = applySectionContext(cleanSectionName(sectionCandidate), currentBlock, currentPart);
                    currentBlock = ctx[0];
                    currentPart = ctx[1];
                }
                continue;
            }
            if (subject.isBlank()) continue;

            String resolvedModule = !module.isBlank() ? module : composeModule(currentBlock, currentPart);
            items.add(new CurriculumPlanItemRequest(
                    index,
                    subject,
                    genericText(sheet, rowIndex, mapping.get(Field.DEPARTMENT), formatter, merged),
                    genericNumberOrNull(sheet, rowIndex, mapping.get(Field.SEMESTER), formatter, merged),
                    resolvedModule,
                    genericNumber(sheet, rowIndex, mapping.get(Field.CREDITS), formatter, merged),
                    genericNumber(sheet, rowIndex, mapping.get(Field.TOTAL_HOURS), formatter, merged),
                    genericNumber(sheet, rowIndex, mapping.get(Field.LECTURE), formatter, merged),
                    genericNumber(sheet, rowIndex, mapping.get(Field.PRACTICE), formatter, merged),
                    genericNumber(sheet, rowIndex, mapping.get(Field.LAB), formatter, merged),
                    genericNumber(sheet, rowIndex, mapping.get(Field.SELF), formatter, merged),
                    genericNumber(sheet, rowIndex, mapping.get(Field.CONTROL), formatter, merged),
                    genericText(sheet, rowIndex, mapping.get(Field.ASSESSMENT_FORM), formatter, merged)
            ));
        }
        return items;
    }

    private boolean isDisciplineIndex(String index) {
        if (index == null || index.isBlank()) return false;
        String normalized = normalize(index);
        // valid discipline index: contains Б1/Б2/Б3/ФТД and digits/dots; excludes pure section labels
        if (looksLikeSection(index) && !normalized.matches(".*(б1|б2|б3|фтд).*\\d.*")) {
            return false;
        }
        return normalized.matches(".*(б1|б2|б3|фтд).*");
    }

    private String[] applySectionContext(String section, String currentBlock, String currentPart) {
        String normalized = normalize(section);
        if (normalized.startsWith("блок")) {
            return new String[] { section, "" };
        }
        if (normalized.startsWith("фтд") || normalized.startsWith("факультатив")) {
            if (currentBlock.isBlank() || normalize(currentBlock).startsWith("блок") || normalize(currentBlock).startsWith("фтд")) {
                return new String[] { "ФТД.Факультативы", "" };
            }
        }
        if (normalized.contains("обязательнаячасть")) {
            return new String[] { currentBlock, "Обязательная часть" };
        }
        if (normalized.contains("вариативнаячасть") || normalized.contains("частьформируемая")) {
            return new String[] { currentBlock, "Вариативная часть" };
        }
        if (normalized.contains("практик") && !normalized.startsWith("блок")) {
            return new String[] { currentBlock, section };
        }
        return new String[] { currentBlock, currentPart };
    }

    private String composeModule(String block, String part) {
        String b = block == null ? "" : block.trim();
        String p = part == null ? "" : part.trim();
        if (!b.isBlank() && !p.isBlank()) return b + " / " + p;
        if (!b.isBlank()) return b;
        if (!p.isBlank()) return p;
        return "";
    }

    private boolean looksLikeSection(String subject) {
        if (subject == null || subject.isBlank()) return false;
        String normalized = normalize(subject);
        if (normalized.isBlank()) return false;
        if (normalized.matches(".*(б1|б2|б3|фтд).*\\d.*") && normalized.contains(".")) {
            // likely an index like Б1.О.01
            return false;
        }
        return normalized.startsWith("блок")
                || normalized.equals("обязательнаячасть")
                || normalized.equals("вариативнаячасть")
                || normalized.contains("частьформируемая")
                || (normalized.startsWith("фтд") && !normalized.matches(".*фтд.*[вo].*\\d.*"))
                || normalized.startsWith("факультатив")
                || normalized.contains("государственнаяитоговая")
                || normalized.contains("итоговаягосударственная")
                || normalized.contains("итоговаяаттестация");
    }

    private String cleanSectionName(String value) {
        if (value == null) return "";
        return value
                .replace("_x000D_", " ")
                .replaceAll("\s+", " ")
                .trim();
    }

    private String firstNonEmptyBefore(Sheet sheet, int rowIndex, int column, DataFormatter formatter,
                                       Map<String, String> merged) {
        for (int col = 0; col < column; col++) {
            String text = textAt(sheet, rowIndex, col, formatter, merged);
            if (!text.isBlank()) return text;
        }
        return "";
    }

    private Integer firstColumn(List<ColumnInfo> columns, Field field) {
        for (ColumnInfo column : columns) {
            if (column.field() == field) return column.index();
        }
        return null;
    }

    private int genericNumber(Sheet sheet, int row, Integer column, DataFormatter formatter,
                              Map<String, String> merged) {
        return number(genericText(sheet, row, column, formatter, merged), 0);
    }

    private Integer genericNumberOrNull(Sheet sheet, int row, Integer column, DataFormatter formatter,
                                        Map<String, String> merged) {
        return number(genericText(sheet, row, column, formatter, merged), null);
    }

    private String genericText(Sheet sheet, int row, Integer column, DataFormatter formatter,
                               Map<String, String> merged) {
        return column == null ? "" : textAt(sheet, row, column, formatter, merged);
    }

    private Set<Integer> parseSemesterCell(String raw) {
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isBlank()) return Set.of();
        if (digits.length() == 1) {
            return Set.of(Integer.parseInt(digits));
        }
        if (digits.length() == 2) {
            int first = digits.charAt(0) - '0';
            int second = digits.charAt(1) - '0';
            if (first >= 1 && first <= 9 && second >= 1 && second <= 9) {
                return Set.of(first, second);
            }
        }
        try {
            return Set.of(Integer.parseInt(digits));
        } catch (NumberFormatException exception) {
            return Set.of();
        }
    }

    private List<CellText> rowTexts(Sheet sheet, int rowIndex, int maxColumns, DataFormatter formatter,
                                    Map<String, String> merged) {
        List<CellText> result = new ArrayList<>();
        for (int column = 0; column < maxColumns; column++) {
            String text = textAt(sheet, rowIndex, column, formatter, merged);
            if (!text.isBlank()) {
                result.add(new CellText(column, text.trim()));
            }
        }
        return result;
    }

    private String textAt(Sheet sheet, int rowIndex, int column, DataFormatter formatter,
                          Map<String, String> merged) {
        String text = rawTextAt(sheet, rowIndex, column, formatter);
        if (text.isBlank()) {
            text = merged.getOrDefault(key(rowIndex, column), "");
        }
        return text == null ? "" : text.trim();
    }

    private String rawTextAt(Sheet sheet, int rowIndex, int column, DataFormatter formatter) {
        Row row = sheet.getRow(rowIndex);
        Cell cell = row == null ? null : row.getCell(column);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private Map<String, String> mergedValues(Sheet sheet, DataFormatter formatter) {
        Map<String, String> merged = new HashMap<>();
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            Row firstRow = sheet.getRow(region.getFirstRow());
            Cell firstCell = firstRow == null ? null : firstRow.getCell(region.getFirstColumn());
            String value = firstCell == null ? "" : formatter.formatCellValue(firstCell).trim();
            if (value.isBlank()) continue;
            int lastRow = Math.min(region.getLastRow(), region.getFirstRow() + 500);
            for (int row = region.getFirstRow(); row <= lastRow; row++) {
                for (int column = region.getFirstColumn(); column <= region.getLastColumn(); column++) {
                    merged.putIfAbsent(key(row, column), value);
                }
            }
        }
        return merged;
    }

    private String key(int row, int column) {
        return row + ":" + column;
    }

    private int maxColumns(Sheet sheet) {
        int max = 0;
        for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row != null && row.getLastCellNum() > max) {
                max = row.getLastCellNum();
            }
        }
        for (CellRangeAddress region : sheet.getMergedRegions()) {
            max = Math.max(max, region.getLastColumn() + 1);
        }
        return max;
    }

    private int maxColumnsInRows(Sheet sheet, int firstRow, int lastRow) {
        int max = 0;
        for (int row = firstRow; row <= lastRow; row++) {
            Row sheetRow = sheet.getRow(row);
            if (sheetRow != null && sheetRow.getLastCellNum() > max) {
                max = sheetRow.getLastCellNum();
            }
        }
        return max;
    }

    private String normalizeEducationForm(String value) {
        String normalized = normalize(value);
        if (normalized.contains("очно") && normalized.contains("заоч")) return "Очно-заочная";
        if (normalized.contains("заоч")) return "Заочная";
        if (normalized.contains("очно") || normalized.contains("очн")) return "Очная";
        return value == null ? "" : value.trim();
    }

    private String afterColon(String text) {
        if (text == null) return null;
        int index = Math.max(text.indexOf(':'), text.indexOf('：'));
        if (index < 0 || index == text.length() - 1) return null;
        String value = text.substring(index + 1).trim();
        return value.isBlank() ? null : value;
    }

    private boolean hasLetters(String value) {
        if (value == null) return false;
        for (int index = 0; index < value.length(); index++) {
            if (Character.isLetter(value.charAt(index))) return true;
        }
        return false;
    }

    private String cleanName(String value) {
        if (value == null) return null;
        String cleaned = value
                .replace("_x000D_", " ")
                .replaceAll("^[\\s:–—\\-]+", "")
                .replaceAll("[\\s_]+$", "")
                .replaceAll("^[\"'«]+|[\"'»]+$", "")
                .trim();
        return cleaned.isBlank() ? null : cleaned;
    }

    private Integer number(String value, Integer fallback) {
        if (value == null || value.isBlank()) return fallback;
        String normalized = value.replace('\u00A0', ' ')
                .replace("\u00A0", "")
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
        return value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replace("_x000d_", "")
                .replaceAll("[^a-zа-яё0-9]", "");
    }

    private enum Field {
        INDEX, SUBJECT, DEPARTMENT, SEMESTER, CREDITS, TOTAL_HOURS,
        LECTURE, LAB, PRACTICE, SELF, CONTROL, MODULE, ASSESSMENT_FORM
    }

    private static final class ColumnInfo {
        private final int index;
        private final Field field;
        private final String assessmentForm;
        private Integer semester;

        private ColumnInfo(int index, Field field, String assessmentForm, Integer semester) {
            this.index = index;
            this.field = field;
            this.assessmentForm = assessmentForm;
            this.semester = semester;
        }

        private int index() { return index; }
        private Field field() { return field; }
        private String assessmentForm() { return assessmentForm; }
        private Integer semester() { return semester; }
        private void setSemester(Integer semester) { this.semester = semester; }
    }

    private static final class SemesterBlock {
        private int credits;
        private int lecture;
        private int lab;
        private int practice;
        private int self;
        private int control;
        private boolean hasData;
    }

    private record CellText(int column, String text) {
    }

    private record TitleData(
            String directionCode,
            String directionName,
            String profile,
            String educationForm,
            Integer year,
            String level
    ) {
    }
}
