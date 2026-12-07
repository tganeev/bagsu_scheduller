"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import type { Group } from "@/types/schedule";
import { clearAuthSession } from "@/lib/authStorage";
import { formatWeekRange, shiftWeek } from "@/lib/date";

export type ScheduleViewMode = "group" | "master";

interface Props {
  groups: Group[];
  groupId: string;
  onGroupChange: (groupId: string) => void;
  viewMode: ScheduleViewMode;
  onViewModeChange: (mode: ScheduleViewMode) => void;
  faculty: string;
  faculties: string[];
  onFacultyChange: (faculty: string) => void;
  weekStart: string;
  onWeekChange: (weekStart: string) => void;
  onAdd: () => void;
  onPublish: () => void;
  onClear: () => void;
  publishing: boolean;
}

export default function Toolbar({
  groups,
  groupId,
  onGroupChange,
  viewMode,
  onViewModeChange,
  faculty,
  faculties,
  onFacultyChange,
  weekStart,
  onWeekChange,
  onAdd,
  onPublish,
  onClear,
  publishing,
}: Props) {
  const router = useRouter();

  const handleLogout = () => {
    clearAuthSession();
    router.push("/login");
  };

  return (
    <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-3 shadow-sm">
      <div className="flex flex-wrap items-center gap-3">
        <div className="flex overflow-hidden rounded-md border border-gray-300">
          <button
            type="button"
            onClick={() => onViewModeChange("group")}
            className={`px-3 py-1.5 text-sm font-medium transition ${
              viewMode === "group"
                ? "bg-blue-600 text-white"
                : "bg-white text-gray-700 hover:bg-gray-50"
            }`}
          >
            Вид группы
          </button>
          <button
            type="button"
            onClick={() => onViewModeChange("master")}
            className={`border-l border-gray-300 px-3 py-1.5 text-sm font-medium transition ${
              viewMode === "master"
                ? "bg-blue-600 text-white"
                : "bg-white text-gray-700 hover:bg-gray-50"
            }`}
          >
            Вид потока
          </button>
        </div>

        {viewMode === "group" ? (
          <label className="flex items-center gap-2 text-sm text-gray-600">
            Группа
            <select
              value={groupId}
              onChange={(event) => onGroupChange(event.target.value)}
              className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
            >
              {groups.map((group) => (
                <option key={group.id} value={group.id}>
                  {group.name}
                </option>
              ))}
            </select>
          </label>
        ) : (
          <label className="flex items-center gap-2 text-sm text-gray-600">
            Поток / факультет
            <select
              value={faculty}
              onChange={(event) => onFacultyChange(event.target.value)}
              className="rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
            >
              {faculties.map((item) => (
                <option key={item} value={item}>
                  {item}
                </option>
              ))}
            </select>
          </label>
        )}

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
            onClick={onPublish}
            disabled={publishing || (viewMode === "group" ? !groupId : !faculty)}
            className="rounded-md bg-green-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-green-700 disabled:opacity-50"
          >
            {publishing ? "Публикация…" : "Опубликовать"}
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
