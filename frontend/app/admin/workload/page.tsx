"use client";

import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { adminApi } from "@/lib/adminApi";
import type { WorkloadItem } from "@/types/admin";

export default function WorkloadPage() {
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ["admin", "workload"], queryFn: adminApi.getWorkload });
  const [editingId, setEditingId] = useState<string | null>(null);
  const [draft, setDraft] = useState<string>("");
  const [notice, setNotice] = useState("");

  const mutation = useMutation({
    mutationFn: ({ teacherId, maxPairsPerWeek }: { teacherId: string; maxPairsPerWeek: number }) =>
      adminApi.updateWorkloadNorm(teacherId, maxPairsPerWeek),
    onSuccess: async () => {
      setNotice("Норма нагрузки сохранена.");
      setEditingId(null);
      await queryClient.invalidateQueries({ queryKey: ["admin", "workload"] });
    },
    onError: (error) => {
      setNotice(error instanceof Error ? error.message : "Не удалось сохранить норму");
    },
  });

  const data = query.data ?? [];
  const overloaded = data.filter((item) => item.weeklyAverage > item.maxPairsPerWeek);

  const startEdit = (item: WorkloadItem) => {
    setNotice("");
    setEditingId(item.teacherId);
    setDraft(String(item.maxPairsPerWeek));
  };

  const save = (item: WorkloadItem) => {
    const value = Number(draft);
    if (!Number.isFinite(value) || value < 1 || value > 60) {
      setNotice("Норма должна быть числом от 1 до 60.");
      return;
    }
    setNotice("");
    mutation.mutate({ teacherId: item.teacherId, maxPairsPerWeek: value });
  };

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-7xl flex-col gap-4">
        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <h1 className="text-2xl font-bold text-gray-900">Нагрузка преподавателей</h1>
          <p className="mt-1 text-sm text-gray-500">
            Норма по умолчанию — не более 10 пар в неделю. Норму можно изменить для каждого преподавателя.
          </p>
        </div>

        {notice ? (
          <div className="rounded-md border border-gray-200 bg-white px-4 py-3 text-sm text-gray-700">{notice}</div>
        ) : null}

        {overloaded.length > 0 ? (
          <div className="rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
            Перегружено преподавателей: {overloaded.length}.
          </div>
        ) : null}

        <div className="overflow-x-auto rounded-lg border border-gray-300 bg-white shadow-sm">
          <table className="w-full min-w-[980px] text-left text-sm">
            <thead className="bg-gray-50 text-xs uppercase tracking-wide text-gray-500">
              <tr>
                <th className="px-4 py-3 font-medium">Преподаватель</th>
                <th className="px-4 py-3 font-medium">Кафедра</th>
                <th className="px-4 py-3 font-medium">Всего пар</th>
                <th className="px-4 py-3 font-medium">Среднее/нед.</th>
                <th className="px-4 py-3 font-medium">ЛК / ПЗ / ЛАБ</th>
                <th className="px-4 py-3 font-medium">Норма (пар/нед.)</th>
                <th className="px-4 py-3 font-medium">Статус</th>
                <th className="px-4 py-3 font-medium">Действие</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {query.isPending ? (
                <tr><td colSpan={8} className="px-4 py-10 text-center text-gray-500">Загрузка…</td></tr>
              ) : query.isError ? (
                <tr><td colSpan={8} className="px-4 py-10 text-center text-red-600">{query.error instanceof Error ? query.error.message : "Ошибка загрузки"}</td></tr>
              ) : data.length === 0 ? (
                <tr><td colSpan={8} className="px-4 py-10 text-center text-gray-500">Нет данных о нагрузке</td></tr>
              ) : data.map((item) => {
                const isEditing = editingId === item.teacherId;
                const isOver = item.weeklyAverage > item.maxPairsPerWeek;
                return (
                  <tr key={item.teacherId} className={isOver ? "bg-red-50/40" : "hover:bg-gray-50"}>
                    <td className="px-4 py-3 text-gray-800">{item.teacherName}</td>
                    <td className="px-4 py-3 text-gray-700">{item.department || "—"}</td>
                    <td className="px-4 py-3 text-gray-700">{item.totalPairs}</td>
                    <td className="px-4 py-3 text-gray-700">{item.weeklyAverage.toFixed(2)}</td>
                    <td className="px-4 py-3 text-gray-700">{item.lecturePairs} / {item.practicePairs} / {item.labPairs}</td>
                    <td className="px-4 py-3">
                      {isEditing ? (
                        <input
                          type="number"
                          min={1}
                          max={60}
                          value={draft}
                          onChange={(event) => setDraft(event.target.value)}
                          className="w-24 rounded-md border border-gray-300 px-2 py-1.5 text-sm outline-none focus:border-blue-500"
                        />
                      ) : (
                        <span className="text-gray-700">{item.maxPairsPerWeek}</span>
                      )}
                    </td>
                    <td className="px-4 py-3">
                      {isOver ? (
                        <span className="rounded-full bg-red-100 px-2 py-1 text-xs font-medium text-red-700">Перегрузка</span>
                      ) : (
                        <span className="rounded-full bg-green-100 px-2 py-1 text-xs font-medium text-green-700">В норме</span>
                      )}
                    </td>
                    <td className="px-4 py-3">
                      {isEditing ? (
                        <div className="flex items-center gap-2">
                          <button
                            type="button"
                            onClick={() => save(item)}
                            disabled={mutation.isPending}
                            title="Сохранить"
                            className="rounded-md border border-green-300 bg-green-50 px-2 py-1.5 text-green-700 hover:bg-green-100 disabled:opacity-50"
                          >
                            💾
                          </button>
                          <button
                            type="button"
                            onClick={() => { setEditingId(null); setNotice(""); }}
                            title="Отмена"
                            className="rounded-md border border-gray-300 px-2 py-1.5 text-gray-600 hover:bg-gray-50"
                          >
                            ✕
                          </button>
                        </div>
                      ) : (
                        <button
                          type="button"
                          onClick={() => startEdit(item)}
                          title="Редактировать норму"
                          className="rounded-md border border-gray-300 px-2 py-1.5 text-gray-700 hover:bg-gray-50"
                        >
                          ✏️
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
