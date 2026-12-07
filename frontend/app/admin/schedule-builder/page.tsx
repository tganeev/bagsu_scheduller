"use client";

import { useEffect, useMemo, useState } from "react";
import {
  DndContext,
  DragOverlay,
  PointerSensor,
  closestCenter,
  pointerWithin,
  useSensor,
  useSensors,
  type CollisionDetection,
  type DragEndEvent,
  type DragStartEvent,
} from "@dnd-kit/core";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, scheduleApi } from "@/lib/api";
import { getWeekDates } from "@/lib/date";
import { useCurrentWeek } from "@/lib/useCurrentWeek";
import { useScheduleStore } from "@/lib/scheduleStore";
import { useToastStore } from "@/lib/toastStore";
import type {
  ScheduleEntry,
  ScheduleEntryPayload,
  TimeSlot,
} from "@/types/schedule";
import Toolbar, { type ScheduleViewMode } from "@/components/schedule/Toolbar";
import Palette from "@/components/schedule/Palette";
import ScheduleGrid from "@/components/schedule/ScheduleGrid";
import MasterScheduleGrid from "@/components/schedule/MasterScheduleGrid";
import EntryModal, { type EntryModalState } from "@/components/schedule/EntryModal";
import ClearScheduleModal from "@/components/schedule/ClearScheduleModal";
import ToastContainer from "@/components/ui/ToastContainer";

type DragData =
  | { type: "entry"; entryId: string }
  | { type: "subject"; subjectId: string }
  | { type: "teacher"; teacherId: string }
  | { type: "cell"; date: string; timeSlotId: string; pairNumber: number };

const collisionDetection: CollisionDetection = (args) => {
  const pointerCollisions = pointerWithin(args);
  return pointerCollisions.length > 0 ? pointerCollisions : closestCenter(args);
};

export default function ScheduleBuilderPage() {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((state) => state.push);

  const [groupId, setGroupId] = useState("");
  const [viewMode, setViewMode] = useState<ScheduleViewMode>("group");
  const [faculty, setFaculty] = useState("");
  const currentWeek = useCurrentWeek();
  const [weekOverride, setWeekOverride] = useState<string | null>(null);
  const weekStart = weekOverride ?? currentWeek;
  const [modal, setModal] = useState<EntryModalState | null>(null);
  const [activeDrag, setActiveDrag] = useState<DragData | null>(null);
  const [conflictKey, setConflictKey] = useState<string | null>(null);
  const [clearOpen, setClearOpen] = useState(false);

  const entries = useScheduleStore((state) => state.entries);
  const setEntries = useScheduleStore((state) => state.setEntries);
  const removeEntry = useScheduleStore((state) => state.removeEntry);
  const moveEntry = useScheduleStore((state) => state.moveEntry);

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: scheduleApi.getGroups });
  const subjectsQuery = useQuery({ queryKey: ["subjects"], queryFn: scheduleApi.getSubjects });
  const teachersQuery = useQuery({ queryKey: ["teachers"], queryFn: scheduleApi.getTeachers });
  const roomsQuery = useQuery({ queryKey: ["rooms"], queryFn: scheduleApi.getRooms });
  const timeSlotsQuery = useQuery({ queryKey: ["time-slots"], queryFn: scheduleApi.getTimeSlots });

  const groups = useMemo(() => groupsQuery.data ?? [], [groupsQuery.data]);
  const subjects = subjectsQuery.data ?? [];
  const teachers = teachersQuery.data ?? [];
  const rooms = roomsQuery.data ?? [];
  const timeSlots = timeSlotsQuery.data ?? [];
  const activeGroupId = groupId || groups[0]?.id || "";
  const faculties = useMemo(
    () => Array.from(new Set(groups.map((group) => group.faculty))).sort((a, b) => a.localeCompare(b, "ru")),
    [groups]
  );
  const activeFaculty = faculty || faculties[0] || "";
  const masterGroups = useMemo(
    () => groups.filter((group) => group.faculty === activeFaculty),
    [groups, activeFaculty]
  );

  const weekKey = ["schedule", activeGroupId, weekStart] as const;
  const masterKey = ["schedule-master", activeFaculty, weekStart] as const;

  const weekQuery = useQuery({
    queryKey: weekKey,
    queryFn: () => scheduleApi.getWeek(activeGroupId, weekStart),
    enabled: Boolean(viewMode === "group" && activeGroupId && weekStart),
  });

  const masterQuery = useQuery({
    queryKey: masterKey,
    queryFn: () => scheduleApi.getMasterView(activeFaculty, weekStart),
    enabled: Boolean(viewMode === "master" && activeFaculty && weekStart),
  });

  useEffect(() => {
    if (viewMode !== "group") return;
    setEntries([]);
  }, [activeGroupId, weekStart, setEntries, viewMode]);

  useEffect(() => {
    if (viewMode !== "group" || !weekQuery.data) return;
    setEntries(weekQuery.data);
  }, [weekQuery.data, setEntries, viewMode]);

  const flashCell = (date: string, timeSlotId: string) => {
    setConflictKey(`${date}-${timeSlotId}`);
    setTimeout(() => setConflictKey(null), 900);
  };

  const createMutation = useMutation({
    mutationFn: (payload: ScheduleEntryPayload) => scheduleApi.create(payload),
    onSuccess: () => {
      pushToast("Пара добавлена", "success");
      queryClient.invalidateQueries({ queryKey: weekKey });
    },
  });

  const updateMutation = useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: ScheduleEntryPayload }) =>
      scheduleApi.update(id, payload),
    onSuccess: () => {
      pushToast("Пара сохранена", "success");
      queryClient.invalidateQueries({ queryKey: weekKey });
    },
  });

  const moveMutation = useMutation({
    mutationFn: ({
      entry,
      date,
      timeSlot,
    }: {
      entry: ScheduleEntry;
      date: string;
      timeSlot: TimeSlot;
    }) =>
      scheduleApi.update(entry.id, {
        date,
        timeSlotId: timeSlot.id,
        groupId: entry.group.id,
        subjectId: entry.subject.id,
        teacherId: entry.teacher.id,
        roomId: entry.room.id,
        lessonType: entry.lessonType,
        status: entry.status,
      }),
    onMutate: async ({ entry, date, timeSlot }) => {
      await queryClient.cancelQueries({ queryKey: weekKey });
      const previous = useScheduleStore.getState().entries;
      moveEntry(entry.id, date, timeSlot);
      return { previous };
    },
    onError: (error, variables, context) => {
      if (context?.previous) {
        setEntries(context.previous);
      }
      flashCell(variables.date, variables.timeSlot.id);
      pushToast(
        error instanceof ApiError ? error.message : "Не удалось перенести пару",
        "error"
      );
    },
    onSuccess: () => {
      pushToast("Пара перенесена", "success");
    },
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: weekKey });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => scheduleApi.remove(id),
    onMutate: async (id) => {
      await queryClient.cancelQueries({ queryKey: weekKey });
      const previous = useScheduleStore.getState().entries;
      removeEntry(id);
      return { previous };
    },
    onError: (error, _id, context) => {
      if (context?.previous) {
        setEntries(context.previous);
      }
      pushToast(
        error instanceof ApiError ? error.message : "Не удалось удалить пару",
        "error"
      );
    },
    onSuccess: () => {
      pushToast("Пара удалена", "success");
    },
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: weekKey });
    },
  });

  const publishMutation = useMutation({
    mutationFn: () =>
      viewMode === "master"
        ? scheduleApi.publish(weekStart, undefined, activeFaculty)
        : scheduleApi.publish(weekStart, activeGroupId),
    onSuccess: (result) => {
      pushToast(result.message, "success");
      queryClient.invalidateQueries({ queryKey: weekKey });
      queryClient.invalidateQueries({ queryKey: masterKey });
    },
    onError: (error) => {
      pushToast(
        error instanceof ApiError ? error.message : "Не удалось опубликовать расписание",
        "error"
      );
    },
  });

  const clearMutation = useMutation({
    mutationFn: (payload: {
      startDate: string;
      endDate: string;
      faculty?: string;
      groupIds?: string[];
    }) => scheduleApi.bulkDelete(payload),
    onSuccess: (result) => {
      pushToast(result.message, "success");
      setClearOpen(false);
      queryClient.invalidateQueries({ queryKey: ["schedule"] });
      queryClient.invalidateQueries({ queryKey: ["schedule-master"] });
    },
    onError: (error) => {
      pushToast(
        error instanceof ApiError ? error.message : "Не удалось очистить расписание",
        "error"
      );
    },
  });

  const sensors = useSensors(
    useSensor(PointerSensor, {
      activationConstraint: { distance: 6 },
    })
  );

  const handleDragStart = (event: DragStartEvent) => {
    if (viewMode !== "group") return;
    const data = event.active.data.current as DragData | undefined;
    setActiveDrag(data ?? null);
  };

  const handleDragEnd = (event: DragEndEvent) => {
    const activeData = event.active.data.current as DragData | undefined;
    const overData = event.over?.data.current as DragData | undefined;
    setActiveDrag(null);
    if (viewMode !== "group") return;

    if (!activeData || !overData || overData.type !== "cell") return;

    const { date, timeSlotId } = overData;
    const timeSlot = timeSlots.find((item) => item.id === timeSlotId);
    if (!timeSlot) return;

    const occupied = entries.some(
      (entry) => entry.date === date && entry.timeSlot?.id === timeSlotId
    );

    if (activeData.type === "entry") {
      const entry = entries.find((item) => item.id === activeData.entryId);
      if (!entry) return;
      if (entry.date === date && entry.timeSlot?.id === timeSlotId) return;

      if (occupied) {
        flashCell(date, timeSlotId);
        pushToast("В этой ячейке уже есть пара", "error");
        return;
      }

      moveMutation.mutate({ entry, date, timeSlot });
      return;
    }

    if (activeData.type === "subject" || activeData.type === "teacher") {
      if (occupied) {
        flashCell(date, timeSlotId);
        pushToast("В этой ячейке уже есть пара", "error");
        return;
      }

      setModal({
        date,
        timeSlotId,
        subjectId: activeData.type === "subject" ? activeData.subjectId : undefined,
        teacherId: activeData.type === "teacher" ? activeData.teacherId : undefined,
      });
    }
  };

  const openAddModal = (date?: string, timeSlot?: TimeSlot) => {
    const targetSlot = timeSlot ?? timeSlots[0];
    if (!targetSlot || !weekStart) return;
    setModal({
      date: date ?? getWeekDates(weekStart)[0],
      timeSlotId: targetSlot.id,
    });
  };

  const handleSave = async (payload: ScheduleEntryPayload) => {
    if (modal?.entry) {
      await updateMutation.mutateAsync({ id: modal.entry.id, payload });
    } else {
      await createMutation.mutateAsync(payload);
    }
  };

  const handleEdit = (entry: ScheduleEntry) => {
    setModal({
      date: entry.date,
      timeSlotId: entry.timeSlot.id,
      entry,
    });
  };

  const activeEntry =
    activeDrag?.type === "entry"
      ? entries.find((entry) => entry.id === activeDrag.entryId)
      : undefined;
  const activeSubject =
    activeDrag?.type === "subject"
      ? subjects.find((subject) => subject.id === activeDrag.subjectId)
      : undefined;
  const activeTeacher =
    activeDrag?.type === "teacher"
      ? teachers.find((teacher) => teacher.id === activeDrag.teacherId)
      : undefined;

  const selectedGroup = groups.find((group) => group.id === activeGroupId);

  return (
    <div className="min-h-screen bg-gray-100 p-3 font-sans md:p-6">
      <div className="mx-auto flex max-w-[1500px] flex-col gap-4">
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Конструктор расписания</h1>
          <p className="mt-1 text-sm text-gray-500">
            Создавайте пары вручную, перетаскивайте карточки и публикуйте неделю.
          </p>
        </div>

        <Toolbar
          groups={groups}
          groupId={activeGroupId}
          onGroupChange={setGroupId}
          viewMode={viewMode}
          onViewModeChange={setViewMode}
          faculty={activeFaculty}
          faculties={faculties}
          onFacultyChange={setFaculty}
          weekStart={weekStart}
          onWeekChange={setWeekOverride}
          onAdd={() => openAddModal()}
          onPublish={() => publishMutation.mutate()}
          onClear={() => setClearOpen(true)}
          publishing={publishMutation.isPending}
        />

        {viewMode === "group" ? (
          <DndContext
            sensors={sensors}
            collisionDetection={collisionDetection}
            onDragStart={handleDragStart}
            onDragEnd={handleDragEnd}
            onDragCancel={() => setActiveDrag(null)}
          >
            <div className="flex flex-col gap-4 lg:flex-row">
              <Palette subjects={subjects} teachers={teachers} />

              <div className="min-w-0 flex-1">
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
                    entries={entries}
                    editable
                    conflictKey={conflictKey}
                    onAdd={openAddModal}
                    onEdit={handleEdit}
                    onDelete={(entry) => deleteMutation.mutate(entry.id)}
                  />
                )}
              </div>
            </div>

            <DragOverlay dropAnimation={null}>
              {activeEntry ? (
                <div className="w-56 rounded-md border border-gray-300 bg-white p-2 text-sm shadow-lg">
                  <div className="font-semibold text-gray-900">{activeEntry.subject.name}</div>
                  <div className="text-xs text-gray-500">
                    {activeEntry.teacher.lastName} · ауд. {activeEntry.room.number}
                  </div>
                </div>
              ) : activeSubject || activeTeacher ? (
                <div className="rounded-md border border-blue-300 bg-white px-3 py-2 text-sm font-medium text-gray-800 shadow-lg">
                  {activeSubject?.name ??
                    `${activeTeacher?.lastName ?? ""} ${activeTeacher?.firstName ?? ""}`}
                </div>
              ) : null}
            </DragOverlay>
          </DndContext>
        ) : (
          <div className="min-w-0">
            {!activeFaculty || !weekStart || masterQuery.isPending ? (
              <div className="rounded-lg border border-gray-300 bg-white p-10 text-center text-sm text-gray-500">
                Загрузка расписания потока…
              </div>
            ) : masterQuery.isError ? (
              <div className="rounded-lg border border-red-200 bg-red-50 p-6 text-sm text-red-700">
                Не удалось загрузить расписание потока:{" "}
                {masterQuery.error instanceof Error ? masterQuery.error.message : "ошибка"}
              </div>
            ) : (
              <MasterScheduleGrid
                weekStart={weekStart}
                timeSlots={timeSlots}
                groups={masterGroups}
                entries={masterQuery.data ?? []}
              />
            )}
          </div>
        )}
      </div>

      <EntryModal
        key={
          modal
            ? `${modal.date}-${modal.timeSlotId}-${modal.entry?.id ?? modal.subjectId ?? ""}-${modal.teacherId ?? ""}`
            : "closed"
        }
        state={modal}
        group={selectedGroup}
        subjects={subjects}
        teachers={teachers}
        rooms={rooms}
        timeSlots={timeSlots}
        onClose={() => setModal(null)}
        onSave={handleSave}
      />

      {clearOpen ? (
        <ClearScheduleModal
          open={clearOpen}
          groups={groups}
          faculties={faculties}
          weekStart={weekStart}
          deleting={clearMutation.isPending}
          onClose={() => setClearOpen(false)}
          onConfirm={(payload) => clearMutation.mutateAsync(payload)}
        />
      ) : null}

      <ToastContainer />
    </div>
  );
}
