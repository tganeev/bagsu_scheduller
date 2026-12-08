"use client";

import { useState, type ChangeEvent } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus, Upload } from "lucide-react";
import { adminApi } from "@/lib/adminApi";
import { itemToPayload } from "@/lib/curriculum";
import type {
  CurriculumPlanDetail,
  CurriculumPlanItemPayload,
  CurriculumPlanPayload,
} from "@/types/admin";
import PlanCard from "@/components/curriculum/PlanCard";
import PlanMetaModal from "@/components/curriculum/PlanMetaModal";
import PlanItemModal from "@/components/curriculum/PlanItemModal";

type MetaModalState = { mode: "create" } | { mode: "edit"; plan: CurriculumPlanDetail };

const PLAN_QUERY_KEY = ["admin", "curriculum-plans"] as const;

function messageOf(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

export default function CurriculumPage() {
  const queryClient = useQueryClient();
  const [metaModal, setMetaModal] = useState<MetaModalState | null>(null);
  const [itemPlan, setItemPlan] = useState<CurriculumPlanDetail | null>(null);
  const [formError, setFormError] = useState("");
  const [importError, setImportError] = useState("");
  const [notice, setNotice] = useState("");

  const plansQuery = useQuery({
    queryKey: PLAN_QUERY_KEY,
    queryFn: adminApi.getCurriculumPlans,
  });
  const plans = plansQuery.data ?? [];

  const invalidatePlans = async (id?: string) => {
    await queryClient.invalidateQueries({ queryKey: PLAN_QUERY_KEY });
    if (id) {
      await queryClient.invalidateQueries({ queryKey: ["admin", "curriculum-plan", id] });
    }
  };

  const createMutation = useMutation({
    mutationFn: (payload: CurriculumPlanPayload) => adminApi.createCurriculumPlan(payload),
    onSuccess: async () => {
      await invalidatePlans();
      setMetaModal(null);
      setFormError("");
      setNotice("Учебный план создан.");
    },
    onError: (error) => setFormError(messageOf(error, "Не удалось создать учебный план")),
  });

  const updateMutation = useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: CurriculumPlanPayload }) =>
      adminApi.updateCurriculumPlan(id, payload),
    onSuccess: async (_result, variables) => {
      await invalidatePlans(variables.id);
      setMetaModal(null);
      setFormError("");
      setNotice("Изменения сохранены.");
    },
    onError: (error) => setFormError(messageOf(error, "Не удалось сохранить учебный план")),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => adminApi.deleteCurriculumPlan(id),
    onSuccess: async () => {
      await invalidatePlans();
      setMetaModal(null);
      setFormError("");
      setNotice("Учебный план удалён.");
    },
    onError: (error) => setFormError(messageOf(error, "Не удалось удалить учебный план")),
  });

  const addItemMutation = useMutation({
    mutationFn: ({
      plan,
      item,
    }: {
      plan: CurriculumPlanDetail;
      item: CurriculumPlanItemPayload;
    }) =>
      adminApi.updateCurriculumPlan(plan.id, {
        directionCode: plan.directionCode ?? "",
        directionName: plan.directionName,
        profile: plan.profile ?? "",
        educationForm: plan.educationForm,
        year: plan.year ?? new Date().getFullYear(),
        totalCredits: plan.totalCredits,
        items: [...plan.items.map(itemToPayload), item],
      }),
    onSuccess: async (_result, variables) => {
      await invalidatePlans(variables.plan.id);
      setItemPlan(null);
      setFormError("");
      setNotice("Дисциплина добавлена в учебный план.");
    },
    onError: (error) => setFormError(messageOf(error, "Не удалось добавить дисциплину")),
  });

  const importMutation = useMutation({
    mutationFn: (file: File) => adminApi.importCurriculumPlanFile(file),
    onSuccess: async (result) => {
      await invalidatePlans();
      setImportError("");
      setNotice(
        result.length === 1
          ? "Учебный план импортирован."
          : `Импортировано учебных планов: ${result.length}.`,
      );
    },
    onError: (error) => {
      setNotice("");
      setImportError(messageOf(error, "Не удалось импортировать учебный план"));
    },
  });

  const handleImport = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setImportError("");
    setNotice("");
    importMutation.mutate(file);
  };

  const openCreate = () => {
    setFormError("");
    setMetaModal({ mode: "create" });
  };

  const openEdit = (plan: CurriculumPlanDetail) => {
    setFormError("");
    setMetaModal({ mode: "edit", plan });
  };

  const openAddItem = (plan: CurriculumPlanDetail) => {
    setFormError("");
    setItemPlan(plan);
  };

  const handleMetaSubmit = (payload: CurriculumPlanPayload) => {
    setFormError("");
    if (metaModal?.mode === "edit") {
      updateMutation.mutate({ id: metaModal.plan.id, payload });
    } else {
      createMutation.mutate(payload);
    }
  };

  const handleDeletePlan = () => {
    if (metaModal?.mode !== "edit") return;
    setFormError("");
    deleteMutation.mutate(metaModal.plan.id);
  };

  const defaultSemester = itemPlan
    ? Math.max(0, ...itemPlan.items.map((item) => item.semester)) + 1
    : 1;

  return (
    <div className="min-h-[calc(100vh-64px)] bg-[#f8f9fa] p-4 md:p-6">
      <div className="mx-auto max-w-[1200px]">
        <header className="mb-4 rounded-[10px] border border-[#e5e7eb] bg-white px-5 py-5 shadow-sm md:px-6">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div>
              <h1 className="text-xl font-bold text-[#1f2937]">Учебные планы</h1>
              <p className="mt-1 text-[13px] text-[#6b7280]">
                Библиотека планов: дисциплины, семестры и объём нагрузки.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <label className="flex cursor-pointer items-center gap-2 rounded-lg border border-[#e5e7eb] bg-white px-3.5 py-[7px] text-sm hover:bg-[#f9fafb]">
                <Upload size={15} />
                <span>{importMutation.isPending ? "Импорт…" : "Импортировать"}</span>
                <input
                  type="file"
                  accept=".json,.xlsx,.xls"
                  className="sr-only"
                  onChange={handleImport}
                  disabled={importMutation.isPending}
                />
              </label>
              <button
                type="button"
                onClick={openCreate}
                className="flex items-center gap-2 rounded-lg border border-[#3b82f6] bg-[#3b82f6] px-3.5 py-[7px] text-sm font-medium text-white hover:bg-[#2563eb]"
              >
                <Plus size={15} />
                <span>Добавить план</span>
              </button>
            </div>
          </div>

          <p className="mt-3 text-xs text-[#9ca3af]">
            Поддерживаются файлы JSON, XLSX и XLS. Для Excel используется шаблон с
            колонками «Индекс», «Дисциплина», «Семестр», «З.е.» и часами нагрузки.
          </p>

          {importError ? (
            <div className="mt-3 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
              {importError}
            </div>
          ) : null}
          {notice ? (
            <div className="mt-3 rounded-md border border-green-200 bg-green-50 p-3 text-sm text-green-700">
              {notice}
            </div>
          ) : null}
        </header>

        {plansQuery.isPending ? (
          <div className="rounded-[10px] border border-[#e5e7eb] bg-white px-8 py-10 text-center text-sm text-[#6b7280] shadow-sm">
            Загрузка учебных планов…
          </div>
        ) : plansQuery.isError ? (
          <div className="rounded-[10px] border border-red-200 bg-white px-8 py-10 text-center text-sm text-red-600 shadow-sm">
            {messageOf(plansQuery.error, "Не удалось загрузить учебные планы")}
          </div>
        ) : plans.length === 0 ? (
          <div className="rounded-[10px] border border-dashed border-[#d1d5db] bg-white px-8 py-12 text-center shadow-sm">
            <div className="text-base font-semibold text-[#1f2937]">
              Учебные планы пока не добавлены
            </div>
            <p className="mt-1 text-sm text-[#6b7280]">
              Импортируйте готовый план из JSON или Excel либо создайте новый вручную.
            </p>
            <button
              type="button"
              onClick={openCreate}
              className="mt-4 rounded-lg bg-[#3b82f6] px-4 py-2 text-sm font-medium text-white hover:bg-[#2563eb]"
            >
              Создать учебный план
            </button>
          </div>
        ) : (
          <div className="space-y-4">
            {plans.map((plan, index) => (
              <PlanCard
                key={plan.id}
                summary={plan}
                defaultOpen={index === 0}
                onAddItem={openAddItem}
                onEditPlan={openEdit}
              />
            ))}
          </div>
        )}
      </div>

      {metaModal ? (
        <PlanMetaModal
          key={`${metaModal.mode}-${metaModal.mode === "edit" ? metaModal.plan.id : "new"}`}
          mode={metaModal.mode}
          plan={metaModal.mode === "edit" ? metaModal.plan : undefined}
          onClose={() => {
            setMetaModal(null);
            setFormError("");
          }}
          onSubmit={handleMetaSubmit}
          onDelete={metaModal.mode === "edit" ? handleDeletePlan : undefined}
          isSaving={createMutation.isPending || updateMutation.isPending}
          isDeleting={deleteMutation.isPending}
          error={formError}
        />
      ) : null}

      {itemPlan ? (
        <PlanItemModal
          planTitle={`${itemPlan.directionCode ? `${itemPlan.directionCode} · ` : ""}${itemPlan.directionName}`}
          defaultSemester={defaultSemester}
          onClose={() => {
            setItemPlan(null);
            setFormError("");
          }}
          onSubmit={(item) => {
            setFormError("");
            addItemMutation.mutate({ plan: itemPlan, item });
          }}
          isSaving={addItemMutation.isPending}
          error={formError}
        />
      ) : null}
    </div>
  );
}
