"use client";

import { useMemo, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { adminApi } from "@/lib/adminApi";
import type {
  AcademicCalendar,
  AcademicCalendarPayload,
  CalendarPeriod,
  CalendarPeriodType,
} from "@/types/academicCalendar";

const YEARS = ["2026/2027", "2027/2028"];
const COURSES = [1, 2, 3, 4];
const TYPE_LABEL: Record<CalendarPeriodType, string> = {
  THEORY: "Теория",
  SESSION: "Сессия",
  PRACTICE: "Практика",
  HOLIDAY: "Каникулы",
  HOLIDAY_DAY: "Праздничный день",
};
const TYPE_CLASS: Record<CalendarPeriodType, string> = {
  THEORY: "bg-green-500 text-white",
  SESSION: "bg-orange-500 text-white",
  PRACTICE: "bg-blue-600 text-white",
  HOLIDAY: "bg-gray-400 text-gray-900",
  HOLIDAY_DAY: "bg-slate-500 text-white",
};
const MONTHS = ["Сен", "Окт", "Ноя", "Дек", "Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг"];

type DragMode = "move" | "start" | "end";
type DateRange = { startDate: string; endDate: string };

export default function AcademicCalendarPage() {
  const queryClient = useQueryClient();
  const [academicYear, setAcademicYear] = useState(YEARS[0]);
  const [course, setCourse] = useState(1);
  const [directionCode, setDirectionCode] = useState("");
  const [overrides, setOverrides] = useState<Record<string, DateRange>>({});
  const chartRef = useRef<HTMLDivElement>(null);

  const calendarsQuery = useQuery({
    queryKey: ["academic-calendars", academicYear, course],
    queryFn: () => adminApi.getAcademicCalendars({ academicYear, course }),
  });
  const calendars = useMemo(() => calendarsQuery.data ?? [], [calendarsQuery.data]);
  const directions = useMemo(
    () => Array.from(new Set(calendars.map((item) => item.directionCode))).sort(),
    [calendars],
  );
  const activeDirection =
    directionCode && directions.includes(directionCode) ? directionCode : (directions[0] ?? "");
  const selected = calendars
    .filter((item) => item.directionCode === activeDirection)
    .sort((left, right) => left.semester - right.semester);

  const timeline = useMemo(() => buildTimeline(academicYear), [academicYear]);

  const updateMutation = useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: AcademicCalendarPayload }) =>
      adminApi.updateAcademicCalendar(id, payload),
    onSuccess: () => {
      setOverrides({});
      queryClient.invalidateQueries({ queryKey: ["academic-calendars"] });
    },
  });

  const effectivePeriods = (calendar: AcademicCalendar) =>
    calendar.periods.map((period) => {
      const override = overrides[period.id];
      return override ? { ...period, ...override } : period;
    });

  const startDrag = (
    event: React.PointerEvent,
    calendar: AcademicCalendar,
    period: CalendarPeriod,
    mode: DragMode,
  ) => {
    event.preventDefault();
    const width = chartRef.current?.getBoundingClientRect().width ?? 1;
    const initial = overrides[period.id] ?? { startDate: period.startDate, endDate: period.endDate };
    const startX = event.clientX;
    const current: DateRange = { ...initial };
    let moved = false;

    const onMove = (moveEvent: PointerEvent) => {
      const delta = Math.round(((moveEvent.clientX - startX) / width) * timeline.totalDays);
      if (delta !== 0) moved = true;
      const next = shiftRange(initial, delta, mode, timeline.startDate, timeline.endDate);
      current.startDate = next.startDate;
      current.endDate = next.endDate;
      setOverrides((prev) => ({ ...prev, [period.id]: next }));
    };
    const onUp = () => {
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      if (!moved) return;
      const nextPeriods = calendar.periods.map((item) => {
        const dates = item.id === period.id ? current : (overrides[item.id] ?? item);
        return {
          type: item.type,
          startDate: dates.startDate,
          endDate: dates.endDate,
        };
      });
      updateMutation.mutate({
        id: calendar.id,
        payload: {
          academicYear: calendar.academicYear,
          course: calendar.course,
          directionCode: calendar.directionCode,
          semester: calendar.semester,
          startDate: calendar.startDate,
          endDate: calendar.endDate,
          periods: nextPeriods,
        },
      });
    };
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
  };

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto max-w-7xl space-y-5">
        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <h1 className="text-2xl font-bold text-gray-900">🗓️ График учебного процесса</h1>
          <p className="mt-1 text-sm text-gray-500">
            Диаграмма Ганта по семестрам. Перетаскивайте блок целиком или тяните за левую/правую границу — недели пересчитываются автоматически.
          </p>

          <div className="mt-4 flex flex-wrap items-end gap-3">
            <label className="text-xs text-gray-600">
              Учебный год
              <select
                value={academicYear}
                onChange={(event) => {
                  setAcademicYear(event.target.value);
                  setOverrides({});
                }}
                className="mt-1 block rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800"
              >
                {YEARS.map((year) => <option key={year} value={year}>{year}</option>)}
              </select>
            </label>
            <label className="text-xs text-gray-600">
              Курс
              <select
                value={course}
                onChange={(event) => {
                  setCourse(Number(event.target.value));
                  setOverrides({});
                }}
                className="mt-1 block rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800"
              >
                {COURSES.map((value) => <option key={value} value={value}>{value} курс</option>)}
              </select>
            </label>
            <label className="text-xs text-gray-600">
              Направление
              <select
                value={activeDirection}
                onChange={(event) => setDirectionCode(event.target.value)}
                className="mt-1 block rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800"
              >
                {directions.length === 0 ? <option value="">Нет данных</option> : null}
                {directions.map((direction) => (
                  <option key={direction || "empty"} value={direction}>{direction || "Без кода направления"}</option>
                ))}
              </select>
            </label>
            {updateMutation.isPending ? <div className="pb-2 text-sm text-indigo-600">Сохранение…</div> : null}
            {updateMutation.isError ? <div className="pb-2 text-sm text-red-600">Не удалось сохранить изменения</div> : null}
          </div>
        </div>

        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <div className="mb-4 flex flex-wrap items-center gap-4 text-xs text-gray-600">
            {Object.entries(TYPE_LABEL).map(([type, label]) => (
              <span key={type} className="inline-flex items-center gap-1.5">
                <span className={`inline-block h-3 w-5 rounded ${TYPE_CLASS[type as CalendarPeriodType].split(" ")[0]}`} />
                {label}
              </span>
            ))}
          </div>

          {calendarsQuery.isLoading ? (
            <div className="rounded-md border border-dashed border-gray-300 p-8 text-center text-sm text-gray-500">Загрузка графика…</div>
          ) : selected.length === 0 ? (
            <div className="rounded-md border border-dashed border-gray-300 p-8 text-center text-sm text-gray-500">
              Для выбранного года и курса календарь не найден.
            </div>
          ) : (
            <div ref={chartRef} className="min-w-[900px] overflow-x-auto">
              <div className="ml-36 grid grid-cols-12 border-b border-gray-200 pb-1 text-center text-xs font-medium text-gray-500">
                {MONTHS.map((month) => <div key={month}>{month}</div>)}
              </div>
              <div className="relative ml-36 mt-2 space-y-4">
                <div className="pointer-events-none absolute inset-0 z-0 grid grid-cols-12">
                  {MONTHS.map((month, index) => (
                    <div key={month} className={index % 2 === 0 ? "border-l border-gray-100 bg-gray-50/40" : "border-l border-gray-100"} />
                  ))}
                </div>
                {selected.map((calendar) => {
                  const periods = effectivePeriods(calendar);
                  const weeks = studyWeeks(periods);
                  return (
                    <div key={calendar.id} className="relative">
                      <div className="absolute -left-36 top-1 w-32 text-right">
                        <div className="text-sm font-semibold text-gray-800">
                          {calendar.semester === 1 ? "Осенний" : "Весенний"} семестр
                        </div>
                        <div className="text-xs text-green-700">{weeks} учебн. недель</div>
                      </div>
                      <div
                        className="relative h-20 rounded-md border border-gray-200 bg-white/70"
                        style={{ minWidth: 600 }}
                      >
                        {periods.map((period) => {
                          const left = percentBetween(period.startDate, timeline.startDate, timeline.totalDays);
                          const width = percentBetween(period.endDate, timeline.startDate, timeline.totalDays)
                            + (100 / timeline.totalDays) - left;
                          return (
                            <div
                              key={period.id}
                              onPointerDown={(event) => startDrag(event, calendar, period, "move")}
                              title={`${TYPE_LABEL[period.type]}: ${formatDate(period.startDate)} — ${formatDate(period.endDate)}`}
                              className={`absolute top-4 flex h-12 cursor-grab select-none items-center justify-between overflow-hidden rounded px-2 text-[11px] font-medium shadow-sm active:cursor-grabbing ${TYPE_CLASS[period.type]}`}
                              style={{ left: `${Math.max(0, left)}%`, width: `${Math.max(0.45, Math.min(100, width))}%` }}
                            >
                              <button
                                type="button"
                                aria-label="Изменить начало периода"
                                onPointerDown={(event) => {
                                  event.stopPropagation();
                                  startDrag(event, calendar, period, "start");
                                }}
                                className="h-full w-2 shrink-0 cursor-ew-resize rounded-l bg-black/10 hover:bg-black/25"
                              />
                              <span className="pointer-events-none min-w-0 truncate px-1">
                                {period.type === "HOLIDAY_DAY" ? "Празд." : TYPE_LABEL[period.type]}
                              </span>
                              <button
                                type="button"
                                aria-label="Изменить конец периода"
                                onPointerDown={(event) => {
                                  event.stopPropagation();
                                  startDrag(event, calendar, period, "end");
                                }}
                                className="h-full w-2 shrink-0 cursor-ew-resize rounded-r bg-black/10 hover:bg-black/25"
                              />
                            </div>
                          );
                        })}
                      </div>
                      <div className="mt-1 flex flex-wrap gap-x-3 gap-y-1 text-[11px] text-gray-500">
                        {periods.map((period) => (
                          <span key={period.id}>
                            {TYPE_LABEL[period.type]}: {formatDate(period.startDate)} — {formatDate(period.endDate)}
                          </span>
                        ))}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function buildTimeline(academicYear: string) {
  const startYear = Number(academicYear.split("/")[0]) || new Date().getFullYear();
  const startDate = `${startYear}-09-01`;
  const endDate = `${startYear + 1}-08-31`;
  return {
    startDate,
    endDate,
    totalDays: daysBetween(startDate, endDate) + 1,
  };
}

function studyWeeks(periods: Array<Pick<CalendarPeriod, "type" | "startDate" | "endDate">>) {
  const weeks = new Set<string>();
  for (const period of periods) {
    if (period.type !== "THEORY") continue;
    const end = toUtc(period.endDate);
    for (let date = toUtc(period.startDate); date <= end; date += 86400000) {
      weeks.add(mondayOf(date));
    }
  }
  return weeks.size;
}

function shiftRange(initial: DateRange, delta: number, mode: DragMode, minDate: string, maxDate: string): DateRange {
  const min = toUtc(minDate);
  const max = toUtc(maxDate);
  let start = toUtc(initial.startDate) + delta * 86400000;
  let end = toUtc(initial.endDate) + delta * 86400000;
  if (mode === "move") {
    const length = end - start;
    start = Math.max(min, Math.min(max - length, start));
    end = start + length;
  } else if (mode === "start") {
    start = Math.max(min, Math.min(end, start));
  } else {
    end = Math.min(max, Math.max(start, end));
  }
  return { startDate: fromUtc(start), endDate: fromUtc(end) };
}

function percentBetween(date: string, startDate: string, totalDays: number) {
  return (daysBetween(startDate, date) / totalDays) * 100;
}

function daysBetween(startDate: string, endDate: string) {
  return Math.round((toUtc(endDate) - toUtc(startDate)) / 86400000);
}

function mondayOf(timestamp: number) {
  const date = new Date(timestamp);
  const shift = (date.getUTCDay() + 6) % 7;
  return fromUtc(timestamp - shift * 86400000);
}

function toUtc(value: string) {
  const [year, month, day] = value.split("-").map(Number);
  return Date.UTC(year, month - 1, day);
}

function fromUtc(value: number) {
  return new Date(value).toISOString().slice(0, 10);
}

function formatDate(value: string) {
  return new Date(toUtc(value)).toLocaleDateString("ru-RU", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    timeZone: "UTC",
  });
}
