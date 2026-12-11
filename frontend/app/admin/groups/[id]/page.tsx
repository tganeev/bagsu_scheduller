"use client";

import { useMemo, useState, type ReactNode } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { adminApi } from "@/lib/adminApi";
import { assessmentBadgeClass, moduleBadgeClass, pluralRu } from "@/lib/curriculum";
import { useColumnSettings } from "@/lib/useColumnSettings";
import type {
  GroupPlanItemProgress,
  GroupProgressDetail,
  GroupProgressPayload,
  GroupProgressPeriod,
} from "@/types/groups";
import DoubleProgressBar from "@/components/groups/DoubleProgressBar";
import GroupModal from "@/components/groups/GroupModal";
import MultiSelect from "@/components/curriculum/MultiSelect";
import ColumnSettings from "@/components/ui/ColumnSettings";

const PLAN_COLUMNS = [
  { key: "index", label: "Индекс" },
  { key: "subject", label: "Дисциплина" },
  { key: "department", label: "Кафедра" },
  { key: "module", label: "Модуль" },
  { key: "credits", label: "З.е." },
  { key: "totalHours", label: "Всего часов" },
  { key: "lectureHours", label: "Лекции" },
  { key: "practiceHours", label: "Практика" },
  { key: "selfStudyHours", label: "Самост." },
  { key: "controlHours", label: "Контроль" },
  { key: "assessmentForm", label: "Форма контроля" },
  { key: "execution", label: "Выполнение" },
] as const;

type PlanColumnKey = (typeof PLAN_COLUMNS)[number]["key"];

const NUMERIC_COLUMNS = new Set<PlanColumnKey>([
  "credits",
  "totalHours",
  "lectureHours",
  "practiceHours",
  "selfStudyHours",
  "controlHours",
]);

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

function toPeriod(item: GroupPlanItemProgress): GroupProgressPeriod {
  return {
    plannedHours: item.plannedHours,
    actualHours: item.actualHours,
    totalPlanHours: item.totalHours,
    plannedPercent: item.plannedPercent,
    actualPercent: item.actualPercent,
    executionPercent: item.executionPercent,
  };
}

function renderCell(key: PlanColumnKey, item: GroupPlanItemProgress): ReactNode {
  switch (key) {
    case "index":
      return (
        <span className="font-mono text-xs whitespace-nowrap">{item.index || "—"}</span>
      );
    case "subject":
      return <span className="font-medium">{item.subjectName}</span>;
    case "department":
      return (
        <span className="block max-w-[200px] text-[13px] text-[#6b7280]">
          {item.department || "—"}
        </span>
      );
    case "module":
      return (
        <span
          className={`inline-block rounded-xl px-2.5 py-[3px] text-xs whitespace-nowrap ${moduleBadgeClass(item.moduleType)}`}
        >
          {item.moduleType}
        </span>
      );
    case "credits":
      return item.credits;
    case "totalHours":
      return item.totalHours;
    case "lectureHours":
      return item.lectureHours;
    case "practiceHours":
      return item.practiceHours + item.labHours;
    case "selfStudyHours":
      return item.selfStudyHours;
    case "controlHours":
      return item.controlHours;
    case "assessmentForm":
      return (
        <span
          className={`inline-block rounded-xl px-2.5 py-[3px] text-xs whitespace-nowrap ${assessmentBadgeClass(item.assessmentForm)}`}
        >
          {item.assessmentForm}
        </span>
      );
    case "execution":
      if (item.plannedHours === 0) {
        return <span className="text-xs text-[#9ca3af]">— не начат</span>;
      }
      return (
        <div className="flex min-w-[180px] items-center gap-2">
          <DoubleProgressBar period={toPeriod(item)} showPercent={false} />
          <span className="text-xs whitespace-nowrap tabular-nums text-[#6b7280]">
            {item.actualHours} / {item.plannedHours} ч.
          </span>
        </div>
      );
    default:
      return null;
  }
}

interface ProgressCardProps {
  label: string;
  period: GroupProgressPeriod | null;
  hint: string;
  empty: string;
}

function ProgressCard({ label, period, hint, empty }: ProgressCardProps) {
  return (
    <div className="rounded-[10px] border border-[#e5e7eb] bg-white p-4 shadow-sm">
      <div className="text-xs font-medium text-[#6b7280]">{label}</div>
      <div className="mt-1.5 text-2xl font-bold tabular-nums text-[#1f2937]">
        {period ? `${period.executionPercent}%` : "—"}
      </div>
      {period ? (
        <DoubleProgressBar period={period} size="lg" showPercent={false} />
      ) : (
        <div className="mt-2 rounded-md border border-dashed border-[#e5e7eb] px-3 py-2 text-xs text-[#9ca3af]">
          {empty}
        </div>
      )}
      <div className="mt-2 text-[11px] text-[#6b7280]">
        {period
          ? `${hint} · факт ${period.actualHours} из плана ${period.plannedHours} ч.`
          : hint}
      </div>
    </div>
  );
}

export default function GroupDetailPage() {
  const params = useParams<{ id: string }>();
  const groupId = typeof params?.id === "string" ? params.id : "";
  const queryClient = useQueryClient();
  const [courseSelection, setCourseSelection] = useState<string[]>([]);
  const [semesterSelection, setSemesterSelection] = useState<string[] | null>(null);
  const [columns, setColumns] = useColumnSettings("group-plan-columns", PLAN_COLUMNS);
  const [modalOpen, setModalOpen] = useState(false);
  const [formError, setFormError] = useState("");
  const [notice, setNotice] = useState("");
  const [actionError, setActionError] = useState("");

  const groupQuery = useQuery({
    queryKey: ["admin", "group", groupId],
    queryFn: () => adminApi.getGroupProgress(groupId),
    enabled: Boolean(groupId),
  });
  const plansQuery = useQuery({
    queryKey: ["admin", "curriculum-plans"],
    queryFn: adminApi.getCurriculumPlans,
  });

  const group = groupQuery.data;
  const items = useMemo(() => group?.items ?? [], [group]);
  const allSemesters = useMemo(
    () =>
      Array.from(new Set(items.map((item) => item.semester))).sort(
        (left, right) => left - right,
      ),
    [items],
  );
  const allCourses = useMemo(
    () =>
      Array.from(new Set(allSemesters.map((semester) => Math.ceil(semester / 2)))).sort(
        (left, right) => left - right,
      ),
    [allSemesters],
  );

  const defaultCourse = group?.course && allCourses.includes(group.course)
    ? group.course
    : (allCourses[0] ?? null);
  const activeCourses =
    courseSelection.length > 0
      ? courseSelection.map(Number).filter((course) => allCourses.includes(course))
      : (defaultCourse ? [defaultCourse] : allCourses);
  const availableSemesters = allSemesters.filter((semester) =>
    activeCourses.includes(Math.ceil(semester / 2)),
  );
  const defaultSemester = group?.currentSemester && availableSemesters.includes(group.currentSemester)
    ? group.currentSemester
    : (availableSemesters[0] ?? null);
  const selectedSemesters =
    semesterSelection === null
      ? (defaultSemester ? [defaultSemester] : availableSemesters)
      : semesterSelection
          .map(Number)
          .filter((semester) => availableSemesters.includes(semester));
  const filteredItems = items.filter((item) =>
    selectedSemesters.includes(item.semester),
  );

  const totals = filteredItems.reduce(
    (accumulator, item) => ({
      count: accumulator.count + 1,
      credits: accumulator.credits + item.credits,
      totalHours: accumulator.totalHours + item.totalHours,
      plannedHours: accumulator.plannedHours + item.plannedHours,
      actualHours: accumulator.actualHours + item.actualHours,
    }),
    {
      count: 0,
      credits: 0,
      totalHours: 0,
      plannedHours: 0,
      actualHours: 0,
    },
  );
  const totalExecution = totals.plannedHours
    ? Math.round((totals.actualHours / totals.plannedHours) * 100)
    : 0;

  const saveMutation = useMutation({
    mutationFn: (payload: GroupProgressPayload) =>
      adminApi.updateGroupProgress(groupId, payload),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["admin", "group", groupId] });
      await queryClient.invalidateQueries({ queryKey: ["admin", "groups"] });
      setModalOpen(false);
      setFormError("");
      setNotice("Изменения сохранены.");
    },
    onError: (error) => setFormError(messageOf(error, "Не удалось сохранить группу")),
  });

  const promoteMutation = useMutation({
    mutationFn: () => adminApi.promoteGroup(groupId),
    onSuccess: async (result) => {
      queryClient.setQueryData(["admin", "group", groupId], result);
      await queryClient.invalidateQueries({ queryKey: ["admin", "groups"] });
      setActionError("");
      setNotice(`Группа переведена на ${result.course} курс: ${result.name}.`);
    },
    onError: (error) => {
      setNotice("");
      setActionError(messageOf(error, "Не удалось перевести группу"));
    },
  });

  const openEdit = () => {
    setFormError("");
    setModalOpen(true);
  };

  const handlePromote = () => {
    if (!group?.canPromote) return;
    if (
      window.confirm(
        `Перевести группу ${group.name} на ${group.course + 1} курс? Название группы изменится автоматически.`,
      )
    ) {
      setNotice("");
      setActionError("");
      promoteMutation.mutate();
    }
  };

  const handleCourseChange = (next: string[]) => {
    setCourseSelection(next);
    const nextCourses = next.map(Number);
    const nextAvailable = allSemesters.filter((semester) =>
      nextCourses.includes(Math.ceil(semester / 2)),
    );
    setSemesterSelection((current) =>
      current === null
        ? null
        : current.filter((semester) => nextAvailable.includes(Number(semester))),
    );
  };

  if (!groupId) {
    return (
      <div className="min-h-[calc(100vh-64px)] bg-[#f3f4f6] p-6 text-sm text-red-600">
        Группа не найдена.
      </div>
    );
  }

  if (groupQuery.isPending) {
    return (
      <div className="min-h-[calc(100vh-64px)] bg-[#f3f4f6] p-6">
        <div className="mx-auto max-w-[1200px] rounded-[10px] border border-[#e5e7eb] bg-white px-8 py-10 text-center text-sm text-[#6b7280]">
          Загрузка группы…
        </div>
      </div>
    );
  }

  if (groupQuery.isError || !group) {
    return (
      <div className="min-h-[calc(100vh-64px)] bg-[#f3f4f6] p-6">
        <div className="mx-auto max-w-[1200px] rounded-[10px] border border-red-200 bg-white px-8 py-10 text-center text-sm text-red-600">
          {messageOf(groupQuery.error, "Не удалось загрузить группу")}
        </div>
      </div>
    );
  }

  const planScope = [
    group.planProfile || "Профиль не указан",
    group.planEducationForm ? `${group.planEducationForm} форма обучения` : "Форма обучения не указана",
    group.planYear ? `набор ${group.planYear} года` : "год набора не указан",
  ].join(" · ");
  const visibleColumns = columns.order.filter((key) =>
    columns.visible.includes(key),
  );
  const selectedCourseValues = activeCourses.map(String);

  return (
    <div className="min-h-[calc(100vh-64px)] bg-[#f3f4f6] p-4 md:p-6">
      <div className="mx-auto max-w-[1200px] space-y-4">
        <nav className="flex items-center gap-2 text-sm text-[#6b7280]">
          <Link href="/admin/groups" className="text-[#2563eb] hover:underline">
            Группы
          </Link>
          <span>/</span>
          <span className="text-[#1f2937]">{group.name}</span>
        </nav>

        <header className="rounded-[10px] border border-[#e5e7eb] bg-white px-5 py-5 shadow-sm md:px-6">
          <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
            <div>
              <h1 className="text-xl font-bold text-[#1f2937]">Группа {group.name}</h1>
              <p className="mt-1 text-[13px] text-[#6b7280]">{group.faculty}</p>
              <div className="mt-2.5 flex flex-wrap gap-2 text-xs">
                <span className="rounded-md bg-[#eff6ff] px-2.5 py-1 text-[#2563eb]">
                  {group.course} курс
                </span>
                <span className="rounded-md bg-[#f3f4f6] px-2.5 py-1 text-[#4b5563]">
                  {group.studyForm || "Форма не указана"}
                </span>
                <span className="rounded-md bg-[#f3f4f6] px-2.5 py-1 text-[#4b5563]">
                  {group.curriculumPlanId
                    ? `${group.planCode ? `${group.planCode} · ` : ""}${group.planName ?? "Учебный план"}`
                    : "Учебный план не назначен"}
                </span>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={openEdit}
                className="rounded-lg border border-[#e5e7eb] bg-white px-3.5 py-[7px] text-sm text-[#374151] hover:bg-[#f9fafb]"
              >
                Изменить группу
              </button>
              <button
                type="button"
                onClick={openEdit}
                className="rounded-lg border border-[#3b82f6] bg-[#3b82f6] px-3.5 py-[7px] text-sm font-medium text-white hover:bg-[#2563eb]"
              >
                Изменить план
              </button>
              <button
                type="button"
                onClick={handlePromote}
                disabled={!group.canPromote || promoteMutation.isPending}
                title={
                  group.canPromote
                    ? "Перевести группу на следующий курс"
                    : "Доступно при выполнении плана учебного года не менее 95%"
                }
                className="rounded-lg border border-[#10b981] bg-white px-3.5 py-[7px] text-sm font-medium text-[#047857] hover:bg-[#ecfdf5] disabled:cursor-not-allowed disabled:border-[#e5e7eb] disabled:text-[#9ca3af] disabled:hover:bg-white"
              >
                {promoteMutation.isPending ? "Перевод…" : "Перевести на следующий курс"}
              </button>
            </div>
          </div>

          {!group.canPromote ? (
            <p className="mt-3 text-xs text-[#9ca3af]">
              Перевод доступен, когда план учебного года выполнен не менее чем на 95%.
            </p>
          ) : null}

          {notice ? (
            <div className="mt-3 rounded-md border border-green-200 bg-green-50 p-3 text-sm text-green-700">
              {notice}
            </div>
          ) : null}
          {actionError ? (
            <div className="mt-3 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
              {actionError}
            </div>
          ) : null}
        </header>

        <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-4">
          <ProgressCard
            label="За текущую неделю"
            period={group.curriculumPlanId && group.week.plannedHours > 0 ? group.week : null}
            hint="Пн–Вс"
            empty={group.curriculumPlanId ? "На текущую неделю нет запланированных пар" : "Учебный план не назначен"}
          />
          <ProgressCard
            label="За текущий семестр"
            period={group.curriculumPlanId ? group.semester : null}
            hint="Текущий семестр"
            empty="Учебный план не назначен"
          />
          <ProgressCard
            label="За текущий учебный год"
            period={group.curriculumPlanId ? group.year : null}
            hint={`${group.course}-й курс`}
            empty="Учебный план не назначен"
          />
          <ProgressCard
            label="За весь учебный план"
            period={group.curriculumPlanId ? group.total : null}
            hint="Вся программа"
            empty="Учебный план не назначен"
          />
        </div>

        {group.curriculumPlanId ? (
          <article className="overflow-hidden rounded-[10px] border border-[#e5e7eb] bg-white shadow-sm">
            <div className="flex flex-col gap-4 border-b border-[#e5e7eb] px-5 py-4 lg:flex-row lg:items-start lg:justify-between md:px-6">
              <div className="min-w-0">
                <span className="inline-block rounded-lg border border-[#e5e7eb] bg-white px-3 py-1 text-xs font-bold">
                  {group.planCode || "УП"}
                </span>
                <div className="mt-2.5 text-lg leading-tight font-bold text-[#1f2937]">
                  {group.planName ?? "Учебный план"} · группа {group.name}
                </div>
                <div className="mt-1 text-[13px] text-[#6b7280]">{planScope}</div>
              </div>
              <div className="flex shrink-0 flex-wrap gap-x-5 gap-y-3">
                <div>
                  <div className="text-lg font-bold tabular-nums">{totals.count}</div>
                  <div className="text-[11px] text-[#6b7280]">
                    {pluralRu(totals.count, ["дисциплина", "дисциплины", "дисциплин"])}
                  </div>
                </div>
                <div>
                  <div className="text-lg font-bold tabular-nums">{totals.credits}</div>
                  <div className="text-[11px] text-[#6b7280]">з.е.</div>
                </div>
                <div>
                  <div className="text-lg font-bold tabular-nums">{totals.totalHours}</div>
                  <div className="text-[11px] text-[#6b7280]">часов</div>
                </div>
                <div>
                  <div className="text-lg font-bold tabular-nums">
                    {totals.actualHours} / {totals.plannedHours}
                  </div>
                  <div className="text-[11px] text-[#6b7280]">факт / план, ч.</div>
                </div>
                <div>
                  <div className="text-lg font-bold tabular-nums">{totalExecution}%</div>
                  <div className="text-[11px] text-[#6b7280]">выполнено</div>
                </div>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2 border-b border-[#e5e7eb] px-5 py-3 md:px-6">
              <MultiSelect
                label="Курс"
                options={allCourses.map((course) => ({
                  value: String(course),
                  label: `${course} курс`,
                }))}
                selected={selectedCourseValues}
                onChange={handleCourseChange}
              />
              <MultiSelect
                label="Семестр"
                options={availableSemesters.map((semester) => ({
                  value: String(semester),
                  label: `${semester} семестр`,
                }))}
                selected={selectedSemesters.map(String)}
                onChange={(next) => setSemesterSelection(next)}
              />
              <span className="flex-1" />
              <ColumnSettings
                columns={PLAN_COLUMNS}
                settings={columns}
                onChange={setColumns}
              />
            </div>

            {filteredItems.length === 0 ? (
              <div className="px-8 py-10 text-center text-sm text-[#6b7280]">
                Ни один курс или семестр не выбран — выберите хотя бы одно значение в
                фильтрах.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full min-w-[900px] border-collapse text-left text-sm">
                  <thead>
                    <tr>
                      {visibleColumns.map((key) => (
                        <th
                          key={key}
                          className="border-b border-[#e5e7eb] bg-[#f9fafb] px-3.5 py-3 text-xs font-medium whitespace-nowrap text-[#6b7280]"
                        >
                          {PLAN_COLUMNS.find((column) => column.key === key)?.label}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {filteredItems.map((item) => (
                      <tr
                        key={item.id}
                        className="border-b border-[#e5e7eb] transition-colors even:bg-[#f9fafb] last:border-b-0 hover:bg-[#eff6ff]"
                      >
                        {visibleColumns.map((key) => (
                          <td
                            key={key}
                            className={`px-3.5 py-3 align-middle text-[#1f2937] ${
                              NUMERIC_COLUMNS.has(key) ? "text-center tabular-nums" : ""
                            }`}
                          >
                            {renderCell(key, item)}
                          </td>
                        ))}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <div className="flex gap-3 border-t border-[#e5e7eb] bg-white px-5 pt-3.5 pb-4 md:px-6">
              <div className="flex-1 rounded-lg border border-[#e5e7eb] bg-[#f9fafb] px-4 py-3">
                <div className="text-lg font-bold tabular-nums">{allCourses.length}</div>
                <div className="mt-0.5 text-xs text-[#6b7280]">
                  {pluralRu(allCourses.length, ["курс", "курса", "курсов"])}
                </div>
              </div>
              <div className="flex-1 rounded-lg border border-[#e5e7eb] bg-[#f9fafb] px-4 py-3">
                <div className="text-lg font-bold tabular-nums">{allSemesters.length}</div>
                <div className="mt-0.5 text-xs text-[#6b7280]">
                  {pluralRu(allSemesters.length, ["семестр", "семестра", "семестров"])}
                </div>
              </div>
            </div>
          </article>
        ) : (
          <article className="rounded-[10px] border border-dashed border-[#d1d5db] bg-white px-8 py-12 text-center shadow-sm">
            <div className="text-base font-semibold text-[#1f2937]">
              Учебный план не назначен
            </div>
            <p className="mt-1 text-sm text-[#6b7280]">
              Назначьте группе учебный план, чтобы видеть дисциплины и прогресс.
            </p>
            <button
              type="button"
              onClick={openEdit}
              className="mt-4 rounded-lg bg-[#3b82f6] px-4 py-2 text-sm font-medium text-white hover:bg-[#2563eb]"
            >
              Назначить план
            </button>
          </article>
        )}
      </div>

      {modalOpen ? (
        <GroupModal
          key={group.id}
          mode="edit"
          group={group as GroupProgressDetail}
          plans={plansQuery.data ?? []}
          onClose={() => {
            setModalOpen(false);
            setFormError("");
          }}
          onSubmit={(payload) => {
            setFormError("");
            saveMutation.mutate(payload);
          }}
          isSaving={saveMutation.isPending}
          error={formError}
        />
      ) : null}
    </div>
  );
}
