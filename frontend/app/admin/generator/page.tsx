"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery } from "@tanstack/react-query";
import { fetchApi, scheduleApi } from "@/lib/api";
import { formatWeekRange, shiftWeek } from "@/lib/date";
import { useCurrentWeek } from "@/lib/useCurrentWeek";

interface GeneratorResult {
  generatedCount: number;
  conflictsCount: number;
  unplacedCount: number;
  unplaced: string[];
  message: string;
}

export default function GeneratorPage() {
  const currentWeek = useCurrentWeek();
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? currentWeek;
  const [faculty, setFaculty] = useState("");
  const [avoidTeacherConflicts, setAvoidTeacherConflicts] = useState(true);
  const [avoidRoomConflicts, setAvoidRoomConflicts] = useState(true);
  const [avoidGroupConflicts, setAvoidGroupConflicts] = useState(true);
  const [respectRoomTypes, setRespectRoomTypes] = useState(true);
  const [result, setResult] = useState<GeneratorResult | null>(null);

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: () => scheduleApi.getGroups() });
  const faculties = useMemo(
    () => Array.from(new Set((groupsQuery.data ?? []).map((g) => g.faculty))).sort((a, b) => a.localeCompare(b, "ru")),
    [groupsQuery.data]
  );
  const activeFaculty = faculty || faculties[0] || "";

  const generateMutation = useMutation({
    mutationFn: () =>
      fetchApi<GeneratorResult>("/admin/generator/run", {
        method: "POST",
        body: JSON.stringify({
          faculty: activeFaculty,
          weekStart,
          avoidTeacherConflicts,
          avoidRoomConflicts,
          avoidGroupConflicts,
          respectRoomTypes,
        }),
      }),
    onSuccess: (data) => setResult(data),
  });

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-5xl flex-col gap-5">
        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <h1 className="text-2xl font-bold text-gray-900">✨ Генератор расписания</h1>
          <p className="mt-1 text-sm text-gray-500">
            Rule-based генерация черновика расписания на неделю для выбранного потока/факультета.
          </p>
        </div>

        <div className="grid gap-5 lg:grid-cols-[1fr,1fr]">
          <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
            <h2 className="text-base font-semibold text-gray-900">Параметры</h2>
            <div className="mt-4 space-y-4">
              <label className="block text-sm text-gray-700">
                Период / неделя
                <div className="mt-2 flex items-center gap-1 rounded-md border border-gray-300 bg-gray-50 p-1">
                  <button type="button" onClick={() => setWeekOverride(shiftWeek(weekStart, -7))} className="rounded px-2 py-1 text-sm hover:bg-white">←</button>
                  <span className="min-w-[170px] px-2 text-center text-sm font-medium text-gray-800">{formatWeekRange(weekStart)}</span>
                  <button type="button" onClick={() => setWeekOverride(shiftWeek(weekStart, 7))} className="rounded px-2 py-1 text-sm hover:bg-white">→</button>
                </div>
              </label>

              <label className="block text-sm text-gray-700">
                Поток / факультет
                <select
                  value={activeFaculty}
                  onChange={(e) => setFaculty(e.target.value)}
                  className="mt-2 w-full rounded-md border border-gray-300 px-3 py-2 text-sm outline-none focus:border-blue-500"
                >
                  {faculties.map((f) => <option key={f} value={f}>{f}</option>)}
                </select>
              </label>

              <div className="space-y-2 text-sm text-gray-700">
                {[
                  [avoidTeacherConflicts, setAvoidTeacherConflicts, "Исключать конфликты преподавателей"],
                  [avoidRoomConflicts, setAvoidRoomConflicts, "Исключать конфликты аудиторий"],
                  [avoidGroupConflicts, setAvoidGroupConflicts, "Исключать конфликты групп"],
                  [respectRoomTypes, setRespectRoomTypes, "Учитывать типы аудиторий (спортзал для физкультуры)"],
                ].map(([value, setter, label], i) => (
                  <label key={i} className="flex items-center gap-2">
                    <input type="checkbox" checked={value as boolean} onChange={(e) => (setter as (v: boolean) => void)(e.target.checked)} />
                    <span>{label as string}</span>
                  </label>
                ))}
              </div>

              <button
                type="button"
                onClick={() => generateMutation.mutate()}
                disabled={generateMutation.isPending || !activeFaculty}
                className="w-full rounded-md bg-indigo-600 px-4 py-3 text-sm font-semibold text-white hover:bg-indigo-700 disabled:opacity-50"
              >
                {generateMutation.isPending ? "Генерация…" : "Сгенерировать расписание"}
              </button>
              {generateMutation.isPending ? (
                <div className="rounded-md border border-indigo-100 bg-indigo-50 p-3 text-sm text-indigo-700">
                  Алгоритм формирует черновик расписания. Это может занять несколько секунд…
                </div>
              ) : null}
              {generateMutation.isError ? (
                <div className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
                  {generateMutation.error instanceof Error ? generateMutation.error.message : "Ошибка генерации"}
                </div>
              ) : null}
            </div>
          </div>

          <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
            <h2 className="text-base font-semibold text-gray-900">Результат</h2>
            {!result ? (
              <div className="mt-4 rounded-md border border-dashed border-gray-300 p-8 text-center text-sm text-gray-500">
                Запустите генерацию, чтобы получить черновик расписания.
              </div>
            ) : (
              <div className="mt-4 space-y-4">
                <div className="grid gap-3 sm:grid-cols-3">
                  <div className="rounded-md bg-green-50 p-3"><div className="text-xs text-green-700">Сгенерировано</div><div className="text-2xl font-bold text-green-800">{result.generatedCount}</div></div>
                  <div className="rounded-md bg-blue-50 p-3"><div className="text-xs text-blue-700">Конфликты</div><div className="text-2xl font-bold text-blue-800">{result.conflictsCount}</div></div>
                  <div className="rounded-md bg-amber-50 p-3"><div className="text-xs text-amber-700">Не размещено</div><div className="text-2xl font-bold text-amber-800">{result.unplacedCount}</div></div>
                </div>
                <div className="text-sm text-gray-700">{result.message}</div>
                {result.unplaced.length > 0 ? (
                  <div className="rounded-md border border-amber-200 bg-amber-50 p-3">
                    <div className="text-sm font-medium text-amber-800">Неразмещенные пары</div>
                    <ul className="mt-2 list-disc pl-5 text-sm text-amber-800">
                      {result.unplaced.map((item, i) => <li key={i}>{item}</li>)}
                    </ul>
                  </div>
                ) : null}
                <div className="flex flex-wrap gap-2">
                  <Link href="/admin/schedule-builder" className="rounded-md bg-green-600 px-4 py-2 text-sm font-medium text-white hover:bg-green-700">
                    Перейти в Конструктор
                  </Link>
                  <button type="button" onClick={() => setResult(null)} className="rounded-md border border-gray-300 px-4 py-2 text-sm text-gray-700 hover:bg-gray-50">
                    Отменить
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
