"use client";

import { useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import { adminApi } from "@/lib/adminApi";
import { useColumnSettings } from "@/lib/useColumnSettings";
import type { GroupProgressPayload, GroupProgressSummary } from "@/types/groups";
import DoubleProgressBar from "@/components/groups/DoubleProgressBar";
import GroupModal from "@/components/groups/GroupModal";
import ColumnSettings from "@/components/ui/ColumnSettings";

const GROUP_COLUMNS = [
  { key: "name", label: "Название" },
  { key: "faculty", label: "Факультет" },
  { key: "course", label: "Курс" },
  { key: "level", label: "Уровень образования" },
  { key: "form", label: "Форма" },
  { key: "plan", label: "Рабочий учебный план группы" },
  { key: "week", label: "Прогресс за неделю" },
  { key: "semester", label: "Прогресс за семестр" },
  { key: "year", label: "Прогресс за год" },
  { key: "total", label: "Прогресс всего плана" },
  { key: "actions", label: "Действия" },
] as const;

type GroupColumnKey = (typeof GROUP_COLUMNS)[number]["key"];

const LIST_QUERY_KEY = ["admin", "groups"] as const;

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

function hasPlan(group: GroupProgressSummary): boolean {
  return Boolean(group.curriculumPlanId);
}

export default function GroupsPage() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState("");
  const [editing, setEditing] = useState<GroupProgressSummary | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [formError, setFormError] = useState("");
  const [notice, setNotice] = useState("");
  const [actionError, setActionError] = useState("");
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [columns, setColumns] = useColumnSettings("group-columns", GROUP_COLUMNS);

  const groupsQuery = useQuery({
    queryKey: LIST_QUERY_KEY,
    queryFn: adminApi.getGroupProgressList,
  });
  const plansQuery = useQuery({
    queryKey: ["admin", "curriculum-plans"],
    queryFn: adminApi.getCurriculumPlans,
  });

  const groups = useMemo(() => groupsQuery.data ?? [], [groupsQuery.data]);
  const plans = plansQuery.data ?? [];
  const filteredGroups = useMemo(() => {
    const query = search.trim().toLowerCase();
    if (!query) return groups;
    return groups.filter(
      (group) =>
        group.name.toLowerCase().includes(query) ||
        group.faculty.toLowerCase().includes(query),
    );
  }, [groups, search]);

  const selectedSet = useMemo(() => new Set(selectedIds), [selectedIds]);
  const allVisibleSelected = filteredGroups.length > 0
    && filteredGroups.every((group) => selectedSet.has(group.id));

  const toggleSelected = (id: string) => {
    setSelectedIds((current) =>
      current.includes(id) ? current.filter((value) => value !== id) : [...current, id],
    );
  };

  const toggleAllVisible = () => {
    if (allVisibleSelected) {
      const visible = new Set(filteredGroups.map((group) => group.id));
      setSelectedIds((current) => current.filter((id) => !visible.has(id)));
      return;
    }
    setSelectedIds((current) => Array.from(new Set([
      ...current,
      ...filteredGroups.map((group) => group.id),
    ])));
  };

  const saveMutation = useMutation({
    mutationFn: ({
      id,
      payload,
    }: {
      id: string | null;
      payload: GroupProgressPayload;
    }) =>
      id
        ? adminApi.updateGroupProgress(id, payload)
        : adminApi.createGroupProgress(payload),
    onSuccess: async (_result, variables) => {
      await queryClient.invalidateQueries({ queryKey: LIST_QUERY_KEY });
      if (variables.id) {
        await queryClient.invalidateQueries({
          queryKey: ["admin", "group", variables.id],
        });
      }
      setModalOpen(false);
      setEditing(null);
      setFormError("");
      setActionError("");
      setNotice(variables.id ? "Группа обновлена." : "Группа создана.");
    },
    onError: (error) => setFormError(messageOf(error, "Не удалось сохранить группу")),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => adminApi.deleteGroupProgress(id),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: LIST_QUERY_KEY });
      setSelectedIds([]);
      setActionError("");
      setNotice("Группа удалена.");
    },
    onError: (error) => {
      setNotice("");
      setActionError(messageOf(error, "Не удалось удалить группу"));
    },
  });

  const bulkDeleteMutation = useMutation({
    mutationFn: (ids: string[]) => adminApi.bulkDeleteGroups(ids),
    onSuccess: async (result) => {
      await queryClient.invalidateQueries({ queryKey: LIST_QUERY_KEY });
      setSelectedIds([]);
      setActionError("");
      setNotice(result.message);
    },
    onError: (error) => {
      setNotice("");
      setActionError(messageOf(error, "Не удалось удалить группы"));
    },
  });

  const handleBulkDelete = () => {
    if (selectedIds.length === 0) return;
    if (window.confirm(`Удалить выбранные группы (${selectedIds.length})?`)) {
      bulkDeleteMutation.mutate(selectedIds);
    }
  };

  const openCreate = () => {
    setEditing(null);
    setFormError("");
    setNotice("");
    setActionError("");
    setModalOpen(true);
  };

  const openEdit = (group: GroupProgressSummary) => {
    setEditing(group);
    setFormError("");
    setNotice("");
    setActionError("");
    setModalOpen(true);
  };

  const handleDelete = (group: GroupProgressSummary) => {
    if (window.confirm(`Удалить группу ${group.name}?`)) {
      deleteMutation.mutate(group.id);
    }
  };

  const visibleColumns = columns.order.filter((key) =>
    columns.visible.includes(key),
  );

  const cell = (key: GroupColumnKey, group: GroupProgressSummary) => {
    switch (key) {
      case "name":
        return (
          <span className="font-semibold text-[#1d4ed8]">{group.name}</span>
        );
      case "faculty":
        return <span className="block max-w-[220px] text-[#374151]">{group.faculty}</span>;
      case "course":
        return <span className="tabular-nums">{group.course}</span>;
      case "level":
        return group.educationLevel === "MASTER" ? "Магистратура" : group.educationLevel === "BACHELOR" ? "Бакалавриат" : "—";
      case "form":
        return group.studyForm || "—";
      case "plan":
        return group.curriculumPlanId ? (
          <span
            className="inline-block max-w-[190px] truncate rounded-md bg-[#eff6ff] px-2.5 py-1 text-xs font-medium text-[#2563eb]"
            title={group.planName ?? ""}
          >
            {group.planName ?? "РУП не назначен"}
          </span>
        ) : (
          <span className="inline-block rounded-md bg-[#f3f4f6] px-2.5 py-1 text-xs text-[#9ca3af]">
            Не назначен
          </span>
        );
      case "week":
        return hasPlan(group) && group.week.plannedHours > 0 ? (
          <DoubleProgressBar period={group.week} />
        ) : (
          <span className="text-xs text-[#9ca3af]">—</span>
        );
      case "semester":
        return hasPlan(group) ? (
          <DoubleProgressBar period={group.semester} />
        ) : (
          <span className="text-xs text-[#9ca3af]">—</span>
        );
      case "year":
        return hasPlan(group) ? (
          <DoubleProgressBar period={group.year} />
        ) : (
          <span className="text-xs text-[#9ca3af]">—</span>
        );
      case "total":
        return hasPlan(group) ? (
          <DoubleProgressBar period={group.total} />
        ) : (
          <span className="text-xs text-[#9ca3af]">—</span>
        );
      case "actions":
        return (
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={(event) => {
                event.stopPropagation();
                openEdit(group);
              }}
              className="rounded-md px-2 py-1 text-xs font-medium text-[#2563eb] hover:bg-[#eff6ff]"
            >
              Изменить
            </button>
            <button
              type="button"
              onClick={(event) => {
                event.stopPropagation();
                handleDelete(group);
              }}
              className="rounded-md px-2 py-1 text-xs font-medium text-[#dc2626] hover:bg-[#fee2e2]"
            >
              Удалить
            </button>
          </div>
        );
      default:
        return null;
    }
  };

  return (
    <div className="min-h-[calc(100vh-64px)] bg-[#f3f4f6] p-4 md:p-6">
      <div className="mx-auto max-w-[1200px] space-y-4">
        <header className="rounded-[10px] border border-[#e5e7eb] bg-white px-5 py-5 shadow-sm md:px-6">
          <div className="flex flex-col gap-4 lg:flex-row lg:items-start lg:justify-between">
            <div>
              <h1 className="text-xl font-bold text-[#1f2937]">Группы</h1>
              <p className="mt-1 text-[13px] text-[#6b7280]">
                Нажмите на группу, чтобы открыть её учебный план и прогресс.
              </p>
              <div className="mt-2.5 flex flex-wrap gap-x-5 gap-y-2 text-xs text-[#6b7280]">
                <span className="inline-flex items-center gap-2">
                  <span className="h-2.5 w-2.5 rounded-[3px] bg-[#3b82f6]" />
                  Синий — план: часы, запланированные в расписании
                </span>
                <span className="inline-flex items-center gap-2">
                  <span className="h-2.5 w-2.5 rounded-[3px] bg-[#10b981]" />
                  Зелёный — факт: фактически проведённые часы
                </span>
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Поиск…"
                className="w-full min-w-[200px] rounded-lg border border-[#e5e7eb] bg-white px-3 py-[7px] text-sm outline-none focus:border-[#3b82f6] sm:w-auto"
              />
              <ColumnSettings
                columns={GROUP_COLUMNS}
                settings={columns}
                onChange={setColumns}
              />
              <button
                type="button"
                onClick={handleBulkDelete}
                disabled={selectedIds.length === 0 || bulkDeleteMutation.isPending}
                className="rounded-lg border border-[#fca5a5] bg-[#fef2f2] px-3.5 py-[7px] text-sm font-medium text-[#dc2626] hover:bg-[#fee2e2] disabled:opacity-50"
              >
                Удалить выбранные{selectedIds.length > 0 ? ` (${selectedIds.length})` : ""}
              </button>
              <button
                type="button"
                onClick={openCreate}
                className="flex items-center gap-2 rounded-lg border border-[#3b82f6] bg-[#3b82f6] px-3.5 py-[7px] text-sm font-medium text-white hover:bg-[#2563eb]"
              >
                <Plus size={15} />
                <span>Добавить</span>
              </button>
            </div>
          </div>

          {notice ? (
            <div className="mt-3 rounded-md border border-green-200 bg-green-50 p-3 text-sm text-green-700">
              {notice}
            </div>
          ) : null}
          {actionError ? (
            <div className="mt-3 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
              {actionError}
            </div>
          ) : null}
        </header>

        <div className="overflow-x-auto rounded-[10px] border border-[#e5e7eb] bg-white shadow-sm">
          {groupsQuery.isPending ? (
            <div className="px-8 py-10 text-center text-sm text-[#6b7280]">
              Загрузка групп…
            </div>
          ) : groupsQuery.isError ? (
            <div className="px-8 py-10 text-center text-sm text-red-600">
              {messageOf(groupsQuery.error, "Не удалось загрузить группы")}
            </div>
          ) : filteredGroups.length === 0 ? (
            <div className="px-8 py-12 text-center">
              <div className="text-base font-semibold text-[#1f2937]">
                {groups.length === 0 ? "Группы пока не добавлены" : "Ничего не найдено"}
              </div>
              <p className="mt-1 text-sm text-[#6b7280]">
                {groups.length === 0
                  ? "Создайте группу и назначьте ей учебный план."
                  : "Измените поисковый запрос."}
              </p>
            </div>
          ) : (
            <table className="w-full min-w-[960px] text-left text-sm">
              <thead>
                <tr className="border-b border-[#e5e7eb] bg-[#f9fafb]">
                  <th className="w-10 px-3.5 py-3">
                    <input
                      type="checkbox"
                      checked={allVisibleSelected}
                      onChange={toggleAllVisible}
                      aria-label="Выбрать все группы"
                    />
                  </th>
                  {visibleColumns.map((key) => (
                    <th
                      key={key}
                      className="px-3.5 py-3 text-xs font-semibold whitespace-nowrap text-[#6b7280]"
                    >
                      {GROUP_COLUMNS.find((column) => column.key === key)?.label}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {filteredGroups.map((group) => (
                  <tr
                    key={group.id}
                    onClick={() => router.push(`/admin/groups/${group.id}`)}
                    className="cursor-pointer border-b border-[#e5e7eb] transition-colors last:border-b-0 even:bg-[#f9fafb] hover:bg-[#eff6ff]"
                  >
                    <td className="w-10 px-3.5 py-3" onClick={(event) => event.stopPropagation()}>
                      <input
                        type="checkbox"
                        checked={selectedSet.has(group.id)}
                        onChange={() => toggleSelected(group.id)}
                        aria-label={`Выбрать группу ${group.name}`}
                      />
                    </td>
                    {visibleColumns.map((key) => (
                      <td key={key} className="px-3.5 py-3 align-middle text-[#1f2937]">
                        {cell(key, group)}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      </div>

      {modalOpen ? (
        <GroupModal
          key={editing?.id ?? "new"}
          mode={editing ? "edit" : "create"}
          group={editing ?? undefined}
          plans={plans}
          onClose={() => {
            setModalOpen(false);
            setEditing(null);
            setFormError("");
          }}
          onSubmit={(payload) => {
            setFormError("");
            saveMutation.mutate({ id: editing?.id ?? null, payload });
          }}
          isSaving={saveMutation.isPending}
          error={formError}
        />
      ) : null}
    </div>
  );
}
