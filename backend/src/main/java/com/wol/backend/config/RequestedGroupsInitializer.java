package com.wol.backend.config;

import com.wol.backend.entity.CurriculumPlan;
import com.wol.backend.entity.Group;
import com.wol.backend.repository.CurriculumPlanRepository;
import com.wol.backend.repository.GroupRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
@Order(org.springframework.core.Ordered.LOWEST_PRECEDENCE)
public class RequestedGroupsInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RequestedGroupsInitializer.class);

    private record Spec(String name, String faculty, int course, String studyForm, String educationLevel,
                        String directionCode, String directionName) {}

    private static final String GMU_ECON_FACULTY = "Факультет государственного и муниципального управления и экономики";
    private static final String LAW_FACULTY = "Юридический факультет";

    private record PlanSpec(String directionCode, String directionName, String profile,
                             String educationForm, String level, Integer year) {}

    private static final List<Spec> SPECS = List.of(
            new Spec("ЗМм-21-1", GMU_ECON_FACULTY, 2, "Заочная", "MASTER", "38.04.04", "Государственное и муниципальное управление"),
            new Spec("ЗЭм-21-2", GMU_ECON_FACULTY, 2, "Заочная", "MASTER", "38.04.01", "Экономика"),
            new Spec("ЗЮб-31-1", LAW_FACULTY, 3, "Заочная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ЗЮб-31-2", LAW_FACULTY, 3, "Заочная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ЗЮб-32-2", LAW_FACULTY, 3, "Заочная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ЗЮм-11-1", LAW_FACULTY, 1, "Заочная", "MASTER", "40.04.01", "Юриспруденция"),
            new Spec("ЗЮм-11-2", LAW_FACULTY, 1, "Заочная", "MASTER", "40.04.01", "Юриспруденция"),
            new Spec("ОГБ-11-3", GMU_ECON_FACULTY, 1, "Очная", "BACHELOR", "38.03.04", "Государственное и муниципальное управление"),
            new Spec("ОГБ-21-3", GMU_ECON_FACULTY, 2, "Очная", "BACHELOR", "38.03.04", "Государственное и муниципальное управление"),
            new Spec("ОГБ-31-3", GMU_ECON_FACULTY, 3, "Очная", "BACHELOR", "38.03.04", "Государственное и муниципальное управление"),
            new Spec("ОГБ-41-3", GMU_ECON_FACULTY, 4, "Очная", "BACHELOR", "38.03.04", "Государственное и муниципальное управление"),
            new Spec("ОГБ-42-3", GMU_ECON_FACULTY, 4, "Очная", "BACHELOR", "38.03.04", "Государственное и муниципальное управление"),
            new Spec("ОЭГб-31-3", GMU_ECON_FACULTY, 3, "Очная", "BACHELOR", "38.03.01", "Экономика"),
            new Spec("ОЭГб-32-3", GMU_ECON_FACULTY, 3, "Очная", "BACHELOR", "38.03.01", "Экономика"),
            new Spec("ОЭБ-11-1", GMU_ECON_FACULTY, 1, "Очная", "BACHELOR", "38.03.01", "Экономика"),
            new Spec("ОЭБ-41-1", GMU_ECON_FACULTY, 4, "Очная", "BACHELOR", "38.03.01", "Экономика"),
            new Spec("ОЮБ-11-1", LAW_FACULTY, 1, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-11-2", LAW_FACULTY, 1, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-21-1", LAW_FACULTY, 2, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-21-2", LAW_FACULTY, 2, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-31-1", LAW_FACULTY, 3, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-31-2", LAW_FACULTY, 3, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-41-1", LAW_FACULTY, 4, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮБ-41-2", LAW_FACULTY, 4, "Очная", "BACHELOR", "40.03.01", "Юриспруденция"),
            new Spec("ОЮм-11-2", LAW_FACULTY, 1, "Очная", "MASTER", "40.04.01", "Юриспруденция"),
            new Spec("ОЮм-21-1", LAW_FACULTY, 2, "Очная", "MASTER", "40.04.01", "Юриспруденция")
    );

    private static final List<PlanSpec> PLAN_SPECS = List.of(
            new PlanSpec("38.03.01", "Экономика", "Общий профиль", "Очная", "Бакалавриат", 2026),
            new PlanSpec("38.03.01", "Экономика", "Общий профиль", "Заочная", "Бакалавриат", 2026),
            new PlanSpec("38.04.01", "Экономика", "Общий профиль", "Заочная", "Магистратура", 2026),
            new PlanSpec("38.03.04", "Государственное и муниципальное управление", "Государственная и муниципальная служба", "Очная", "Бакалавриат", 2026),
            new PlanSpec("38.04.04", "Государственное и муниципальное управление", "Государственная и муниципальная служба", "Заочная", "Магистратура", 2026),
            new PlanSpec("40.03.01", "Юриспруденция", "Общий профиль", "Очная", "Бакалавриат", 2026),
            new PlanSpec("40.03.01", "Юриспруденция", "Общий профиль", "Заочная", "Бакалавриат", 2026),
            new PlanSpec("40.04.01", "Юриспруденция", "Общий профиль", "Очная", "Магистратура", 2026),
            new PlanSpec("40.04.01", "Юриспруденция", "Общий профиль", "Заочная", "Магистратура", 2026)
    );

    private final GroupRepository groupRepository;
    private final CurriculumPlanRepository planRepository;

    public RequestedGroupsInitializer(GroupRepository groupRepository, CurriculumPlanRepository planRepository) {
        this.groupRepository = groupRepository;
        this.planRepository = planRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensurePlans();
        List<CurriculumPlan> plans = planRepository.findAll();
        int created = 0;
        int updated = 0;
        int linked = 0;
        for (Spec spec : SPECS) {
            Group group = groupRepository.findByName(spec.name()).orElseGet(Group::new);
            boolean isNew = group.getId() == null;
            group.setName(spec.name());
            group.setFaculty(spec.faculty());
            group.setCourse(spec.course());
            group.setStudyForm(spec.studyForm());
            group.setEducationLevel(spec.educationLevel());
            if (group.getCurriculumPlan() == null) {
                Optional<CurriculumPlan> plan = resolvePlan(plans, spec);
                if (plan.isPresent()) {
                    group.setCurriculumPlan(plan.get());
                    linked++;
                }
            }
            groupRepository.save(group);
            if (isNew) created++; else updated++;
        }
        log.info("Requested groups synchronized: created={}, updated={}, plansLinked={}", created, updated, linked);
    }

    private void ensurePlans() {
        List<CurriculumPlan> existing = planRepository.findAll();
        for (PlanSpec spec : PLAN_SPECS) {
            boolean exists = existing.stream().anyMatch(p -> matchesPlan(p, spec));
            if (exists) continue;
            CurriculumPlan plan = new CurriculumPlan();
            plan.setDirectionCode(spec.directionCode());
            plan.setDirectionName(spec.directionName());
            plan.setProfile(spec.profile());
            plan.setEducationForm(spec.educationForm());
            plan.setLevel(spec.level());
            plan.setYear(spec.year());
            plan.setTotalCredits("Магистратура".equals(spec.level()) ? 120 : 240);
            planRepository.save(plan);
            existing.add(plan);
            log.info("Created curriculum plan stub: {} {} {} {}", spec.directionCode(), spec.directionName(), spec.level(), spec.educationForm());
        }
    }

    private static boolean matchesPlan(CurriculumPlan plan, PlanSpec spec) {
        return eq(plan.getDirectionCode(), spec.directionCode())
                && eq(plan.getDirectionName(), spec.directionName())
                && normalizeLevel(plan.getLevel()).equals(normalizeLevel(spec.level()))
                && (normalize(plan.getEducationForm()).isEmpty() || normalize(plan.getEducationForm()).equals(normalize(spec.educationForm())));
    }

    private Optional<CurriculumPlan> resolvePlan(List<CurriculumPlan> plans, Spec spec) {
        String wantedForm = normalize(spec.studyForm());
        String wantedLevel = normalizeLevel(spec.educationLevel());
        return plans.stream()
                .filter(plan -> eq(plan.getDirectionCode(), spec.directionCode()))
                .filter(plan -> wantedLevel.isEmpty() || normalizeLevel(plan.getLevel()).isEmpty()
                        || wantedLevel.equals(normalizeLevel(plan.getLevel())))
                .sorted(Comparator
                        .comparingInt((CurriculumPlan p) -> formScore(p.getEducationForm(), wantedForm))
                        .thenComparing((CurriculumPlan p) -> p.getYear() == null ? Integer.MIN_VALUE : p.getYear(), Comparator.reverseOrder()))
                .findFirst();
    }

    private static int formScore(String actual, String wanted) {
        String a = normalize(actual);
        if (a.isEmpty()) return 1; // unknown form is acceptable
        return a.equals(wanted) ? 0 : 2;
    }

    private static boolean eq(String a, String b) {
        return normalize(a).equals(normalize(b));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String normalizeLevel(String value) {
        String v = normalize(value);
        if (v.isEmpty()) return "";
        if (v.contains("бакалавр") || v.equals("bachelor")) return "bachelor";
        if (v.contains("магистр") || v.equals("master")) return "master";
        if (v.contains("специал")) return "specialist";
        return v;
    }
}
