"use client";

import { Suspense, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useMutation, useQuery } from "@tanstack/react-query";
import { downloadBlob, scheduleApi } from "@/lib/api";
import { formatWeekRange, shiftWeek } from "@/lib/date";
import { useAuthUser } from "@/lib/authStorage";
import { useCurrentWeek } from "@/lib/useCurrentWeek";
import PublicScheduleView from "@/components/schedule/PublicScheduleView";
import type { ScheduleViewMode } from "@/components/schedule/Toolbar";

const MODES: { value: ScheduleViewMode; label: string }[] = [
  { value: "group", label: "Вид группы" },
  { value: "flow", label: "Вид потока" },
  { value: "faculty", label: "Вид факультета" },
];

const LEVEL_OPTIONS = [
  { value: "", label: "Все уровни" },
  { value: "BACHELOR", label: "Бакалавриат" },
  { value: "MASTER", label: "Магистратура" },
];
const FORM_OPTIONS = [
  { value: "", label: "Все формы" },
  { value: "Очная", label: "Очная" },
  { value: "Заочная", label: "Заочная" },
  { value: "Очно-заочная", label: "Очно-заочная" },
];

function normalizeLevel(v: string | null): string {
  if (!v) return "";
  const u = v.toUpperCase();
  if (u === "BACHELOR" || u === "MASTER") return u;
  if (v === "bachelor") return "BACHELOR";
  if (v === "master") return "MASTER";
  return "";
}
function normalizeForm(v: string | null): string {
  if (!v) return "";
  const map: Record<string, string> = { fulltime: "Очная", extramural: "Заочная", parttime: "Очно-заочная", "Очная": "Очная", "Заочная": "Заочная", "Очно-заочная": "Очно-заочная" };
  return map[v] ?? "";
}
function normalizeView(v: string | null): ScheduleViewMode | null {
  return v === "flow" || v === "faculty" || v === "group" ? v : null;
}
function facultySlugMatches(faculty: string, param: string): boolean {
  if (!param) return true;
  if (faculty === param) return true;
  const p = param.toLowerCase();
  const f = faculty.toLowerCase();
  if (p === "gmu") return f.includes("государ") || f.includes("муницип") || f.includes("управлен") || f.includes("эконом");
  if (p === "law") return f.includes("юрид");
  return f === p;
}

export default function SchedulePage() {
  return (
    <Suspense fallback={<div className="min-h-screen bg-gray-50 p-8 text-center text-sm text-gray-500">Загрузка расписания…</div>}>
      <SchedulePageInner />
    </Suspense>
  );
}

function SchedulePageInner() {
  const user = useAuthUser();
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const currentWeek = useCurrentWeek();
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? currentWeek;

  const viewParam = normalizeView(searchParams.get("view"));
  const level = normalizeLevel(searchParams.get("level"));
  const form = normalizeForm(searchParams.get("form"));
  const facultyParam = searchParams.get("faculty") ?? "";
  const groupIdParam = searchParams.get("groupId") ?? "";
  const courseParam = Number(searchParams.get("course") ?? "0");
  const hasAnyFilterParam = ["view", "level", "form", "faculty", "groupId", "course"].some((k) => searchParams.has(k));

  const publicSettingsQuery = useQuery({
    queryKey: ["public-schedule-settings"],
    queryFn: scheduleApi.getPublicScheduleSettings,
    enabled: !hasAnyFilterParam,
    staleTime: 60_000,
  });

  const viewMode: ScheduleViewMode = viewParam ?? (publicSettingsQuery.data?.defaultView as ScheduleViewMode | undefined) ?? "faculty";
  const effectiveLevel = level || (!searchParams.has("level") && !hasAnyFilterParam ? normalizeLevel(publicSettingsQuery.data?.defaultLevel ?? null) : "");
  const effectiveForm = form || (!searchParams.has("form") && !hasAnyFilterParam ? normalizeForm(publicSettingsQuery.data?.defaultForm ?? null) : "");

  const groupsQuery = useQuery({
    queryKey: ["groups", effectiveLevel, effectiveForm],
    queryFn: () => scheduleApi.getGroups({ level: effectiveLevel || undefined, form: effectiveForm || undefined }),
  });
  const timeSlotsQuery = useQuery({ queryKey: ["time-slots"], queryFn: scheduleApi.getTimeSlots });

  const groups = useMemo(
    () => [...(groupsQuery.data ?? [])].sort((a, b) => a.name.localeCompare(b.name, "ru")),
    [groupsQuery.data]
  );
  const timeSlots = timeSlotsQuery.data ?? [];

  const faculties = useMemo(
    () =>
      Array.from(new Set(groups.map((group) => group.faculty)))
        .filter(Boolean)
        .sort((a, b) => a.localeCompare(b, "ru")),
    [groups]
  );

  const resolvedFaculty = useMemo(() => {
    const wanted = facultyParam || (!hasAnyFilterParam ? (publicSettingsQuery.data?.defaultFaculty ?? "") : "");
    if (!wanted) return "";
    if (faculties.includes(wanted)) return wanted;
    return faculties.find((f) => facultySlugMatches(f, wanted)) ?? "";
  }, [faculties, facultyParam, hasAnyFilterParam, publicSettingsQuery.data?.defaultFaculty]);

  const activeFaculty = resolvedFaculty || (faculties.length > 0 ? faculties[0] : "");

  const facultyGroups = useMemo(
    () => groups.filter((group) => !activeFaculty || group.faculty === activeFaculty).sort((a, b) => a.name.localeCompare(b.name, "ru")),
    [groups, activeFaculty]
  );

  const courses = useMemo(
    () =>
      Array.from(
        new Set(facultyGroups.map((group) => group.course).filter((value): value is number => typeof value === "number"))
      ).sort((a, b) => a - b),
    [facultyGroups]
  );

  const activeGroupId = facultyGroups.some((g) => g.id === groupIdParam) ? groupIdParam : (facultyGroups[0]?.id ?? "");
  const activeCourse = courses.includes(courseParam) ? courseParam : (courses[0] ?? 0);

  const updateParams = (patch: Record<string, string | undefined>, mode: "push" | "replace" = "push") => {
    const params = new URLSearchParams(searchParams.toString());
    for (const [k, v] of Object.entries(patch)) {
      if (v === undefined || v === "") params.delete(k);
      else params.set(k, v);
    }
    const url = `${pathname}?${params.toString()}`;
    if (mode === "push") router.push(url, { scroll: false });
    else router.replace(url, { scroll: false });
  };

  // Sync resolved faculty slug -> real name and ensure defaults exist in URL.
  useEffect(() => {
    if (!hasAnyFilterParam && publicSettingsQuery.isLoading) return;
    const patch: Record<string, string | undefined> = {};
    if (!searchParams.get("view")) patch.view = viewMode;
    if (!searchParams.has("level") && effectiveLevel) patch.level = effectiveLevel;
    if (!searchParams.has("form") && effectiveForm) patch.form = effectiveForm;
    if (resolvedFaculty && (facultyParam || (!hasAnyFilterParam && publicSettingsQuery.data?.defaultFaculty)) && resolvedFaculty !== facultyParam) patch.faculty = resolvedFaculty;
    if (viewMode === "group" && activeGroupId && groupIdParam !== activeGroupId) patch.groupId = activeGroupId;
    if (viewMode === "flow" && activeCourse > 0 && String(courseParam) !== String(activeCourse)) patch.course = String(activeCourse);
    if (viewMode !== "group" && groupIdParam) patch.groupId = undefined;
    if (viewMode !== "flow" && searchParams.get("course")) patch.course = undefined;
    if (Object.keys(patch).length > 0) updateParams(patch, "replace");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [viewMode, resolvedFaculty, facultyParam, activeGroupId, activeCourse, groupIdParam, courseParam, groupsQuery.data, hasAnyFilterParam, publicSettingsQuery.isLoading, publicSettingsQuery.data, effectiveLevel, effectiveForm]);

  const flowGroups = useMemo(
    () => facultyGroups.filter((group) => group.course === activeCourse).sort((a, b) => a.name.localeCompare(b.name, "ru")),
    [facultyGroups, activeCourse]
  );
  const selectedGroup = facultyGroups.find((group) => group.id === activeGroupId);
  const visibleGroups =
    viewMode === "group"
      ? selectedGroup
        ? [selectedGroup]
        : []
      : viewMode === "faculty"
        ? facultyGroups
        : flowGroups;
  const activeTarget =
    viewMode === "group" ? activeGroupId : viewMode === "faculty" ? activeFaculty : activeCourse;
  const queryEnabled =
    Boolean(weekStart) &&
    !groupsQuery.isLoading &&
    (viewMode === "group" ? Boolean(activeGroupId) : viewMode === "faculty" ? Boolean(activeFaculty) : activeCourse > 0);

  const scheduleQuery = useQuery({
    queryKey: ["public-schedule", viewMode, activeTarget, weekStart, effectiveLevel, effectiveForm],
    queryFn: () => {
      if (viewMode === "group") {
        return scheduleApi.getWeek(activeGroupId, weekStart, "PUBLISHED");
      }
      return scheduleApi.getMasterView({
        faculty: viewMode === "faculty" ? activeFaculty : undefined,
        course: viewMode === "flow" ? activeCourse : undefined,
        weekStart,
        status: "PUBLISHED",
      });
    },
    enabled: queryEnabled,
  });

  const pdfMutation = useMutation({
    mutationFn: async () => {
      const blob = await scheduleApi.downloadPdf({
        groupId: viewMode === "group" ? activeGroupId : undefined,
        faculty: viewMode === "faculty" || viewMode === "flow" ? activeFaculty : undefined,
        course: viewMode === "flow" ? activeCourse : undefined,
        weekStart,
        status: "PUBLISHED",
      });
      downloadBlob(blob, `schedule-${weekStart}.pdf`);
    },
  });

  const loadingSettings = !hasAnyFilterParam && publicSettingsQuery.isLoading;
  const noGroups = !groupsQuery.isLoading && groups.length === 0;
  const noSelection = !groupsQuery.isLoading && groups.length > 0 && (
    (viewMode === "group" && !activeGroupId) ||
    (viewMode === "faculty" && !activeFaculty) ||
    (viewMode === "flow" && (!activeFaculty || activeCourse <= 0))
  );

  const setLevel = (v: string) => updateParams({ level: v || undefined, faculty: undefined, groupId: undefined, course: undefined });
  const setForm = (v: string) => updateParams({ form: v || undefined, faculty: undefined, groupId: undefined, course: undefined });
  const setFaculty = (v: string) => updateParams({ faculty: v || undefined, groupId: undefined, course: undefined });
  const setViewMode = (v: ScheduleViewMode) => updateParams({ view: v, groupId: v === "group" ? activeGroupId || undefined : undefined, course: v === "flow" ? (activeCourse > 0 ? String(activeCourse) : undefined) : undefined });
  const setGroupId = (v: string) => updateParams({ groupId: v || undefined });
  const setCourse = (v: number) => updateParams({ course: v > 0 ? String(v) : undefined });

  return (
    <div className="min-h-screen bg-gray-50 p-4 font-sans md:p-8">
      <div className="mx-auto flex max-w-[1500px] flex-col gap-4">
        <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-4 shadow-sm">
          <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between">
            <div>
              <h1 className="text-2xl font-bold text-gray-900">Расписание занятий</h1>
              <p className="mt-1 text-sm text-gray-500">
                Публичное расписание по группам, потокам и факультетам в формате печатной версии.
              </p>
            </div>
            <div className="flex overflow-hidden rounded-md border border-gray-300">
              {MODES.map((mode, index) => (
                <button
                  key={mode.value}
                  type="button"
                  onClick={() => setViewMode(mode.value)}
                  className={`px-3 py-1.5 text-sm font-medium transition ${
                    index > 0 ? "border-l border-gray-300" : ""
                  } ${
                    viewMode === mode.value
                      ? "bg-blue-600 text-white"
                      : "bg-white text-gray-700 hover:bg-gray-50"
                  }`}
                >
                  {mode.label}
                </button>
              ))}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <label className="flex items-center gap-2 text-sm text-gray-600">
              Уровень
              <select value={effectiveLevel} onChange={(e) => setLevel(e.target.value)} className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500">
                {LEVEL_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            </label>

            <label className="flex items-center gap-2 text-sm text-gray-600">
              Форма
              <select value={effectiveForm} onChange={(e) => setForm(e.target.value)} className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500">
                {FORM_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            </label>

            <label className="flex items-center gap-2 text-sm text-gray-600">
              Факультет
              <select value={activeFaculty} onChange={(e) => setFaculty(e.target.value)} disabled={faculties.length === 0} className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500 disabled:bg-gray-100">
                {faculties.length === 0 ? <option value="">Нет факультетов</option> : null}
                {faculties.map((item) => (
                  <option key={item} value={item}>{item}</option>
                ))}
              </select>
            </label>

            {viewMode === "group" ? (
              <label className="flex items-center gap-2 text-sm text-gray-600">
                Группа
                <select value={activeGroupId} onChange={(e) => setGroupId(e.target.value)} disabled={facultyGroups.length === 0} className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500 disabled:bg-gray-100">
                  {facultyGroups.length === 0 ? <option value="">Нет групп</option> : null}
                  {facultyGroups.map((group) => (
                    <option key={group.id} value={group.id}>{group.name}</option>
                  ))}
                </select>
              </label>
            ) : null}

            {viewMode === "flow" ? (
              <label className="flex items-center gap-2 text-sm text-gray-600">
                Поток
                <select value={activeCourse} onChange={(e) => setCourse(Number(e.target.value))} disabled={courses.length === 0} className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500 disabled:bg-gray-100">
                  {courses.length === 0 ? <option value={0}>Нет курсов</option> : null}
                  {courses.map((item) => (
                    <option key={item} value={item}>{item} курс</option>
                  ))}
                </select>
              </label>
            ) : null}

            <div className="flex items-center gap-1 rounded-md border border-gray-300 bg-gray-50 p-1">
              <button
                type="button"
                onClick={() => weekStart && setWeekOverride(shiftWeek(weekStart, -7))}
                className="rounded px-2 py-1 text-sm text-gray-700 hover:bg-white"
                aria-label="Предыдущая неделя"
                title="Предыдущая неделя"
              >
                ←
              </button>
              <span className="min-w-[170px] px-2 text-center text-sm font-medium text-gray-800">
                {formatWeekRange(weekStart)}
              </span>
              <button
                type="button"
                onClick={() => weekStart && setWeekOverride(shiftWeek(weekStart, 7))}
                className="rounded px-2 py-1 text-sm text-gray-700 hover:bg-white"
                aria-label="Следующая неделя"
                title="Следующая неделя"
              >
                →
              </button>
            </div>

            <div className="ml-auto flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => pdfMutation.mutate()}
                disabled={!queryEnabled || pdfMutation.isPending}
                className="rounded-md border border-gray-300 px-3 py-1.5 text-sm font-medium text-gray-700 hover:bg-gray-50 disabled:opacity-50"
              >
                {pdfMutation.isPending ? "PDF…" : "Скачать PDF"}
              </button>

              {user?.role === "ADMIN" ? (
                <Link
                  href="/admin/schedule-builder"
                  className="rounded-md bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700"
                >
                  Конструктор расписания
                </Link>
              ) : null}

              <Link
                href="/"
                className="rounded-md border border-gray-300 px-3 py-1.5 text-sm text-gray-700 hover:bg-gray-50"
              >
                ← Назад
              </Link>
            </div>
          </div>
        </div>

        {pdfMutation.isError ? (
          <div className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
            Не удалось скачать PDF: {pdfMutation.error instanceof Error ? pdfMutation.error.message : "ошибка"}
          </div>
        ) : null}

        {loadingSettings || groupsQuery.isLoading || (queryEnabled && scheduleQuery.isPending) ? (
          <div className="rounded-lg border border-gray-300 bg-white p-10 text-center text-sm text-gray-500">
            Загрузка расписания…
          </div>
        ) : noGroups || noSelection ? (
          <div className="rounded-lg border border-dashed border-gray-300 bg-white p-10 text-center text-sm text-gray-500">
            Нет групп по выбранным критериям
          </div>
        ) : scheduleQuery.isError ? (
          <div className="rounded-lg border border-red-200 bg-red-50 p-6 text-sm text-red-700">
            Не удалось загрузить расписание:{" "}
            {scheduleQuery.error instanceof Error ? scheduleQuery.error.message : "ошибка"}
          </div>
        ) : (
          <PublicScheduleView
            weekStart={weekStart}
            timeSlots={timeSlots}
            groups={visibleGroups}
            entries={scheduleQuery.data ?? []}
          />
        )}
      </div>
    </div>
  );
}
