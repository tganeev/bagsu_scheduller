"use client";

import { useMemo, useState } from "react";
import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { fetchApi, scheduleApi } from "@/lib/api";
import MultiSelectDropdown from "@/components/ui/MultiSelectDropdown";
import { shiftWeek } from "@/lib/date";
import { useCurrentWeek } from "@/lib/useCurrentWeek";
import type { CalendarInfo } from "@/types/academicCalendar";

const LEVEL_LABELS: Record<string, string> = {
  BACHELOR: "Бакалавриат",
  MASTER: "Магистратура",
};

interface RoomBinding {
  groupIds: string[];
  roomIds: string[];
}

interface GeneratorResult {
  generatedCount: number;
  conflictsCount: number;
  unplacedCount: number;
  unplaced: string[];
  message: string;
  versionId?: string | null;
  versionName?: string | null;
  mergedCount?: number;
  appliedConstraints?: string[];
  unplacedConstraints?: string[];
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
  const [selectedGroups, setSelectedGroups] = useState<string[]>([]);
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
  const [bindingGroups, setBindingGroups] = useState<string[]>([]);
  const [bindingRooms, setBindingRooms] = useState<string[]>([]);
  const [roomBindings, setRoomBindings] = useState<RoomBinding[]>([]);
  const [allowedPairsByStudyForm, setAllowedPairsByStudyForm] = useState<Record<string, string[]>>({});

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: () => scheduleApi.getGroups() });
  const groups = useMemo(() => groupsQuery.data ?? [], [groupsQuery.data]);
  const roomsQuery = useQuery({ queryKey: ["rooms"], queryFn: () => scheduleApi.getRooms() });
  const rooms = useMemo(
    () => [...(roomsQuery.data ?? [])].sort((a, b) => a.number.localeCompare(b.number, "ru", { numeric: true })),
    [roomsQuery.data]
  );
  const timeSlotsQuery = useQuery({ queryKey: ["time-slots"], queryFn: () => scheduleApi.getTimeSlots() });

  const calendarInfoQuery = useQuery({
    queryKey: [
      "generator-calendar-info",
      startDate,
      endDate,
      selectedFaculties.join(","),
      selectedCourses.join(","),
      selectedLevels.join(","),
      selectedStudyForms.join(","),
      selectedGroups.join(","),
    ],
    queryFn: () =>
      fetchApi<CalendarInfo>("/admin/generator/calendar-info", {
        method: "POST",
        body: JSON.stringify({
          faculties: selectedFaculties,
          courses: selectedCourses,
          levels: selectedLevels,
          studyForms: selectedStudyForms,
          groupIds: selectedGroups,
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

  const facultyGroups = useMemo(
    () => groups.filter((group) => selectedFaculties.length === 0 || selectedFaculties.includes(group.faculty)),
    [groups, selectedFaculties]
  );

  const courses = useMemo(
    () => Array.from(new Set(facultyGroups.map((group) => group.course)))
      .filter((value): value is number => typeof value === "number" && value > 0)
      .sort((a, b) => a - b),
    [facultyGroups]
  );

  const courseGroups = useMemo(
    () => facultyGroups.filter((group) => selectedCourses.length === 0 || selectedCourses.includes(group.course)),
    [facultyGroups, selectedCourses]
  );

  const levels = useMemo(
    () => Array.from(new Set(courseGroups.map((group) => group.educationLevel)))
      .filter((value): value is string => Boolean(value))
      .sort((a, b) => a.localeCompare(b, "ru")),
    [courseGroups]
  );

  const levelGroups = useMemo(
    () => courseGroups.filter((group) => selectedLevels.length === 0 || selectedLevels.includes(group.educationLevel ?? "")),
    [courseGroups, selectedLevels]
  );

  const studyForms = useMemo(
    () => Array.from(new Set(levelGroups.map((group) => group.studyForm)))
      .filter((value): value is string => Boolean(value))
      .sort((a, b) => a.localeCompare(b, "ru")),
    [levelGroups]
  );

  const availableGroups = useMemo(
    () => levelGroups.filter((group) => selectedStudyForms.length === 0 || selectedStudyForms.includes(group.studyForm ?? "")),
    [levelGroups, selectedStudyForms]
  );

  const facultyOptions = useMemo(
    () => faculties.map((value) => ({ value, label: value })),
    [faculties]
  );
  const courseOptions = useMemo(
    () => courses.map((value) => ({ value: String(value), label: `${value} курс` })),
    [courses]
  );
  const levelOptions = useMemo(
    () => levels.map((value) => ({ value, label: LEVEL_LABELS[value] ?? value })),
    [levels]
  );
  const studyFormOptions = useMemo(
    () => studyForms.map((value) => ({ value, label: value })),
    [studyForms]
  );
  const groupOptions = useMemo(
    () => availableGroups.map((group) => ({ value: group.id, label: group.name })),
    [availableGroups]
  );
  const bindingGroupOptions = useMemo(() => {
    const source = selectedGroups.length > 0
      ? availableGroups.filter((group) => selectedGroups.includes(group.id))
      : availableGroups;
    return source.map((group) => ({ value: group.id, label: group.name }));
  }, [availableGroups, selectedGroups]);
  const roomOptions = useMemo(
    () => rooms.map((room) => ({
      value: room.id,
      label: room.building ? `${room.number} — ${room.building}` : room.number,
    })),
    [rooms]
  );
  const generatorStudyForms = useMemo(() => {
    const values = new Set(["Очная", "Заочная", "Очно-заочная"]);
    groups.forEach((group) => {
      if (group.studyForm) values.add(group.studyForm);
    });
    return Array.from(values).sort((a, b) => a.localeCompare(b, "ru"));
  }, [groups]);
  const pairOptions = useMemo(() => {
    const byPairNumber = new Map<number, { value: string; label: string }>();
    [...(timeSlotsQuery.data ?? [])]
      .sort((a, b) => a.pairNumber - b.pairNumber)
      .forEach((slot) => {
        if (byPairNumber.has(slot.pairNumber)) return;
        byPairNumber.set(slot.pairNumber, {
          value: String(slot.pairNumber),
          label: `${slot.pairNumber} пара (${slot.startTime.slice(0, 5)}–${slot.endTime.slice(0, 5)})`,
        });
      });
    if (byPairNumber.size === 0) {
      return [1, 2, 3, 4, 5, 6].map((number) => ({ value: String(number), label: `${number} пара` }));
    }
    return Array.from(byPairNumber.values());
  }, [timeSlotsQuery.data]);
  const groupLabel = (id: string) => groups.find((group) => group.id === id)?.name ?? id;
  const roomLabel = (id: string) => roomOptions.find((option) => option.value === id)?.label ?? id;

  const changeFaculties = (values: string[]) => {
    setSelectedFaculties(values);
    setSelectedCourses([]);
    setSelectedLevels([]);
    setSelectedStudyForms([]);
    setSelectedGroups([]);
    setBindingGroups([]);
  };

  const changeCourses = (values: string[]) => {
    setSelectedCourses(values.map(Number).filter((value) => Number.isFinite(value)));
    setSelectedLevels([]);
    setSelectedStudyForms([]);
    setSelectedGroups([]);
    setBindingGroups([]);
  };

  const changeLevels = (values: string[]) => {
    setSelectedLevels(values);
    setSelectedStudyForms([]);
    setSelectedGroups([]);
    setBindingGroups([]);
  };

  const changeStudyForms = (values: string[]) => {
    setSelectedStudyForms(values);
    setSelectedGroups([]);
    setBindingGroups([]);
  };

  const changeGroups = (values: string[]) => {
    setSelectedGroups(values);
    setBindingGroups([]);
  };

  const changeAllowedPairs = (studyForm: string, values: string[]) => {
    setAllowedPairsByStudyForm((prev) => {
      const next = { ...prev };
      if (values.length === 0) {
        delete next[studyForm];
      } else {
        next[studyForm] = values;
      }
      return next;
    });
  };

  const addRoomBinding = () => {
    if (bindingGroups.length === 0 || bindingRooms.length === 0) return;
    setRoomBindings((prev) => [...prev, { groupIds: [...bindingGroups], roomIds: [...bindingRooms] }]);
    setBindingGroups([]);
    setBindingRooms([]);
  };

  const pendingRoomBinding = bindingGroups.length > 0 && bindingRooms.length > 0
    ? { groupIds: bindingGroups, roomIds: bindingRooms }
    : null;

  const effectiveRoomBindings = pendingRoomBinding
    ? [...roomBindings, pendingRoomBinding]
    : roomBindings;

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
          groupIds: selectedGroups,
          groupRoomBindings: effectiveRoomBindings.map((binding) => ({
            groupIds: binding.groupIds,
            roomIds: binding.roomIds,
          })),
          allowedPairsByStudyForm: Object.fromEntries(
            Object.entries(allowedPairsByStudyForm)
              .map(([studyForm, values]) => [
                studyForm,
                values.map(Number).filter((value) => Number.isFinite(value) && value > 0),
              ] as const)
              .filter(([, values]) => values.length > 0)
          ),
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
                <MultiSelectDropdown
                  className="sm:col-span-2"
                  label="Факультеты"
                  options={facultyOptions}
                  selected={selectedFaculties}
                  onChange={changeFaculties}
                  placeholder="Все факультеты"
                />
                <MultiSelectDropdown
                  label="Курсы"
                  options={courseOptions}
                  selected={selectedCourses.map(String)}
                  onChange={changeCourses}
                  placeholder="Все курсы"
                />
                <MultiSelectDropdown
                  label="Уровень"
                  options={levelOptions}
                  selected={selectedLevels}
                  onChange={changeLevels}
                  placeholder="Все уровни"
                />
                <div className="sm:col-span-2">
                  <MultiSelectDropdown
                    label="Форма обучения"
                    options={studyFormOptions}
                    selected={selectedStudyForms}
                    onChange={changeStudyForms}
                    placeholder="Все формы"
                  />
                </div>
                <div className="sm:col-span-2">
                  <MultiSelectDropdown
                    label="Группы"
                    options={groupOptions}
                    selected={selectedGroups}
                    onChange={changeGroups}
                    placeholder="Все группы"
                  />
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

                  <div>
                    <div className="mb-2 font-medium text-gray-900">Пары по формам обучения</div>
                    <p className="mb-2 text-xs text-gray-500">
                      Если для формы обучения выбраны пары, занятия её групп будут ставиться только в эти пары.
                      Пусто — доступны все пары.
                    </p>
                    <div className="grid gap-3 sm:grid-cols-2">
                      {generatorStudyForms.map((studyForm) => (
                        <MultiSelectDropdown
                          key={studyForm}
                          label={studyForm}
                          options={pairOptions}
                          selected={allowedPairsByStudyForm[studyForm] ?? []}
                          onChange={(values) => changeAllowedPairs(studyForm, values)}
                          placeholder="Все пары"
                        />
                      ))}
                    </div>
                  </div>

                  <div>
                    <div className="mb-2 font-medium text-gray-900">Аудитории для групп</div>
                    <p className="mb-2 text-xs text-gray-500">
                      Если для группы задано ограничение, генератор поставит её занятия только в выбранные аудитории.
                      Для потоковых лекций аудитория должна подходить всем группам потока.
                    </p>
                    <div className="grid gap-2 sm:grid-cols-2">
                      <MultiSelectDropdown
                        label="Группы"
                        options={bindingGroupOptions}
                        selected={bindingGroups}
                        onChange={setBindingGroups}
                        placeholder="Выберите группы"
                      />
                      <MultiSelectDropdown
                        label="Аудитории"
                        options={roomOptions}
                        selected={bindingRooms}
                        onChange={setBindingRooms}
                        placeholder="Выберите аудитории"
                      />
                    </div>
                    <button
                      type="button"
                      onClick={addRoomBinding}
                      disabled={bindingGroups.length === 0 || bindingRooms.length === 0}
                      className="mt-2 rounded-md border border-gray-300 bg-white px-3 py-2 text-sm font-medium text-gray-700 hover:bg-gray-100 disabled:opacity-50"
                    >
                      Добавить ограничение
                    </button>
                    {pendingRoomBinding ? (
                      <p className="mt-2 text-xs text-indigo-700">
                        Текущий выбор групп и аудиторий будет применён автоматически при генерации.
                      </p>
                    ) : null}
                    {roomBindings.length > 0 || pendingRoomBinding ? (
                      <ul className="mt-3 space-y-2">
                        {roomBindings.map((binding, index) => (
                          <li key={index} className="flex items-start justify-between gap-2 rounded-md border border-gray-200 bg-white p-2">
                            <div className="min-w-0 text-xs">
                              <div className="font-medium text-gray-800">
                                Группы: {binding.groupIds.map(groupLabel).join(", ")}
                              </div>
                              <div className="mt-0.5 text-gray-600">
                                Аудитории: {binding.roomIds.map(roomLabel).join(", ")}
                              </div>
                            </div>
                            <button
                              type="button"
                              onClick={() => setRoomBindings((prev) => prev.filter((_, i) => i !== index))}
                              className="shrink-0 rounded border border-gray-300 px-2 py-1 text-xs text-gray-600 hover:bg-gray-100"
                            >
                              Удалить
                            </button>
                          </li>
                        ))}
                        {pendingRoomBinding ? (
                          <li className="rounded-md border border-indigo-200 bg-indigo-50 p-2 text-xs text-indigo-800">
                            <div className="font-medium">
                              К применению: группы {pendingRoomBinding.groupIds.map(groupLabel).join(", ")}
                            </div>
                            <div className="mt-0.5">
                              Аудитории: {pendingRoomBinding.roomIds.map(roomLabel).join(", ")}
                            </div>
                          </li>
                        ) : null}
                      </ul>
                    ) : null}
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
                {result.appliedConstraints && result.appliedConstraints.length > 0 ? (
                  <div className="rounded-md border border-green-200 bg-green-50 p-3">
                    <div className="text-sm font-medium text-green-800">Учтённые ограничения</div>
                    <ul className="mt-2 list-disc pl-5 text-sm text-green-800">
                      {result.appliedConstraints.map((constraint) => (
                        <li key={constraint}>{constraint}</li>
                      ))}
                    </ul>
                  </div>
                ) : null}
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
