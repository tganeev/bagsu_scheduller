"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import type { CSSProperties, PointerEvent as ReactPointerEvent, ReactNode } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { adminApi } from "@/lib/adminApi";
import type {
  AcademicCalendar,
  AcademicCalendarPayload,
  CalendarPeriodType,
  DirectionOption,
  EducationForm,
} from "@/types/academicCalendar";

const YEARS = ["2026/2027", "2027/2028"];
const COURSES = [1, 2, 3, 4];
const EDUCATION_FORMS: Array<{ value: EducationForm; label: string }> = [
  { value: "FULL_TIME", label: "Очная" },
  { value: "PART_TIME", label: "Заочная" },
  { value: "EVENING", label: "Очно-заочная" },
];
const PERIOD_TYPES: Array<{ value: CalendarPeriodType; label: string }> = [
  { value: "THEORY", label: "Теоретическое обучение" },
  { value: "SESSION", label: "Экзаменационная сессия" },
  { value: "PRACTICE", label: "Практика" },
  { value: "HOLIDAY", label: "Каникулы" },
  { value: "HOLIDAY_DAY", label: "Праздничный день" },
];
const TYPE_STYLE: Record<CalendarPeriodType, { style: CSSProperties; text: string }> = {
  THEORY: {
    style: {
      backgroundColor: "#dcfce7",
      backgroundImage: "repeating-linear-gradient(-45deg, transparent, transparent 2px, rgba(22, 163, 74, 0.5) 2px, rgba(22, 163, 74, 0.5) 4px)",
    },
    text: "",
  },
  SESSION: {
    style: {
      backgroundColor: "#fca5a5",
      backgroundImage: "repeating-linear-gradient(45deg, transparent, transparent 2px, rgba(255,255,255,0.55) 2px, rgba(255,255,255,0.55) 4px)",
    },
    text: "",
  },
  PRACTICE: {
    style: {
      backgroundColor: "#dbeafe",
      backgroundImage: "repeating-linear-gradient(-45deg, transparent, transparent 2px, rgba(37, 99, 235, 0.5) 2px, rgba(37, 99, 235, 0.5) 4px)",
    },
    text: "",
  },
  HOLIDAY: {
    style: {
      backgroundColor: "#e5e7eb",
      backgroundImage: "radial-gradient(#9ca3af 1px, transparent 1px)",
      backgroundSize: "5px 5px",
    },
    text: "",
  },
  HOLIDAY_DAY: { style: { backgroundColor: "#111827", color: "#ffffff" }, text: "П" },
};
const LEGEND_ITEMS: Array<{ type: CalendarPeriodType; label: string }> = [
  { type: "THEORY", label: "Теоретическое обучение" },
  { type: "SESSION", label: "Экзаменационная сессия" },
  { type: "PRACTICE", label: "Практика" },
  { type: "HOLIDAY", label: "Каникулы" },
  { type: "HOLIDAY_DAY", label: "Праздничный день" },
];
const MONTHS = [
  "Сентябрь", "Октябрь", "Ноябрь", "Декабрь", "Январь", "Февраль",
  "Март", "Апрель", "Май", "Июнь", "Июль", "Август",
];
const SEMESTERS = [1, 2] as const;
const DAY = 86400000;

type Semester = (typeof SEMESTERS)[number];
type DraftPeriod = { key: string; type: CalendarPeriodType; startDate: string; endDate: string };
type Drafts = Record<Semester, DraftPeriod[]>;
type Dirty = Record<Semester, boolean>;
type WeekColumn = { startDate: string; endDate: string; monthIndex: number; weekInMonth: number };
type SaveVariables = { semester: Semester };
type DraftState = { key: string; drafts: Drafts; dirty: Dirty };
type SelectionRange = { directionCode: string; anchorWeek: string; focusWeek: string };

const emptyDrafts = (): Drafts => ({ 1: [], 2: [] });
const emptyDirty = (): Dirty => ({ 1: false, 2: false });

function DragScrollArea({ children, className = "" }: { children: ReactNode; className?: string }) {
  const areaRef = useRef<HTMLDivElement | null>(null);
  const dragRef = useRef<{ pointerId: number; startX: number; scrollLeft: number } | null>(null);
  const [isDragging, setIsDragging] = useState(false);

  const startDrag = (event: ReactPointerEvent<HTMLDivElement>) => {
    if (event.pointerType !== "mouse" || event.button !== 0) return;
    const target = event.target as HTMLElement;
    if (target.closest("input, select, textarea, button, a, label, [data-calendar-cell]")) return;
    const element = areaRef.current;
    if (!element || element.scrollWidth <= element.clientWidth) return;
    dragRef.current = {
      pointerId: event.pointerId,
      startX: event.clientX,
      scrollLeft: element.scrollLeft,
    };
    element.setPointerCapture(event.pointerId);
    setIsDragging(true);
    event.preventDefault();
  };

  const moveDrag = (event: ReactPointerEvent<HTMLDivElement>) => {
    const element = areaRef.current;
    const drag = dragRef.current;
    if (!element || !drag || drag.pointerId !== event.pointerId) return;
    element.scrollLeft = drag.scrollLeft - (event.clientX - drag.startX);
  };

  const endDrag = (event: ReactPointerEvent<HTMLDivElement>) => {
    const element = areaRef.current;
    if (element?.hasPointerCapture(event.pointerId)) element.releasePointerCapture(event.pointerId);
    dragRef.current = null;
    setIsDragging(false);
  };

  return (
    <div
      ref={areaRef}
      onPointerDown={startDrag}
      onPointerMove={moveDrag}
      onPointerUp={endDrag}
      onPointerCancel={endDrag}
      className={`overflow-x-auto overscroll-x-contain ${isDragging ? "cursor-grabbing select-none" : "cursor-grab"} ${className}`}
    >
      {children}
    </div>
  );
}

export default function AcademicCalendarPage() {
  const queryClient = useQueryClient();
  const [academicYear, setAcademicYear] = useState(YEARS[0]);
  const [course, setCourse] = useState(1);
  const [educationForm, setEducationForm] = useState<EducationForm>("FULL_TIME");
  const [directionSelection, setDirectionSelection] = useState<string[] | null>(null);
  const [directionMenuOpen, setDirectionMenuOpen] = useState(false);
  const [editDirectionState, setEditDirectionState] = useState("");
  const [draftState, setDraftState] = useState<DraftState>(() => ({
    key: "",
    drafts: emptyDrafts(),
    dirty: emptyDirty(),
  }));
  const [saveError, setSaveError] = useState<string | null>(null);
  const [selection, setSelection] = useState<SelectionRange | null>(null);
  const directionMenuRef = useRef<HTMLDivElement | null>(null);
  const cellDragRef = useRef<string | null>(null);

  const directionsQuery = useQuery({
    queryKey: ["academic-calendar-directions"],
    queryFn: () => adminApi.getAcademicCalendarDirections(),
  });
  const directions = useMemo(() => directionsQuery.data ?? [], [directionsQuery.data]);
  const selectedDirections = directionSelection ?? (directions.length > 0 ? [directions[0].code] : []);

  useEffect(() => {
    if (!directionMenuOpen) return;
    const onPointerDown = (event: MouseEvent) => {
      if (!directionMenuRef.current?.contains(event.target as Node)) setDirectionMenuOpen(false);
    };
    document.addEventListener("mousedown", onPointerDown);
    return () => document.removeEventListener("mousedown", onPointerDown);
  }, [directionMenuOpen]);

  const editDirection = selectedDirections.includes(editDirectionState)
    ? editDirectionState
    : (selectedDirections[0] ?? "");

  const calendarsQuery = useQuery({
    queryKey: ["academic-calendars", academicYear, course, educationForm],
    queryFn: () => adminApi.getAcademicCalendars({ academicYear, course, educationForm }),
  });
  const calendars = useMemo(
    () => (calendarsQuery.data ?? []).filter((item) =>
      item.academicYear === academicYear
      && item.course === course
      && item.educationForm === educationForm),
    [calendarsQuery.data, academicYear, course, educationForm],
  );

  const calendarFor = (directionCode: string, semester: Semester) =>
    calendars.find((item) => item.directionCode === directionCode && item.semester === semester);

  const baseDrafts: Drafts = {
    1: draftsFromCalendar(calendarFor(editDirection, 1)),
    2: draftsFromCalendar(calendarFor(editDirection, 2)),
  };
  const draftsKey = `${academicYear}|${course}|${educationForm}|${editDirection}|${JSON.stringify(baseDrafts)}`;
  const drafts = draftState.key === draftsKey ? draftState.drafts : baseDrafts;
  const dirty = draftState.key === draftsKey ? draftState.dirty : emptyDirty();

  const saveDrafts = (nextDrafts: Drafts, nextDirty: Dirty) => {
    setDraftState({ key: draftsKey, drafts: nextDrafts, dirty: nextDirty });
    setSaveError(null);
  };

  const weeks = useMemo(() => buildWeeks(academicYear), [academicYear]);
  const monthGroups = useMemo(
    () => MONTHS.map((label, index) => ({ label, index, weeks: weeks.filter((week) => week.monthIndex === index) })),
    [weeks],
  );

  const clearSelection = () => {
    setSelection(null);
    cellDragRef.current = null;
  };

  const handleCellPointerDown = (event: ReactPointerEvent<HTMLTableElement>) => {
    if (event.pointerType !== "mouse" || event.button !== 0) return;
    const cell = (event.target as HTMLElement).closest<HTMLElement>("[data-calendar-cell]");
    if (!cell) return;
    const directionCode = cell.dataset.direction;
    const weekStart = cell.dataset.weekStart;
    if (!directionCode || !weekStart) return;
    event.preventDefault();
    event.stopPropagation();
    cellDragRef.current = directionCode;
    setSelection({ directionCode, anchorWeek: weekStart, focusWeek: weekStart });
    setEditDirectionState(directionCode);
    setSaveError(null);
  };

  const handleCellPointerMove = (event: ReactPointerEvent<HTMLTableElement>) => {
    if (!cellDragRef.current) return;
    const cell = (event.target as HTMLElement).closest<HTMLElement>("[data-calendar-cell]");
    if (!cell) return;
    const directionCode = cell.dataset.direction;
    const weekStart = cell.dataset.weekStart;
    if (!directionCode || !weekStart || directionCode !== cellDragRef.current) return;
    setSelection((prev) => prev && prev.focusWeek !== weekStart ? { ...prev, focusWeek: weekStart } : prev);
  };

  const endCellSelection = () => {
    cellDragRef.current = null;
  };

  const selectionStart = selection
    ? (selection.anchorWeek <= selection.focusWeek ? selection.anchorWeek : selection.focusWeek)
    : null;
  const selectionEnd = selection
    ? (selection.anchorWeek <= selection.focusWeek ? selection.focusWeek : selection.anchorWeek)
    : null;
  const selectedWeekCount = selection
    ? weeks.filter((week) => week.startDate >= selectionStart! && week.startDate <= selectionEnd!).length
    : 0;
  const isCellSelected = (directionCode: string, weekStart: string) =>
    selection?.directionCode === directionCode
    && selectionStart !== null
    && selectionEnd !== null
    && weekStart >= selectionStart
    && weekStart <= selectionEnd;

  const applyTypeToSelection = (type: CalendarPeriodType) => {
    if (!selection || selection.directionCode !== editDirection || !selectionStart || !selectionEnd) return;
    const selectedWeeks = weeks.filter((week) => week.startDate >= selectionStart && week.startDate <= selectionEnd);
    if (selectedWeeks.length === 0) return;
    let nextDrafts: Drafts = { ...drafts };
    let nextDirty: Dirty = { ...dirty };
    for (const semester of SEMESTERS) {
      const calendar = calendarFor(editDirection, semester);
      const bounds = calendar
        ? { startDate: calendar.startDate, endDate: calendar.endDate }
        : semesterBounds(academicYear, semester);
      const semesterWeeks = selectedWeeks.filter((week) =>
        overlaps(week.startDate, week.endDate, bounds.startDate, bounds.endDate));
      if (semesterWeeks.length === 0) continue;
      const rangeStart = semesterWeeks.reduce(
        (min, week) => week.startDate < min ? week.startDate : min,
        semesterWeeks[0].startDate,
      );
      const rangeEnd = semesterWeeks.reduce(
        (max, week) => week.endDate > max ? week.endDate : max,
        semesterWeeks[0].endDate,
      );
      const clippedStart = rangeStart < bounds.startDate ? bounds.startDate : rangeStart;
      const clippedEnd = rangeEnd > bounds.endDate ? bounds.endDate : rangeEnd;
      if (clippedStart > clippedEnd) continue;
      nextDrafts = {
        ...nextDrafts,
        [semester]: paintRange(nextDrafts[semester], clippedStart, clippedEnd, type),
      };
      nextDirty = { ...nextDirty, [semester]: true };
    }
    saveDrafts(nextDrafts, nextDirty);
  };

  useEffect(() => {
    const end = () => {
      cellDragRef.current = null;
    };
    window.addEventListener("pointerup", end);
    return () => window.removeEventListener("pointerup", end);
  }, []);

  const periodsForDirection = (directionCode: string): DraftPeriod[] => {
    if (directionCode === editDirection) {
      return [...drafts[1], ...drafts[2]];
    }
    return SEMESTERS.flatMap((semester) => draftsFromCalendar(calendarFor(directionCode, semester)));
  };

  const saveMutation = useMutation({
    mutationFn: ({ semester }: SaveVariables) => {
      if (!editDirection) throw new Error("Выберите направление для редактирования");
      const calendar = calendarFor(editDirection, semester);
      const bounds = calendar
        ? { startDate: calendar.startDate, endDate: calendar.endDate }
        : semesterBounds(academicYear, semester);
      const payload: AcademicCalendarPayload = {
        academicYear,
        course,
        educationForm,
        directionCode: editDirection,
        semester,
        startDate: bounds.startDate,
        endDate: bounds.endDate,
        periods: drafts[semester].map((period) => ({
          type: period.type,
          startDate: period.startDate,
          endDate: period.endDate,
        })),
      };
      return calendar
        ? adminApi.updateAcademicCalendar(calendar.id, payload)
        : adminApi.createAcademicCalendar(payload);
    },
    onSuccess: (_, variables) => {
      setDraftState((prev) => prev.key === draftsKey
        ? { ...prev, dirty: { ...prev.dirty, [variables.semester]: false } }
        : prev);
      setSaveError(null);
      queryClient.invalidateQueries({ queryKey: ["academic-calendars"] });
    },
    onError: (error) => {
      setSaveError(error instanceof Error ? error.message : "Не удалось сохранить график");
    },
  });

  const updatePeriod = (semester: Semester, key: string, patch: Partial<DraftPeriod>) => {
    saveDrafts({
      ...drafts,
      [semester]: drafts[semester].map((period) => period.key === key ? { ...period, ...patch } : period),
    }, { ...dirty, [semester]: true });
  };

  const addPeriod = (semester: Semester) => {
    const list = drafts[semester];
    const bounds = calendarFor(editDirection, semester)
      ? {
          startDate: calendarFor(editDirection, semester)!.startDate,
          endDate: calendarFor(editDirection, semester)!.endDate,
        }
      : semesterBounds(academicYear, semester);
    const lastEnd = list.reduce((latest, period) => period.endDate > latest ? period.endDate : latest, "");
    const startDate = lastEnd ? addDays(lastEnd, 1) : bounds.startDate;
    saveDrafts({
      ...drafts,
      [semester]: [...drafts[semester], { key: newKey(), type: "THEORY", startDate, endDate: startDate }],
    }, { ...dirty, [semester]: true });
  };

  const removePeriod = (semester: Semester, key: string) => {
    saveDrafts({
      ...drafts,
      [semester]: drafts[semester].filter((period) => period.key !== key),
    }, { ...dirty, [semester]: true });
  };

  const toggleDirection = (code: string) => {
    clearSelection();
    setDirectionSelection(selectedDirections.includes(code)
      ? selectedDirections.filter((item) => item !== code)
      : [...selectedDirections, code]);
  };

  const allSelected = directions.length > 0 && selectedDirections.length === directions.length;
  const directionSummary = selectedDirections.length === 0
    ? "Выберите направления"
    : allSelected
      ? "Все направления"
      : selectedDirections.length === 1
        ? directionLabel(directions, selectedDirections[0])
        : `Выбрано направлений: ${selectedDirections.length}`;

  const renderSemesterEditor = (semester: Semester) => {
    const calendar = calendarFor(editDirection, semester);
    const bounds = calendar
      ? { startDate: calendar.startDate, endDate: calendar.endDate }
      : semesterBounds(academicYear, semester);
    return (
      <div key={semester} className="rounded-lg border border-gray-300 bg-white p-4 shadow-sm">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <h3 className="text-base font-semibold text-gray-900">
              {semester === 1 ? "Осенний семестр" : "Весенний семестр"}
            </h3>
            <p className="mt-1 text-xs text-gray-500">
              {formatDate(bounds.startDate)} — {formatDate(bounds.endDate)}
            </p>
          </div>
          <button
            type="button"
            onClick={() => addPeriod(semester)}
            disabled={!editDirection}
            className="rounded-md border border-blue-200 bg-blue-50 px-3 py-2 text-sm font-medium text-blue-700 hover:bg-blue-100 disabled:opacity-50"
          >
            + Добавить период
          </button>
        </div>

        <DragScrollArea className="mt-3">
          <table className="w-full min-w-[700px] border-collapse text-sm">
            <thead>
              <tr className="bg-gray-100 text-left text-xs uppercase text-gray-600">
                <th className="border border-gray-300 px-3 py-2">Тип периода</th>
                <th className="border border-gray-300 px-3 py-2">Дата начала</th>
                <th className="border border-gray-300 px-3 py-2">Дата окончания</th>
                <th className="border border-gray-300 px-3 py-2 text-center">Кол-во недель</th>
                <th className="border border-gray-300 px-3 py-2 text-right">Действия</th>
              </tr>
            </thead>
            <tbody>
              {drafts[semester].length === 0 ? (
                <tr>
                  <td colSpan={5} className="border border-gray-300 px-3 py-6 text-center text-sm text-gray-500">
                    Добавьте периоды: теория, сессия, практика, каникулы.
                  </td>
                </tr>
              ) : drafts[semester].map((period) => (
                <tr key={period.key} className="hover:bg-gray-50">
                  <td className="border border-gray-300 px-2 py-2">
                    <select
                      value={period.type}
                      onChange={(event) => updatePeriod(semester, period.key, { type: event.target.value as CalendarPeriodType })}
                      className="w-full rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800"
                    >
                      {PERIOD_TYPES.map((type) => (
                        <option key={type.value} value={type.value}>{type.label}</option>
                      ))}
                    </select>
                  </td>
                  <td className="border border-gray-300 px-2 py-2">
                    <input
                      type="date"
                      value={period.startDate}
                      onChange={(event) => updatePeriod(semester, period.key, { startDate: event.target.value })}
                      className="w-full rounded-md border border-gray-300 px-2 py-1.5 text-sm text-gray-800"
                    />
                  </td>
                  <td className="border border-gray-300 px-2 py-2">
                    <input
                      type="date"
                      value={period.endDate}
                      onChange={(event) => updatePeriod(semester, period.key, { endDate: event.target.value })}
                      className="w-full rounded-md border border-gray-300 px-2 py-1.5 text-sm text-gray-800"
                    />
                  </td>
                  <td className="border border-gray-300 px-3 py-2 text-center text-gray-600">
                    {countWeeks(period, weeks)}
                  </td>
                  <td className="border border-gray-300 px-2 py-2 text-right">
                    <button
                      type="button"
                      onClick={() => removePeriod(semester, period.key)}
                      className="text-sm font-medium text-red-600 hover:underline"
                    >
                      Удалить
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </DragScrollArea>

        <div className="mt-3 flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={() => saveMutation.mutate({ semester })}
            disabled={saveMutation.isPending || !dirty[semester] || !editDirection}
            className="rounded-md bg-green-600 px-4 py-2 text-sm font-semibold text-white hover:bg-green-700 disabled:opacity-50"
          >
            {saveMutation.isPending ? "Сохранение…" : "Утвердить график"}
          </button>
          {dirty[semester] ? <span className="text-xs text-amber-700">Есть несохранённые изменения</span> : null}
        </div>
      </div>
    );
  };

  return (
    <div className="min-h-screen bg-gray-100 p-4 md:p-6">
      <div className="mx-auto max-w-[1500px] space-y-5">
        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <div className="flex flex-wrap items-start justify-between gap-4 border-b border-gray-200 pb-4">
            <div>
              <h1 className="text-2xl font-bold text-gray-900">График учебного процесса</h1>
              <p className="mt-1 text-sm text-gray-500">
                {academicYear} учебный год · {EDUCATION_FORMS.find((form) => form.value === educationForm)?.label} форма обучения
              </p>
            </div>
            <button
              type="button"
              onClick={() => window.print()}
              className="rounded-md bg-blue-600 px-4 py-2 text-sm font-medium text-white shadow-sm hover:bg-blue-700"
            >
              Печать / Экспорт
            </button>
          </div>

          <div className="mt-4 flex flex-wrap items-end gap-3">
            <label className="text-xs text-gray-600">
              Учебный год
              <select
                value={academicYear}
                onChange={(event) => {
                  setAcademicYear(event.target.value);
                  clearSelection();
                }}
                className="mt-1 block min-w-32 rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800"
              >
                {YEARS.map((year) => <option key={year} value={year}>{year}</option>)}
              </select>
            </label>

            <div ref={directionMenuRef} className="relative text-xs text-gray-600">
              <span>Направления</span>
              <button
                type="button"
                onClick={() => setDirectionMenuOpen((value) => !value)}
                className="mt-1 flex min-w-80 items-center justify-between gap-2 rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800 hover:bg-gray-50"
              >
                <span className="truncate">{directionSummary}</span>
                <span className="text-gray-400">▾</span>
              </button>
              {directionMenuOpen ? (
                <div className="absolute z-30 mt-1 max-h-72 w-full min-w-80 overflow-auto rounded-md border border-gray-200 bg-white p-1 shadow-lg">
                  <label className="flex cursor-pointer items-center gap-2 rounded px-2 py-2 text-sm font-medium text-gray-800 hover:bg-gray-50">
                    <input
                      type="checkbox"
                      checked={allSelected}
                      onChange={() => {
                        clearSelection();
                        setDirectionSelection(allSelected ? [] : directions.map((direction) => direction.code));
                      }}
                      className="h-4 w-4 rounded border-gray-300 text-blue-600"
                    />
                    <span>Все направления</span>
                  </label>
                  <div className="my-1 border-t border-gray-100" />
                  {directions.length === 0 ? (
                    <div className="px-2 py-2 text-sm text-gray-500">Нет направлений</div>
                  ) : directions.map((direction) => (
                    <label key={direction.code} className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-sm text-gray-700 hover:bg-gray-50">
                      <input
                        type="checkbox"
                        checked={selectedDirections.includes(direction.code)}
                        onChange={() => toggleDirection(direction.code)}
                        className="h-4 w-4 rounded border-gray-300 text-blue-600"
                      />
                      <span className="truncate">{direction.code} — {direction.name}</span>
                    </label>
                  ))}
                  {selectedDirections.length > 0 ? (
                    <button
                      type="button"
                      onClick={() => {
                        clearSelection();
                        setDirectionSelection([]);
                      }}
                      className="mt-1 w-full rounded px-2 py-1.5 text-left text-xs text-gray-500 hover:bg-gray-50"
                    >
                      Сбросить
                    </button>
                  ) : null}
                </div>
              ) : null}
            </div>

            <label className="text-xs text-gray-600">
              Курс
              <select
                value={course}
                onChange={(event) => {
                  setCourse(Number(event.target.value));
                  clearSelection();
                }}
                className="mt-1 block rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800"
              >
                {COURSES.map((value) => <option key={value} value={value}>{value} курс</option>)}
              </select>
            </label>
            <label className="text-xs text-gray-600">
              Форма обучения
              <select
                value={educationForm}
                onChange={(event) => {
                  setEducationForm(event.target.value as EducationForm);
                  clearSelection();
                }}
                className="mt-1 block rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800"
              >
                {EDUCATION_FORMS.map((form) => <option key={form.value} value={form.value}>{form.label}</option>)}
              </select>
            </label>
          </div>
        </div>

        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-base font-semibold text-gray-900">
              {course} курс · {EDUCATION_FORMS.find((form) => form.value === educationForm)?.label}
            </h2>
            <div className="text-xs text-gray-500">
              На графике: {selectedDirections.length === 0 ? "направления не выбраны" : directionSummary}
            </div>
          </div>

          {calendarsQuery.isLoading ? (
            <div className="rounded-md border border-dashed border-gray-300 p-8 text-center text-sm text-gray-500">
              Загрузка графика…
            </div>
          ) : (
            <DragScrollArea>
              <table
                className="min-w-max border-collapse text-xs"
                onPointerDown={handleCellPointerDown}
                onPointerMove={handleCellPointerMove}
                onPointerUp={endCellSelection}
                onPointerLeave={endCellSelection}
              >
                <thead>
                  <tr>
                    <th rowSpan={2} className="sticky left-0 z-20 w-56 border border-gray-300 bg-gray-200 px-2 py-2 text-left text-gray-700">
                      Направление / Курс
                    </th>
                    {monthGroups.map((month) => (
                      <th
                        key={month.label}
                        colSpan={month.weeks.length}
                        className="border border-gray-300 border-l-2 border-l-gray-400 bg-gray-100 px-2 py-2 text-center font-semibold text-gray-700"
                      >
                        {month.label}
                      </th>
                    ))}
                  </tr>
                  <tr>
                    {weeks.map((week) => (
                      <th key={week.startDate} className="min-w-14 border border-gray-300 bg-gray-50 px-1 py-1 text-center font-normal text-gray-500">
                        <div className="font-semibold text-gray-700">{week.weekInMonth}</div>
                        <div className="whitespace-nowrap text-[10px]">{formatShort(week.startDate)}–{formatShort(week.endDate)}</div>
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {selectedDirections.length === 0 ? (
                    <tr>
                      <td colSpan={weeks.length + 1} className="border border-gray-300 px-4 py-8 text-center text-sm text-gray-500">
                        Отметьте одно или несколько направлений в выпадающем списке.
                      </td>
                    </tr>
                  ) : selectedDirections.map((directionCode) => {
                    const option = directions.find((direction) => direction.code === directionCode);
                    const periods = periodsForDirection(directionCode);
                    return (
                      <tr key={directionCode}>
                        <th className="sticky left-0 z-10 border border-gray-300 bg-gray-50 px-2 py-2 text-left font-semibold text-gray-800">
                          <div>{directionCode}</div>
                          <div className="mt-0.5 text-[10px] font-normal text-gray-500">{option?.name ?? "Направление"}</div>
                        </th>
                        {weeks.map((week) => {
                          const period = periodForWeek(periods, week);
                          const style = period ? TYPE_STYLE[period.type] : null;
                          const selected = isCellSelected(directionCode, week.startDate);
                          const cellStyle = selected
                            ? {
                                ...style?.style,
                                boxShadow: "inset 0 0 0 2px #2563eb, inset 0 0 0 9999px rgba(59, 130, 246, 0.2)",
                              }
                            : style?.style;
                          return (
                            <td
                              key={`${directionCode}-${week.startDate}`}
                              data-calendar-cell
                              data-direction={directionCode}
                              data-week-start={week.startDate}
                              data-week-end={week.endDate}
                              title={`${directionLabel(directions, directionCode)} · ${formatShort(week.startDate)}–${formatShort(week.endDate)}`}
                              style={cellStyle}
                              className={`h-9 cursor-crosshair border border-gray-300 text-center align-middle text-[11px] font-bold ${selected ? "relative" : ""}`}
                            >
                              {style?.text ?? ""}
                            </td>
                          );
                        })}
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </DragScrollArea>
          )}

          <div className="mt-4 rounded-md border border-gray-200 bg-gray-50 p-3 text-sm text-gray-700">
            <div className="flex flex-wrap items-center gap-2">
              <span className="mr-1 font-medium text-gray-800">Легенда:</span>
              {LEGEND_ITEMS.map((item) => (
                <button
                  key={item.type}
                  type="button"
                  onClick={() => applyTypeToSelection(item.type)}
                  disabled={!selection}
                  title={selection ? "Применить выбранный тип к выделенным ячейкам" : "Сначала выделите ячейки на графике"}
                  className={`inline-flex items-center gap-2 rounded-md px-2 py-1.5 text-left transition ${selection ? "hover:bg-white hover:shadow-sm" : "cursor-default opacity-60"}`}
                >
                  <span
                    className="inline-flex h-5 w-6 items-center justify-center rounded-sm border border-gray-400 text-[11px] font-bold"
                    style={TYPE_STYLE[item.type].style}
                  >
                    {TYPE_STYLE[item.type].text}
                  </span>
                  {item.label}
                </button>
              ))}
            </div>
            <div className="mt-2 flex flex-wrap items-center gap-2 border-t border-gray-200 pt-2 text-xs text-gray-600">
              {selection ? (
                <>
                  <span className="font-semibold text-blue-700">Выбрано недель: {selectedWeekCount}</span>
                  <span>{directionLabel(directions, selection.directionCode)}</span>
                  <button type="button" onClick={clearSelection} className="rounded border border-gray-300 bg-white px-2 py-1 text-gray-700 hover:bg-gray-100">
                    Снять выделение
                  </button>
                  <span className="text-gray-400">Кликните по типу в легенде, чтобы применить</span>
                </>
              ) : (
                <span>Выделите ячейки мышью, затем выберите тип в легенде. Шапку таблицы можно перетаскивать для прокрутки.</span>
              )}
            </div>
          </div>
        </div>

        {saveError ? (
          <div className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">{saveError}</div>
        ) : null}

        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <div className="border-b border-gray-200 pb-4">
            <h2 className="text-lg font-semibold text-gray-900">Настройка периодов</h2>
            <div className="mt-3 flex flex-wrap items-end gap-3">
              <label className="text-xs text-gray-600">
                Направление для редактирования
                <select
                  value={editDirection}
                  onChange={(event) => {
                    setEditDirectionState(event.target.value);
                    setSaveError(null);
                    clearSelection();
                  }}
                  disabled={selectedDirections.length === 0}
                  className="mt-1 block min-w-80 rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800 disabled:opacity-50"
                >
                  {selectedDirections.length === 0 ? <option value="">Сначала выберите направление</option> : null}
                  {selectedDirections.map((code) => (
                    <option key={code} value={code}>{directionLabel(directions, code)}</option>
                  ))}
                </select>
              </label>
              {editDirection ? (
                <div className="pb-2 text-xs text-gray-500">
                  Группы этого направления, курса и формы используют один график.
                </div>
              ) : null}
            </div>
          </div>

          <div className="mt-4 grid gap-5 xl:grid-cols-2">
            {SEMESTERS.map((semester) => renderSemesterEditor(semester))}
          </div>
        </div>
      </div>
    </div>
  );
}

function draftsFromCalendar(calendar?: AcademicCalendar): DraftPeriod[] {
  if (!calendar) return [];
  return calendar.periods.map((period) => ({
    key: period.id,
    type: period.type,
    startDate: period.startDate,
    endDate: period.endDate,
  }));
}

function paintRange(
  periods: DraftPeriod[],
  rangeStart: string,
  rangeEnd: string,
  type: CalendarPeriodType,
): DraftPeriod[] {
  const result: DraftPeriod[] = [];
  for (const period of periods) {
    if (period.endDate < rangeStart || period.startDate > rangeEnd) {
      result.push(period);
      continue;
    }
    if (period.startDate < rangeStart) {
      result.push({ ...period, key: newKey(), endDate: addDays(rangeStart, -1) });
    }
    if (period.endDate > rangeEnd) {
      result.push({ ...period, key: newKey(), startDate: addDays(rangeEnd, 1) });
    }
  }
  result.push({ key: newKey(), type, startDate: rangeStart, endDate: rangeEnd });
  result.sort((a, b) => a.startDate.localeCompare(b.startDate));

  const merged: DraftPeriod[] = [];
  for (const period of result) {
    const previous = merged[merged.length - 1];
    if (previous && previous.type === period.type && period.startDate <= addDays(previous.endDate, 1)) {
      merged[merged.length - 1] = {
        ...previous,
        endDate: period.endDate > previous.endDate ? period.endDate : previous.endDate,
      };
    } else {
      merged.push(period);
    }
  }
  return merged;
}

function periodForWeek(periods: DraftPeriod[], week: WeekColumn): DraftPeriod | undefined {
  const holiday = periods.find((period) => period.type === "HOLIDAY_DAY"
    && overlaps(week.startDate, week.endDate, period.startDate, period.endDate));
  if (holiday) return holiday;
  const thursday = addDays(week.startDate, 3);
  return periods.find((period) => period.startDate <= thursday && thursday <= period.endDate)
    ?? periods.find((period) => overlaps(week.startDate, week.endDate, period.startDate, period.endDate));
}

function countWeeks(period: DraftPeriod, weeks: WeekColumn[]) {
  if (!period.startDate || !period.endDate || period.endDate < period.startDate) return 0;
  return weeks.filter((week) => overlaps(week.startDate, week.endDate, period.startDate, period.endDate)).length;
}

function directionLabel(directions: DirectionOption[], code: string) {
  const direction = directions.find((item) => item.code === code);
  return direction ? `${direction.code} — ${direction.name}` : code;
}

function semesterBounds(academicYear: string, semester: Semester) {
  const startYear = Number(academicYear.split("/")[0]) || new Date().getFullYear();
  return semester === 1
    ? { startDate: `${startYear}-09-01`, endDate: `${startYear + 1}-02-07` }
    : { startDate: `${startYear + 1}-02-08`, endDate: `${startYear + 1}-08-31` };
}

function buildWeeks(academicYear: string): WeekColumn[] {
  const startYear = Number(academicYear.split("/")[0]) || new Date().getFullYear();
  const start = Date.UTC(startYear, 8, 1);
  const end = Date.UTC(startYear + 1, 7, 31);
  const nextSeptember = Date.UTC(startYear + 1, 8, 1);
  const counts = Array(12).fill(0) as number[];
  const result: WeekColumn[] = [];
  for (let cursor = mondayOf(start); cursor <= end; cursor += 7 * DAY) {
    const thursday = cursor + 3 * DAY;
    let monthIndex = academicMonth(thursday);
    if (thursday >= nextSeptember) monthIndex = 11;
    counts[monthIndex] += 1;
    result.push({
      startDate: fromUtc(cursor),
      endDate: fromUtc(cursor + 6 * DAY),
      monthIndex,
      weekInMonth: counts[monthIndex],
    });
  }
  return result;
}

function academicMonth(timestamp: number) {
  const month = new Date(timestamp).getUTCMonth();
  return month >= 8 ? month - 8 : month + 4;
}

function mondayOf(timestamp: number) {
  const date = new Date(timestamp);
  const shift = (date.getUTCDay() + 6) % 7;
  return timestamp - shift * DAY;
}

function overlaps(start1: string, end1: string, start2: string, end2: string) {
  return start1 <= end2 && end1 >= start2;
}

function addDays(value: string, days: number) {
  return fromUtc(toUtc(value) + days * DAY);
}

function newKey() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID();
  return `${Date.now()}-${Math.random().toString(36).slice(2)}-${Math.random().toString(36).slice(2)}`;
}

function toUtc(value: string) {
  const [year, month, day] = value.split("-").map(Number);
  return Date.UTC(year, month - 1, day);
}

function fromUtc(value: number) {
  return new Date(value).toISOString().slice(0, 10);
}

function formatShort(value: string) {
  return new Date(toUtc(value)).toLocaleDateString("ru-RU", {
    day: "2-digit",
    month: "2-digit",
    timeZone: "UTC",
  });
}

function formatDate(value: string) {
  return new Date(toUtc(value)).toLocaleDateString("ru-RU", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    timeZone: "UTC",
  });
}
