"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import type { Group, ScheduleVersion } from "@/types/schedule";
import { clearAuthSession } from "@/lib/authStorage";
import { formatWeekRange, shiftWeek } from "@/lib/date";
import MultiSelectDropdown from "@/components/ui/MultiSelectDropdown";

export type ScheduleViewMode = "group" | "faculty" | "flow";

interface Props {
  groups: Group[];
  groupId: string;
  onGroupChange: (groupId: string) => void;
  viewMode: ScheduleViewMode;
  onViewModeChange: (mode: ScheduleViewMode) => void;
  levels: string[];
  onLevelsChange: (levels: string[]) => void;
  studyForms: string[];
  onStudyFormsChange: (forms: string[]) => void;
  faculties: string[];
  selectedFaculties: string[];
  onFacultiesChange: (faculties: string[]) => void;
  courses: number[];
  selectedCourses: number[];
  onCoursesChange: (courses: number[]) => void;
  weekStart: string;
  onWeekChange: (weekStart: string) => void;
  versions: ScheduleVersion[];
  versionId: string;
  onVersionChange: (versionId: string) => void;
  onAdd: () => void;
  onPublish: () => void;
  onClear: () => void;
  onDownloadPdf: () => void;
  publishing: boolean;
  downloadingPdf: boolean;
  sidebarOpen: boolean;
  onToggleSidebar: () => void;
}

const MODES: { value: ScheduleViewMode; label: string }[] = [
  { value: "group", label: "Вид группы" },
  { value: "faculty", label: "Вид факультета" },
  { value: "flow", label: "Вид потока" },
];

const LEVEL_OPTIONS = [
  { value: "BACHELOR", label: "Бакалавриат" },
  { value: "MASTER", label: "Магистратура" },
];
const FORM_OPTIONS = [
  { value: "Очная", label: "Очная" },
  { value: "Заочная", label: "Заочная" },
  { value: "Очно-заочная", label: "Очно-заочная" },
];

export default function Toolbar({
  groups,
  groupId,
  onGroupChange,
  viewMode,
  onViewModeChange,
  levels,
  onLevelsChange,
  studyForms,
  onStudyFormsChange,
  faculties,
  selectedFaculties,
  onFacultiesChange,
  courses,
  selectedCourses,
  onCoursesChange,
  weekStart,
  onWeekChange,
  versions,
  versionId,
  onVersionChange,
  onAdd,
  onPublish,
  onClear,
  onDownloadPdf,
  publishing,
  downloadingPdf,
  sidebarOpen,
  onToggleSidebar,
}: Props) {
  const router = useRouter();

  const handleLogout = () => {
    clearAuthSession();
    router.push("/login");
  };

  const hasTarget =
    viewMode === "group"
      ? Boolean(groupId)
      : viewMode === "faculty"
        ? selectedFaculties.length > 0
        : selectedCourses.length > 0;
  const publishDisabled = publishing || (versions.length > 0 ? !versionId : !hasTarget);
  const pdfDisabled = downloadingPdf || !hasTarget;
  const noGroups = groups.length === 0;

  return (
    <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-3 shadow-sm">
      <div className="flex flex-wrap items-center gap-3">
        <div className="flex overflow-hidden rounded-md border border-gray-300">
          {MODES.map((mode, index) => (
            <button
              key={mode.value}
              type="button"
              onClick={() => onViewModeChange(mode.value)}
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

        <label className="flex items-center gap-2 text-sm text-gray-600">
          Версия
          <select
            value={versionId}
            onChange={(event) => onVersionChange(event.target.value)}
            disabled={versions.length === 0}
            className="max-w-[240px] rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500 disabled:bg-gray-100"
          >
            {versions.length === 0 ? <option value="">Нет версий</option> : null}
            {versions.map((version) => (
              <option key={version.id} value={version.id}>
                {version.name} · {version.status === "PUBLISHED" ? "опубликована" : "черновик"}
              </option>
            ))}
          </select>
        </label>

        <MultiSelectDropdown
          label="Уровень"
          options={LEVEL_OPTIONS}
          selected={levels}
          onChange={onLevelsChange}
          placeholder="Все уровни"
          className="min-w-[220px]"
        />

        <MultiSelectDropdown
          label="Форма"
          options={FORM_OPTIONS}
          selected={studyForms}
          onChange={onStudyFormsChange}
          placeholder="Все формы"
          className="min-w-[220px]"
        />

        {viewMode === "group" ? (
          <label className="flex items-center gap-2 text-sm text-gray-600">
            Группа
            <select
              value={groupId}
              onChange={(event) => onGroupChange(event.target.value)}
              disabled={noGroups}
              className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500 disabled:bg-gray-100"
            >
              {noGroups ? <option value="">Нет групп</option> : null}
              {groups.map((group) => (
                <option key={group.id} value={group.id}>
                  {group.name}
                </option>
              ))}
            </select>
          </label>
        ) : null}

        <MultiSelectDropdown
          label="Факультеты"
          options={faculties.map((item) => ({ value: item, label: item }))}
          selected={selectedFaculties}
          onChange={onFacultiesChange}
          placeholder="Все факультеты"
          className="min-w-[280px]"
        />

        <MultiSelectDropdown
          label="Курсы"
          options={courses.map((item) => ({ value: String(item), label: `${item} курс` }))}
          selected={selectedCourses.map(String)}
          onChange={(values) => onCoursesChange(values.map(Number).filter((n) => Number.isFinite(n)))}
          placeholder="Все курсы"
          className="min-w-[180px]"
        />

        <div className="flex items-center gap-1 rounded-md border border-gray-300 bg-gray-50 p-1">
          <button
            type="button"
            onClick={() => onWeekChange(shiftWeek(weekStart, -7))}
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
            onClick={() => onWeekChange(shiftWeek(weekStart, 7))}
            className="rounded px-2 py-1 text-sm text-gray-700 hover:bg-white"
            aria-label="Следующая неделя"
          >
            →
          </button>
        </div>

        <div className="ml-auto flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={onToggleSidebar}
            aria-pressed={sidebarOpen}
            title={sidebarOpen ? "Скрыть панель фильтров" : "Показать панель фильтров"}
            className={`inline-flex items-center gap-1.5 rounded-md border px-3 py-1.5 text-sm font-medium transition ${
              sidebarOpen
                ? "border-gray-300 bg-gray-100 text-gray-500 hover:bg-gray-200"
                : "border-blue-600 bg-blue-600 text-white hover:bg-blue-700"
            }`}
          >
            <svg viewBox="0 0 20 20" className="h-4 w-4" fill="currentColor" aria-hidden="true">
              <path d="M2.5 3.5a1 1 0 0 1 1-1h13a1 1 0 0 1 1 1v1.086a1 1 0 0 1-.293.707L12.5 9.5v5a1 1 0 0 1-.553.894l-3 1.5A1 1 0 0 1 7.5 16v-6.5L2.793 5.293A1 1 0 0 1 2.5 4.586V3.5Z" />
            </svg>
            Фильтр
          </button>
          <Link
            href="/admin/generator"
            className="rounded-md border border-indigo-300 bg-indigo-50 px-3 py-1.5 text-sm font-medium text-indigo-700 hover:bg-indigo-100"
          >
            ✨ Сгенерировать автоматически
          </Link>
          <Link
            href="/schedule"
            className="rounded-md border border-gray-300 px-3 py-1.5 text-sm text-gray-700 hover:bg-gray-50"
          >
            Публичное расписание
          </Link>
          {viewMode === "group" ? (
            <button
              type="button"
              onClick={onAdd}
              className="rounded-md bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
              disabled={!groupId}
            >
              Добавить пару
            </button>
          ) : null}
          <button
            type="button"
            onClick={onClear}
            className="rounded-md border border-red-300 bg-red-50 px-3 py-1.5 text-sm font-medium text-red-700 hover:bg-red-100"
          >
            Очистить расписание
          </button>
          <button
            type="button"
            onClick={onDownloadPdf}
            disabled={pdfDisabled}
            className="rounded-md border border-gray-300 px-3 py-1.5 text-sm font-medium text-gray-700 hover:bg-gray-50 disabled:opacity-50"
          >
            {downloadingPdf ? "PDF…" : "Скачать PDF"}
          </button>
          <button
            type="button"
            onClick={onPublish}
            disabled={publishDisabled}
            className="rounded-md bg-green-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-green-700 disabled:opacity-50"
          >
            {publishing ? "Публикация…" : versions.length > 0 ? "Опубликовать версию" : "Опубликовать"}
          </button>
          <button
            type="button"
            onClick={handleLogout}
            className="rounded-md border border-gray-300 px-3 py-1.5 text-sm text-gray-700 hover:bg-gray-50"
          >
            Выйти
          </button>
        </div>
      </div>
    </div>
  );
}
