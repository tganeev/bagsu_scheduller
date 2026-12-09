"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { scheduleApi } from "@/lib/api";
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

export default function SchedulePage() {
  const user = useAuthUser();
  const [viewMode, setViewMode] = useState<ScheduleViewMode>("faculty");
  const [groupId, setGroupId] = useState("");
  const [faculty, setFaculty] = useState("");
  const [course, setCourse] = useState(0);
  const currentWeek = useCurrentWeek();
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? currentWeek;

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: () => scheduleApi.getGroups() });
  const timeSlotsQuery = useQuery({ queryKey: ["time-slots"], queryFn: scheduleApi.getTimeSlots });

  const groups = useMemo(
    () =>
      [...(groupsQuery.data ?? [])].sort((a, b) => a.name.localeCompare(b.name, "ru")),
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
  const courses = useMemo(
    () =>
      Array.from(
        new Set(
          groups
            .map((group) => group.course)
            .filter((value): value is number => typeof value === "number")
        )
      ).sort((a, b) => a - b),
    [groups]
  );

  const activeGroupId = groupId || groups[0]?.id || "";
  const activeFaculty = faculty || faculties[0] || "";
  const activeCourse = courses.includes(course) ? course : courses[0] ?? 0;
  const selectedGroup = groups.find((group) => group.id === activeGroupId);
  const facultyGroups = useMemo(
    () =>
      groups
        .filter((group) => group.faculty === activeFaculty)
        .sort((a, b) => a.name.localeCompare(b.name, "ru")),
    [groups, activeFaculty]
  );
  const flowGroups = useMemo(
    () =>
      groups
        .filter((group) => group.course === activeCourse)
        .sort((a, b) => a.name.localeCompare(b.name, "ru")),
    [groups, activeCourse]
  );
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
    (viewMode === "group" ? Boolean(activeGroupId) : viewMode === "faculty" ? Boolean(activeFaculty) : activeCourse > 0);

  const scheduleQuery = useQuery({
    queryKey: ["public-schedule", viewMode, activeTarget, weekStart],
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
            {viewMode === "group" ? (
              <label className="flex items-center gap-2 text-sm text-gray-600">
                Группа
                <select
                  value={activeGroupId}
                  onChange={(event) => setGroupId(event.target.value)}
                  className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
                >
                  {groups.map((group) => (
                    <option key={group.id} value={group.id}>
                      {group.name}
                    </option>
                  ))}
                </select>
              </label>
            ) : viewMode === "faculty" ? (
              <label className="flex items-center gap-2 text-sm text-gray-600">
                Факультет
                <select
                  value={activeFaculty}
                  onChange={(event) => setFaculty(event.target.value)}
                  className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
                >
                  {faculties.map((item) => (
                    <option key={item} value={item}>
                      {item}
                    </option>
                  ))}
                </select>
              </label>
            ) : (
              <label className="flex items-center gap-2 text-sm text-gray-600">
                Поток
                <select
                  value={activeCourse}
                  onChange={(event) => setCourse(Number(event.target.value))}
                  className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
                >
                  {courses.map((item) => (
                    <option key={item} value={item}>
                      {item} курс
                    </option>
                  ))}
                </select>
              </label>
            )}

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

        {!queryEnabled || scheduleQuery.isPending ? (
          <div className="rounded-lg border border-gray-300 bg-white p-10 text-center text-sm text-gray-500">
            Загрузка расписания…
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
