"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { fetchApi, scheduleApi } from "@/lib/api";
import { shiftWeek } from "@/lib/date";
import { useCurrentWeek } from "@/lib/useCurrentWeek";
import type { CalendarInfo } from "@/types/academicCalendar";

interface GeneratorResult {
  generatedCount: number;
  conflictsCount: number;
  unplacedCount: number;
  unplaced: string[];
  message: string;
  versionId?: string | null;
  versionName?: string | null;
  mergedCount?: number;
  unplacedReasons?: Record<string, number>;
}

export default function GeneratorPage() {
  const currentWeek = useCurrentWeek();
  const queryClient = useQueryClient();
  const [startDate, setStartDate] = useState(currentWeek);
  const [endDate, setEndDate] = useState(shiftWeek(currentWeek, 5));
  const [selectedFaculties, setSelectedFaculties] = useState<string[]>([]);
  const [selectedCourses, setSelectedCourses] = useState<number[]>([]);
  const [selectedLevels, setSelectedLevels] = useState<string[]>([]);
  const [selectedStudyForms, setSelectedStudyForms] = useState<string[]>([]);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [avoidTeacherConflicts, setAvoidTeacherConflicts] = useState(true);
  const [avoidRoomConflicts, setAvoidRoomConflicts] = useState(true);
  const [avoidGroupConflicts, setAvoidGroupConflicts] = useState(true);
  const [respectRoomTypes, setRespectRoomTypes] = useState(true);
  const [respectTeacherNorm, setRespectTeacherNorm] = useState(true);
  const [groupLecturesIntoStreams, setGroupLecturesIntoStreams] = useState(true);
  const [maxPairsPerDayPerGroup, setMaxPairsPerDayPerGroup] = useState("5");
  const [maxLessonsPerDay, setMaxLessonsPerDay] = useState("5");
  const [forbiddenDay, setForbiddenDay] = useState("");
  const [forbiddenTeacher, setForbiddenTeacher] = useState("");
  const [subjectPreference, setSubjectPreference] = useState("");
  const [subjectPreferenceTime, setSubjectPreferenceTime] = useState("MORNING");
  const [result, setResult] = useState<GeneratorResult | null>(null);

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: () => scheduleApi.getGroups() });
  const groups = useMemo(() => groupsQuery.data ?? [], [groupsQuery.data]);

  const calendarInfoQuery = useQuery({
    queryKey: [
      "generator-calendar-info",
      startDate,
      endDate,
      selectedFaculties.join(","),
      selectedCourses.join(","),
      selectedLevels.join(","),
      selectedStudyForms.join(","),
    ],
    queryFn: () =>
      fetchApi<CalendarInfo>("/admin/generator/calendar-info", {
        method: "POST",
        body: JSON.stringify({
          faculties: selectedFaculties,
          courses: selectedCourses,
          levels: selectedLevels,
          studyForms: selectedStudyForms,
          startDate,
          endDate,
        }),
      }),
    enabled: Boolean(startDate && endDate && endDate >= startDate),
  });
  const calendarInfo = calendarInfoQuery.data;
  const calendarBlocked = calendarInfo?.allowed === false;

  const faculties = useMemo(
    () => Array.from(new Set(groups.map((g) => g.faculty))).filter(Boolean).sort((a, b) => a.localeCompare(b, "ru")),
    [groups]
  );

  const courses = useMemo(() => {
    const relevant = groups.filter((group) => selectedFaculties.length === 0 || selectedFaculties.includes(group.faculty));
    return Array.from(new Set(relevant.map((group) => group.course)))
      .filter((value): value is number => typeof value === "number" && value > 0)
      .sort((a, b) => a - b);
  }, [selectedFaculties, groups]);

  const periodValid = Boolean(startDate && endDate && endDate >= startDate);

  const shiftPeriod = (weeks: number) => {
    const days = weeks * 7;
    setStartDate(shiftWeek(startDate, days));
    setEndDate(shiftWeek(endDate, days));
  };

  const generateMutation = useMutation({
    mutationFn: () => {
      const constraints: Record<string, unknown> = {};
      const maxPerDay = Number(maxLessonsPerDay);
      if (Number.isFinite(maxPerDay) && maxPerDay > 0) {
        constraints.max_lessons_per_day = [{ max: maxPerDay }];
      }
      if (forbiddenTeacher.trim() && forbiddenDay) {
        constraints.avoid_teacher_on_day = [{ teacher: forbiddenTeacher.trim(), day: forbiddenDay }];
      }
      if (subjectPreference.trim()) {
        constraints.subject_time_preference = [{ subject: subjectPreference.trim(), timeOfDay: subjectPreferenceTime }];
      }
      return fetchApi<GeneratorResult>("/admin/generator/run", {
        method: "POST",
        body: JSON.stringify({
          faculties: selectedFaculties,
          courses: selectedCourses,
          levels: selectedLevels,
          studyForms: selectedStudyForms,
          startDate,
          endDate,
          avoidTeacherConflicts,
          avoidRoomConflicts,
          avoidGroupConflicts,
          respectRoomTypes,
          respectTeacherNorm,
          groupLecturesIntoStreams,
          maxPairsPerDayPerGroup: Number(maxPairsPerDayPerGroup) || 5,
          constraints,
        }),
      });
    },
    onSuccess: (data) => {
      setResult(data);
      queryClient.invalidateQueries({ queryKey: ["schedule-versions"] });
      queryClient.invalidateQueries({ queryKey: ["schedule"] });
      queryClient.invalidateQueries({ queryKey: ["schedule-master"] });
    },
  });

  const builderHref = result?.versionId
    ? `/admin/schedule-builder?versionId=${result.versionId}`
    : "/admin/schedule-builder";

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-5xl flex-col gap-5">
        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <h1 className="text-2xl font-bold text-gray-900">✨ Генератор расписания</h1>
          <p className="mt-1 text-sm text-gray-500">
            Rule-based генерация черновика расписания за выбранный период. Создаётся новая версия расписания.
          </p>
        </div>

        <div className="grid gap-5 lg:grid-cols-[1fr,1fr]">
          <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
            <h2 className="text-base font-semibold text-gray-900">Параметры</h2>
            <div className="mt-4 space-y-4">
              <div className="rounded-md border border-gray-300 bg-gray-50 p-3">
                <div className="text-sm font-medium text-gray-700">Период генерации</div>
                <div className="mt-2 grid gap-2 sm:grid-cols-2">
                  <label className="text-xs text-gray-600">
                    Начало
                    <input
                      type="date"
                      value={startDate}
                      onChange={(event) => setStartDate(event.target.value)}
                      className="mt-1 w-full rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
                    />
                  </label>
                  <label className="text-xs text-gray-600">
                    Окончание
                    <input
                      type="date"
                      value={endDate}
                      onChange={(event) => setEndDate(event.target.value)}
                      className="mt-1 w-full rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none focus:border-blue-500"
                    />
                  </label>
                </div>
                <div className="mt-2 flex items-center gap-1">
                  <button type="button" onClick={() => shiftPeriod(-1)} className="rounded border border-gray-300 bg-white px-2 py-1 text-xs text-gray-700 hover:bg-gray-100">← Предыдущая неделя</button>
                  <button type="button" onClick={() => shiftPeriod(1)} className="rounded border border-gray-300 bg-white px-2 py-1 text-xs text-gray-700 hover:bg-gray-100">Следующая неделя →</button>
                </div>
                {calendarInfoQuery.isFetching ? (
                  <div className="mt-2 text-xs text-gray-500">Проверка учебного календаря…</div>
                ) : calendarInfo ? (
                  <div className={`mt-2 rounded-md border p-2 text-xs ${
                    calendarInfo.allowed
                      ? "border-green-200 bg-green-50 text-green-800"
                      : "border-red-200 bg-red-50 text-red-700"
                  }`}>
                    {calendarInfo.message}
                  </div>
                ) : null}
                {calendarInfo ? (
                  <div className="mt-2 grid grid-cols-3 gap-2 text-center text-xs">
                    <div className="rounded-md border border-gray-200 bg-white p-2">
                      <div className="text-gray-500">Задач</div>
                      <div className="text-lg font-bold text-gray-800">{calendarInfo.taskCount}</div>
                    </div>
                    <div className="rounded-md border border-gray-200 bg-white p-2">
                      <div className="text-gray-500">Преподавателей</div>
                      <div className="text-lg font-bold text-gray-800">{calendarInfo.teacherCount}</div>
                    </div>
                    <div className="rounded-md border border-gray-200 bg-white p-2">
                      <div className="text-gray-500">Аудиторий</div>
                      <div className="text-lg font-bold text-gray-800">{calendarInfo.roomCount}</div>
                    </div>
                  </div>
                ) : null}
                {!periodValid ? (
                  <div className="mt-2 text-xs text-red-600">Дата окончания не может быть раньше даты начала.</div>
                ) : null}
              </div>

              <div className="grid gap-3 sm:grid-cols-2">
                <div className="block text-sm text-gray-700 sm:col-span-2">
                  <div className="mb-2">Факультеты</div>
                  <div className="max-h-40 space-y-1 overflow-auto rounded-md border border-gray-300 p-2">
                    {faculties.map((item) => (
                      <label key={item} className="flex items-center gap-2 text-sm">
                        <input type="checkbox" checked={selectedFaculties.includes(item)} onChange={() => setSelectedFaculties((v) => v.includes(item) ? v.filter((x) => x !== item) : [...v, item])} />
                        <span>{item}</span>
                      </label>
                    ))}
                  </div>
                </div>
                <div className="block text-sm text-gray-700">
                  <div className="mb-2">Курсы</div>
                  <div className="max-h-36 space-y-1 overflow-auto rounded-md border border-gray-300 p-2">
                    {courses.map((item) => (
                      <label key={item} className="flex items-center gap-2 text-sm">
                        <input type="checkbox" checked={selectedCourses.includes(item)} onChange={() => setSelectedCourses((v) => v.includes(item) ? v.filter((x) => x !== item) : [...v, item])} />
                        <span>{item} курс</span>
                      </label>
                    ))}
                  </div>
                </div>
                <div className="block text-sm text-gray-700">
                  <div className="mb-2">Уровень</div>
                  <div className="space-y-1 rounded-md border border-gray-300 p-2">
                    {[["BACHELOR","Бакалавриат"],["MASTER","Магистратура"]].map(([value,label]) => (
                      <label key={value} className="flex items-center gap-2 text-sm">
                        <input type="checkbox" checked={selectedLevels.includes(value)} onChange={() => setSelectedLevels((v) => v.includes(value) ? v.filter((x) => x !== value) : [...v, value])} />
                        <span>{label}</span>
                      </label>
                    ))}
                  </div>
                </div>
                <div className="block text-sm text-gray-700 sm:col-span-2">
                  <div className="mb-2">Форма обучения</div>
                  <div className="space-y-1 rounded-md border border-gray-300 p-2">
                    {["Очная","Заочная","Очно-заочная"].map((value) => (
                      <label key={value} className="flex items-center gap-2 text-sm">
                        <input type="checkbox" checked={selectedStudyForms.includes(value)} onChange={() => setSelectedStudyForms((v) => v.includes(value) ? v.filter((x) => x !== value) : [...v, value])} />
                        <span>{value}</span>
                      </label>
                    ))}
                  </div>
                </div>
              </div>

              <div className="flex items-center justify-between gap-3">
                <div className="text-sm text-gray-700">Жёсткие/мягкие правила генерации</div>
                <button
                  type="button"
                  onClick={() => setSettingsOpen((v) => !v)}
                  className="rounded-md border border-gray-300 px-3 py-2 text-sm font-medium text-gray-700 hover:bg-gray-50"
                >
                  ⚙ Настройки
                </button>
              </div>

              {settingsOpen ? (
                <div className="space-y-4 rounded-md border border-gray-200 bg-gray-50 p-4 text-sm text-gray-700">
                  <div>
                    <div className="mb-2 font-medium text-gray-900">Жёсткие правила</div>
                    <div className="space-y-2">
                      {[
                        [avoidTeacherConflicts, setAvoidTeacherConflicts, "Исключать конфликты преподавателей"],
                        [avoidRoomConflicts, setAvoidRoomConflicts, "Исключать конфликты аудиторий"],
                        [avoidGroupConflicts, setAvoidGroupConflicts, "Исключать конфликты групп"],
                        [respectRoomTypes, setRespectRoomTypes, "Учитывать типы аудиторий (спортзал для физкультуры)"],
                        [respectTeacherNorm, setRespectTeacherNorm, "Учитывать норму нагрузки преподавателя (max пар/нед.)"],
                        [groupLecturesIntoStreams, setGroupLecturesIntoStreams, "Объединять одинаковые лекции в потоки (одна пара для нескольких групп)"],
                      ].map(([value, setter, label], i) => (
                        <label key={i} className="flex items-center gap-2">
                          <input type="checkbox" checked={value as boolean} onChange={(e) => (setter as (v: boolean) => void)(e.target.checked)} />
                          <span>{label as string}</span>
                        </label>
                      ))}
                    </div>
                  </div>

                  <div>
                    <div className="mb-2 font-medium text-gray-900">Мягкие/настраиваемые правила</div>
                    <div className="grid gap-2 sm:grid-cols-2">
                      <label className="block">
                        <span className="mb-1 block text-xs text-gray-600">Максимум пар у группы в день (жёсткий лимит)</span>
                        <input value={maxPairsPerDayPerGroup} onChange={(e) => setMaxPairsPerDayPerGroup(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm" />
                        <span className="mt-1 block text-[11px] text-gray-500">При 4 парах в день — не более 20 пар в неделю.</span>
                      </label>
                      <label className="block">
                        <span className="mb-1 block text-xs text-gray-600">Мягкий лимит пар у группы в день</span>
                        <input value={maxLessonsPerDay} onChange={(e) => setMaxLessonsPerDay(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm" />
                      </label>
                    </div>
                    <div className="mt-3 grid gap-2 sm:grid-cols-2">
                      <label className="block">
                        <span className="mb-1 block text-xs text-gray-600">Не ставить преподавателя</span>
                        <input value={forbiddenTeacher} onChange={(e) => setForbiddenTeacher(e.target.value)} placeholder="Фамилия/имя" className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm" />
                      </label>
                      <label className="block">
                        <span className="mb-1 block text-xs text-gray-600">в день</span>
                        <select value={forbiddenDay} onChange={(e) => setForbiddenDay(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm">
                          <option value="">Не задано</option>
                          <option value="MONDAY">Понедельник</option>
                          <option value="TUESDAY">Вторник</option>
                          <option value="WEDNESDAY">Среда</option>
                          <option value="THURSDAY">Четверг</option>
                          <option value="FRIDAY">Пятница</option>
                          <option value="SATURDAY">Суббота</option>
                        </select>
                      </label>
                    </div>
                    <div className="mt-3 grid gap-2 sm:grid-cols-2">
                      <label className="block">
                        <span className="mb-1 block text-xs text-gray-600">Предпочтение по дисциплине</span>
                        <input value={subjectPreference} onChange={(e) => setSubjectPreference(e.target.value)} placeholder="Название содержит..." className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm" />
                      </label>
                      <label className="block">
                        <span className="mb-1 block text-xs text-gray-600">время</span>
                        <select value={subjectPreferenceTime} onChange={(e) => setSubjectPreferenceTime(e.target.value)} className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm">
                          <option value="MORNING">Утро (1-2 пара)</option>
                          <option value="AFTERNOON">После обеда (с 3 пары)</option>
                        </select>
                      </label>
                    </div>
                  </div>
                </div>
              ) : null}

              <button
                type="button"
                onClick={() => generateMutation.mutate()}
                disabled={generateMutation.isPending || !periodValid || calendarBlocked}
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
                <div className="grid gap-3 sm:grid-cols-4">
                  <div className="rounded-md bg-green-50 p-3"><div className="text-xs text-green-700">Сгенерировано</div><div className="text-2xl font-bold text-green-800">{result.generatedCount}</div></div>
                  <div className="rounded-md bg-indigo-50 p-3"><div className="text-xs text-indigo-700">Объединено в потоки</div><div className="text-2xl font-bold text-indigo-800">{result.mergedCount ?? 0}</div></div>
                  <div className="rounded-md bg-blue-50 p-3"><div className="text-xs text-blue-700">Конфликты</div><div className="text-2xl font-bold text-blue-800">{result.conflictsCount}</div></div>
                  <div className="rounded-md bg-amber-50 p-3"><div className="text-xs text-amber-700">Не размещено</div><div className="text-2xl font-bold text-amber-800">{result.unplacedCount}</div></div>
                </div>
                {result.versionName ? (
                  <div className="rounded-md border border-indigo-200 bg-indigo-50 p-3 text-sm text-indigo-800">
                    Создана версия: <span className="font-semibold">{result.versionName}</span>. Это черновик — проверьте и опубликуйте его в конструкторе.
                  </div>
                ) : null}
                <div className="text-sm text-gray-700">{result.message}</div>
                {result.unplacedReasons && Object.keys(result.unplacedReasons).length > 0 ? (
                  <div className="rounded-md border border-amber-200 bg-amber-50 p-3">
                    <div className="text-sm font-medium text-amber-800">Причины неразмещения</div>
                    <ul className="mt-2 list-disc pl-5 text-sm text-amber-800">
                      {Object.entries(result.unplacedReasons).map(([reason, count]) => (
                        <li key={reason}>{reason}: {count}</li>
                      ))}
                    </ul>
                  </div>
                ) : null}
                {result.unplaced.length > 0 ? (
                  <details className="rounded-md border border-amber-200 bg-amber-50 p-3">
                    <summary className="cursor-pointer text-sm font-medium text-amber-800">Неразмещенные пары ({result.unplaced.length})</summary>
                    <ul className="mt-2 list-disc pl-5 text-sm text-amber-800">
                      {result.unplaced.map((item, i) => <li key={i}>{item}</li>)}
                    </ul>
                  </details>
                ) : null}
                <div className="flex flex-wrap gap-2">
                  <Link href={builderHref} className="rounded-md bg-green-600 px-4 py-2 text-sm font-medium text-white hover:bg-green-700">
                    Открыть версию в конструкторе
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
