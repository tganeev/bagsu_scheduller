"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  flexRender,
  getCoreRowModel,
  getSortedRowModel,
  useReactTable,
  type ColumnDef,
  type SortingState,
} from "@tanstack/react-table";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { adminApi } from "@/lib/adminApi";
import type { CurriculumItem } from "@/types/admin";

const schema = z
  .object({
    subjectId: z.string().min(1, "Выберите дисциплину"),
    totalHours: z.number().int().min(1, "Укажите общее количество часов"),
    lectureHours: z.number().int().min(0),
    practiceHours: z.number().int().min(0),
  })
  .refine((values) => values.lectureHours + values.practiceHours <= values.totalHours, {
    message: "Лекции и практики не могут превышать общее количество часов",
    path: ["totalHours"],
  });

type FormValues = z.infer<typeof schema>;

export default function CurriculumPage() {
  const queryClient = useQueryClient();
  const [groupId, setGroupId] = useState("");
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<CurriculumItem | null>(null);
  const [sorting, setSorting] = useState<SortingState>([]);
  const [error, setError] = useState("");

  const groupsQuery = useQuery({ queryKey: ["groups"], queryFn: adminApi.getGroups });
  const subjectsQuery = useQuery({ queryKey: ["subjects"], queryFn: adminApi.getSubjects });
  const groups = groupsQuery.data ?? [];
  const subjects = subjectsQuery.data ?? [];
  const activeGroupId = groupId || groups[0]?.id || "";

  const curriculumQuery = useQuery({
    queryKey: ["admin", "curriculum", activeGroupId],
    queryFn: () => adminApi.getCurriculum(activeGroupId),
    enabled: Boolean(activeGroupId),
  });
  const items = curriculumQuery.data?.items ?? [];

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { subjectId: "", totalHours: 36, lectureHours: 18, practiceHours: 18 },
  });

  const createMutation = useMutation({
    mutationFn: (values: FormValues) =>
      adminApi.createCurriculum({ groupId: activeGroupId, ...values }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["admin", "curriculum", activeGroupId] });
      await queryClient.invalidateQueries({ queryKey: ["admin", "dashboard-stats"] });
      setOpen(false);
      setError("");
    },
    onError: (mutationError) => {
      setError(mutationError instanceof Error ? mutationError.message : "Не удалось сохранить план");
    },
  });

  const updateMutation = useMutation({
    mutationFn: (values: FormValues) =>
      adminApi.updateCurriculum(editing?.id ?? "", { groupId: activeGroupId, ...values }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["admin", "curriculum", activeGroupId] });
      await queryClient.invalidateQueries({ queryKey: ["admin", "dashboard-stats"] });
      setOpen(false);
      setEditing(null);
      setError("");
    },
    onError: (mutationError) => {
      setError(mutationError instanceof Error ? mutationError.message : "Не удалось сохранить план");
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => adminApi.deleteCurriculum(id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["admin", "curriculum", activeGroupId] });
      await queryClient.invalidateQueries({ queryKey: ["admin", "dashboard-stats"] });
    },
  });

  const usedSubjectIds = new Set(items.map((item) => item.subjectId));

  const openCreate = () => {
    setEditing(null);
    setError("");
    form.reset({ subjectId: "", totalHours: 36, lectureHours: 18, practiceHours: 18 });
    setOpen(true);
  };

  const openEdit = (item: CurriculumItem) => {
    setEditing(item);
    setError("");
    form.reset({
      subjectId: item.subjectId,
      totalHours: item.totalHours,
      lectureHours: item.lectureHours,
      practiceHours: item.practiceHours,
    });
    setOpen(true);
  };

  const handleDelete = (item: CurriculumItem) => {
    if (window.confirm("Удалить дисциплину из учебного плана?")) {
      deleteMutation.mutate(item.id);
    }
  };

  const columns: ColumnDef<CurriculumItem>[] = [
    { accessorKey: "subjectName", header: "Дисциплина" },
    { accessorKey: "totalHours", header: "Всего" },
    { accessorKey: "lectureHours", header: "План (ЛК)" },
    { accessorKey: "practiceHours", header: "План (ПЗ)" },
    { accessorKey: "actualLectureHours", header: "Факт (ЛК)" },
    { accessorKey: "actualPracticeHours", header: "Факт (ПЗ)" },
    {
      id: "completion",
      header: "Выполнение",
      cell: ({ row }) => {
        const item = row.original;
        const percent = item.totalHours === 0 ? 0 : (item.actualTotalHours / item.totalHours) * 100;
        const isOver = item.actualTotalHours > item.totalHours;
        const isDone = item.actualTotalHours >= item.totalHours;
        const barClass = isOver
          ? "bg-red-500"
          : isDone
            ? "bg-green-500"
            : percent >= 60
              ? "bg-yellow-400"
              : "bg-orange-400";
        const textClass = isOver
          ? "text-red-600"
          : isDone
            ? "text-green-700"
            : "text-yellow-700";
        return (
          <div className="min-w-[150px]">
            <div className="mb-1 flex justify-between text-xs">
              <span className={textClass}>
                {item.actualTotalHours} / {item.totalHours} ч.
              </span>
              <span className={textClass}>{Math.round(percent)}%</span>
            </div>
            <div className="h-2 overflow-hidden rounded bg-gray-200">
              <div
                className={`h-full ${barClass}`}
                style={{ width: `${Math.min(100, Math.max(0, percent))}%` }}
              />
            </div>
            {isOver ? <div className="mt-1 text-xs text-red-600">Перебор</div> : null}
          </div>
        );
      },
    },
    {
      id: "actions",
      header: "Действия",
      enableSorting: false,
      cell: ({ row }) => (
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => openEdit(row.original)}
            className="rounded border border-gray-300 px-2 py-1 text-xs text-gray-700 hover:bg-gray-50"
          >
            Изменить
          </button>
          <button
            type="button"
            onClick={() => handleDelete(row.original)}
            className="rounded border border-red-200 px-2 py-1 text-xs text-red-600 hover:bg-red-50"
          >
            Удалить
          </button>
        </div>
      ),
    },
  ];

  const table = useReactTable({
    data: items,
    columns,
    state: { sorting },
    onSortingChange: setSorting,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
  });

  const submit = form.handleSubmit((values) => {
    setError("");
    if (editing) {
      updateMutation.mutate(values);
    } else {
      createMutation.mutate(values);
    }
  });

  const availableSubjects = editing
    ? subjects
    : subjects.filter((subject) => !usedSubjectIds.has(subject.id));

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-6xl flex-col gap-4">
        <div className="rounded-lg border border-gray-300 bg-white p-4 shadow-sm">
          <h1 className="text-2xl font-bold text-gray-900">Учебные планы</h1>
          <p className="mt-1 text-sm text-gray-500">
            Плановая нагрузка по группе и фактическое выполнение из расписания.
          </p>
        </div>

        <div className="flex flex-col gap-4 lg:flex-row">
          <div className="w-full rounded-lg border border-gray-300 bg-white p-4 shadow-sm lg:w-72">
            <label className="block text-sm font-medium text-gray-700">
              Группа
              <select
                value={activeGroupId}
                onChange={(event) => setGroupId(event.target.value)}
                className="mt-2 w-full rounded-md border border-gray-300 px-3 py-2 text-sm outline-none focus:border-blue-500"
              >
                {groups.map((group) => (
                  <option key={group.id} value={group.id}>
                    {group.name}
                  </option>
                ))}
              </select>
            </label>
            <button
              type="button"
              onClick={openCreate}
              disabled={!activeGroupId || availableSubjects.length === 0}
              className="mt-4 w-full rounded-md bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
            >
              Добавить дисциплину в план
            </button>
            {availableSubjects.length === 0 && subjects.length > 0 ? (
              <p className="mt-2 text-xs text-gray-500">Все дисциплины уже добавлены в план.</p>
            ) : null}
          </div>

          <div className="min-w-0 flex-1 overflow-x-auto rounded-lg border border-gray-300 bg-white shadow-sm">
            <table className="w-full min-w-[980px] text-left text-sm">
              <thead className="bg-gray-50 text-xs uppercase tracking-wide text-gray-500">
                {table.getHeaderGroups().map((headerGroup) => (
                  <tr key={headerGroup.id}>
                    {headerGroup.headers.map((header) => (
                      <th key={header.id} className="px-4 py-3 font-medium">
                        {header.isPlaceholder ? null : (
                          <button
                            type="button"
                            onClick={header.column.getToggleSortingHandler()}
                            className={header.column.getCanSort() ? "hover:text-gray-800" : ""}
                          >
                            {flexRender(header.column.columnDef.header, header.getContext())}
                            {header.column.getIsSorted() === "asc"
                              ? " ↑"
                              : header.column.getIsSorted() === "desc"
                                ? " ↓"
                                : ""}
                          </button>
                        )}
                      </th>
                    ))}
                  </tr>
                ))}
              </thead>
              <tbody className="divide-y divide-gray-100">
                {!activeGroupId || curriculumQuery.isPending ? (
                  <tr>
                    <td colSpan={columns.length} className="px-4 py-10 text-center text-gray-500">
                      Загрузка…
                    </td>
                  </tr>
                ) : curriculumQuery.isError ? (
                  <tr>
                    <td colSpan={columns.length} className="px-4 py-10 text-center text-red-600">
                      {curriculumQuery.error instanceof Error
                        ? curriculumQuery.error.message
                        : "Ошибка загрузки"}
                    </td>
                  </tr>
                ) : table.getRowModel().rows.length === 0 ? (
                  <tr>
                    <td colSpan={columns.length} className="px-4 py-10 text-center text-gray-500">
                      В учебном плане пока нет дисциплин
                    </td>
                  </tr>
                ) : (
                  table.getRowModel().rows.map((row) => (
                    <tr key={row.id} className="hover:bg-gray-50">
                      {row.getVisibleCells().map((cell) => (
                        <td key={cell.id} className="px-4 py-3 text-gray-700">
                          {flexRender(cell.column.columnDef.cell, cell.getContext())}
                        </td>
                      ))}
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {open ? (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
          <div className="w-full max-w-lg rounded-lg bg-white p-5 shadow-xl">
            <div className="mb-4 flex items-start justify-between gap-4">
              <div>
                <h2 className="text-lg font-semibold text-gray-900">
                  {editing ? "Редактирование дисциплины" : "Дисциплина в учебном плане"}
                </h2>
                <p className="text-sm text-gray-500">{curriculumQuery.data?.groupName}</p>
              </div>
              <button
                type="button"
                onClick={() => setOpen(false)}
                className="text-xl leading-none text-gray-400 hover:text-gray-700"
                aria-label="Закрыть"
              >
                ×
              </button>
            </div>

            <form onSubmit={submit} className="space-y-4">
              <label className="block">
                <span className="mb-1 block text-sm font-medium text-gray-700">Дисциплина</span>
                <select
                  {...form.register("subjectId")}
                  className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm outline-none focus:border-blue-500"
                >
                  <option value="">Выберите дисциплину</option>
                  {availableSubjects.map((subject) => (
                    <option key={subject.id} value={subject.id}>
                      {subject.name}
                    </option>
                  ))}
                </select>
                {form.formState.errors.subjectId ? (
                  <span className="mt-1 block text-xs text-red-600">
                    {form.formState.errors.subjectId.message}
                  </span>
                ) : null}
              </label>

              {(
                [
                  ["totalHours", "Всего часов"],
                  ["lectureHours", "Лекции (ЛК)"],
                  ["practiceHours", "Практики (ПЗ)"],
                ] as const
              ).map(([name, label]) => (
                <label key={name} className="block">
                  <span className="mb-1 block text-sm font-medium text-gray-700">{label}</span>
                  <input
                    type="number"
                    min={0}
                    {...form.register(name, { valueAsNumber: true })}
                    className="w-full rounded-md border border-gray-300 px-3 py-2 text-sm outline-none focus:border-blue-500"
                  />
                  {form.formState.errors[name] ? (
                    <span className="mt-1 block text-xs text-red-600">
                      {form.formState.errors[name]?.message}
                    </span>
                  ) : null}
                </label>
              ))}

              {error ? (
                <div className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
                  {error}
                </div>
              ) : null}

              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  className="rounded-md border border-gray-300 px-4 py-2 text-sm text-gray-700 hover:bg-gray-50"
                >
                  Отмена
                </button>
                <button
                  type="submit"
                  disabled={createMutation.isPending || updateMutation.isPending}
                  className="rounded-md bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
                >
                  {createMutation.isPending || updateMutation.isPending
                    ? "Сохранение…"
                    : "Сохранить"}
                </button>
              </div>
            </form>
          </div>
        </div>
      ) : null}
    </div>
  );
}
