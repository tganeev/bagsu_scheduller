"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { scheduleApi } from "@/lib/api";
import { formatWeekRange, shiftWeek } from "@/lib/date";
import { useAuthUser } from "@/lib/authStorage";
import { useCurrentWeek } from "@/lib/useCurrentWeek";
import PublicScheduleView from "@/components/schedule/PublicScheduleView";

export default function SchedulePage() {
  const user = useAuthUser();
  const [faculty, setFaculty] = useState("");
  const currentWeek = useCurrentWeek();
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? currentWeek;

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: scheduleApi.getGroups });
  const timeSlotsQuery = useQuery({ queryKey: ["time-slots"], queryFn: scheduleApi.getTimeSlots });

  const groups = useMemo(() => groupsQuery.data ?? [], [groupsQuery.data]);
  const timeSlots = timeSlotsQuery.data ?? [];
  const faculties = useMemo(
    () =>
      Array.from(new Set(groups.map((group) => group.faculty)))
        .filter(Boolean)
        .sort((a, b) => a.localeCompare(b, "ru")),
    [groups]
  );
  const activeFaculty = faculty || faculties[0] || "";
  const facultyGroups = useMemo(
    () =>
      groups
        .filter((group) => group.faculty === activeFaculty)
        .sort((a, b) => a.name.localeCompare(b.name, "ru")),
    [groups, activeFaculty]
  );

  const masterQuery = useQuery({
    queryKey: ["public-schedule", activeFaculty, weekStart],
    queryFn: () =>
      scheduleApi.getMasterView({
        faculty: activeFaculty,
        weekStart,
        status: "PUBLISHED",
      }),
    enabled: Boolean(activeFaculty && weekStart),
  });

  return (
    <div className="min-h-screen bg-gray-50 p-4 font-sans md:p-8">
      <div className="mx-auto flex max-w-[1500px] flex-col gap-4">
        <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-4 shadow-sm md:flex-row md:items-center md:justify-between">
          <div>
            <h1 className="text-2xl font-bold text-gray-900">Расписание занятий</h1>
            <p className="mt-1 text-sm text-gray-500">
              Публичное расписание по факультетам в формате печатной версии.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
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

        {!activeFaculty || !weekStart || masterQuery.isPending ? (
          <div className="rounded-lg border border-gray-300 bg-white p-10 text-center text-sm text-gray-500">
            Загрузка расписания…
          </div>
        ) : masterQuery.isError ? (
          <div className="rounded-lg border border-red-200 bg-red-50 p-6 text-sm text-red-700">
            Не удалось загрузить расписание:{" "}
            {masterQuery.error instanceof Error ? masterQuery.error.message : "ошибка"}
          </div>
        ) : (
          <PublicScheduleView
            weekStart={weekStart}
            timeSlots={timeSlots}
            groups={facultyGroups}
            entries={masterQuery.data ?? []}
          />
        )}
      </div>
    </div>
  );
}
