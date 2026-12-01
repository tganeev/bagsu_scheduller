"use client";

import { useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { scheduleApi } from "@/lib/api";
import { formatWeekRange, shiftWeek } from "@/lib/date";
import { useAuthUser } from "@/lib/authStorage";
import { useCurrentWeek } from "@/lib/useCurrentWeek";
import ScheduleGrid from "@/components/schedule/ScheduleGrid";

export default function SchedulePage() {
  const user = useAuthUser();
  const [groupId, setGroupId] = useState("");
  const currentWeek = useCurrentWeek();
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? currentWeek;

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: scheduleApi.getGroups });
  const timeSlotsQuery = useQuery({ queryKey: ["time-slots"], queryFn: scheduleApi.getTimeSlots });

  const groups = groupsQuery.data ?? [];
  const timeSlots = timeSlotsQuery.data ?? [];
  const activeGroupId = groupId || groups[0]?.id || "";

  const weekQuery = useQuery({
    queryKey: ["public-schedule", activeGroupId, weekStart],
    queryFn: () => scheduleApi.getWeek(activeGroupId, weekStart, "PUBLISHED"),
    enabled: Boolean(activeGroupId && weekStart),
  });

  return (
    <div className="min-h-screen bg-gray-50 p-4 font-sans md:p-8">
      <div className="mx-auto flex max-w-[1400px] flex-col gap-4">
        <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-4 shadow-sm md:flex-row md:items-center md:justify-between">
          <div>
            <h1 className="text-2xl font-bold text-gray-900">Расписание занятий</h1>
            <p className="mt-1 text-sm text-gray-500">
              Опубликованное расписание. Переключите группу или неделю.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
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

            <div className="flex items-center gap-1 rounded-md border border-gray-300 bg-gray-50 p-1">
              <button
                type="button"
                onClick={() => weekStart && setWeekOverride(shiftWeek(weekStart, -7))}
                className="rounded px-2 py-1 text-sm text-gray-700 hover:bg-white"
                aria-label="Предыдущая неделя"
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

        {!activeGroupId || !weekStart || weekQuery.isPending ? (
          <div className="rounded-lg border border-gray-300 bg-white p-10 text-center text-sm text-gray-500">
            Загрузка расписания…
          </div>
        ) : weekQuery.isError ? (
          <div className="rounded-lg border border-red-200 bg-red-50 p-6 text-sm text-red-700">
            Не удалось загрузить расписание:{" "}
            {weekQuery.error instanceof Error ? weekQuery.error.message : "ошибка"}
          </div>
        ) : (
          <ScheduleGrid
            weekStart={weekStart}
            timeSlots={timeSlots}
            entries={weekQuery.data ?? []}
            editable={false}
            onAdd={() => {}}
          />
        )}
      </div>
    </div>
  );
}
