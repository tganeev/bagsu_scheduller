"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus, Search, Upload } from "lucide-react";
import MultiSelect from "@/components/curriculum/MultiSelect";
import { adminApi } from "@/lib/adminApi";
import { itemToPayload } from "@/lib/curriculum";
import type {
  CurriculumImportResult,
  CurriculumPlanDetail,
  CurriculumPlanItemPayload,
  CurriculumPlanPayload,
} from "@/types/admin";
import PlanCard from "@/components/curriculum/PlanCard";
import CurriculumImportModal from "@/components/curriculum/CurriculumImportModal";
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
  const [importOpen, setImportOpen] = useState(false);
  const [notice, setNotice] = useState("");
  const [search, setSearch] = useState("");
  const [facultyFilter, setFacultyFilter] = useState<string[]>([]);
  const [directionFilter, setDirectionFilter] = useState<string[]>([]);
  const [formFilter, setFormFilter] = useState<string[]>([]);
  const [yearFilter, setYearFilter] = useState<string[]>([]);

  const plansQuery = useQuery({
    queryKey: PLAN_QUERY_KEY,
    queryFn: adminApi.getCurriculumPlans,
  });
  const plans = useMemo(() => plansQuery.data ?? [], [plansQuery.data]);

  const facultyOptions = useMemo(() => {
    const values = new Set<string>();
    plans.forEach((plan) => {
      const raw = (plan.profile || "").trim();
      if (raw) values.add(raw.split(/[,(]/)[0].trim());
    });
    return Array.from(values).filter(Boolean).sort((a, b) => a.localeCompare(b, "ru"));
  }, [plans]);

  const directionOptions = useMemo(
    () =>
      Array.from(
        new Set(
          plans
            .map((plan) => (plan.directionCode ? `${plan.directionCode} ${plan.directionName}` : plan.directionName).trim())
            .filter(Boolean),
        ),
      ).sort((a, b) => a.localeCompare(b, "ru")),
    [plans],
  );

  const formOptions = useMemo(
    () => Array.from(new Set(plans.map((plan) => plan.educationForm).filter(Boolean))).sort((a, b) => a.localeCompare(b, "ru")),
    [plans],
  );
  const yearOptions = useMemo(
    () => Array.from(new Set(plans.map((plan) => plan.year).filter((year): year is number => typeof year === "number"))).sort((a, b) => b - a),
    [plans],
  );

  const filteredPlans = useMemo(() => {
    const query = search.trim().toLowerCase();
    return plans.filter((plan) => {
      const directionLabel = (plan.directionCode ? `${plan.directionCode} ${plan.directionName}` : plan.directionName).trim();
      const haystack = [plan.directionCode, plan.directionName, plan.profile, plan.educationForm, plan.year?.toString()]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();
      const faculty = (plan.profile || "").split(/[,(]/)[0].trim();
      if (query && !haystack.includes(query)) return false;
      if (facultyFilter.length > 0 && !facultyFilter.includes(faculty)) return false;
      if (directionFilter.length > 0 && !directionFilter.includes(directionLabel)) return false;
      if (formFilter.length > 0 && !formFilter.includes(plan.educationForm)) return false;
      if (yearFilter.length > 0 && !yearFilter.includes(String(plan.year ?? ""))) return false;
      return true;
    });
  }, [plans, search, facultyFilter, directionFilter, formFilter, yearFilter]);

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
          <h1 className="text-[28px] font-bold leading-tight text-[#1f2937]">Учебные планы</h1>

          <div className="mt-4">
            <div className="relative">
              <Search size={18} className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-[#9ca3af]" />
              <input
                value={search}
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Поиск по названию, коду, направлению..."
                className="w-full rounded-lg border border-[#e5e7eb] bg-[#f9fafb] py-2.5 pl-10 pr-3 text-sm outline-none focus:border-[#3b82f6] focus:bg-white"
              />
            </div>

            <div className="mt-3 flex flex-wrap items-end justify-between gap-3">
              <div className="grid flex-1 grid-cols-1 gap-2 sm:grid-cols-2 xl:grid-cols-4">
                <div className="block">
                  <span className="mb-1 block text-xs font-medium text-[#6b7280]">Факультет</span>
                  <MultiSelect
                    label="Факультет"
                    options={facultyOptions.map((value) => ({ value, label: value }))}
                    selected={facultyFilter}
                    onChange={setFacultyFilter}
                    emptyText="все"
                  />
                </div>
                <div className="block">
                  <span className="mb-1 block text-xs font-medium text-[#6b7280]">Направление</span>
                  <MultiSelect
                    label="Направление"
                    options={directionOptions.map((value) => ({ value, label: value }))}
                    selected={directionFilter}
                    onChange={setDirectionFilter}
                    emptyText="все"
                  />
                </div>
                <div className="block">
                  <span className="mb-1 block text-xs font-medium text-[#6b7280]">Форма обучения</span>
                  <MultiSelect
                    label="Форма обучения"
                    options={formOptions.map((value) => ({ value, label: value }))}
                    selected={formFilter}
                    onChange={setFormFilter}
                    emptyText="все"
                  />
                </div>
                <div className="block">
                  <span className="mb-1 block text-xs font-medium text-[#6b7280]">Год набора</span>
                  <MultiSelect
                    label="Год набора"
                    options={yearOptions.map((value) => ({ value: String(value), label: String(value) }))}
                    selected={yearFilter}
                    onChange={setYearFilter}
                    emptyText="все"
                  />
                </div>
              </div>

              <div className="flex shrink-0 items-center gap-2">
                <button
                  type="button"
                  onClick={openCreate}
                  className="flex items-center gap-2 rounded-lg border border-[#3b82f6] bg-[#3b82f6] px-3.5 py-[9px] text-sm font-medium text-white hover:bg-[#2563eb]"
                >
                  <Plus size={15} />
                  <span>Добавить план</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setNotice("");
                    setImportOpen(true);
                  }}
                  className="flex items-center gap-2 rounded-lg border border-[#e5e7eb] bg-white px-3.5 py-[9px] text-sm hover:bg-[#f9fafb]"
                >
                  <Upload size={15} />
                  <span>Импортировать</span>
                </button>
              </div>
            </div>
          </div>

          {notice ? (
            <div className="mt-4 rounded-md border border-green-200 bg-green-50 p-3 text-sm text-green-700">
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
        ) : filteredPlans.length === 0 ? (
          <div className="rounded-[10px] border border-dashed border-[#d1d5db] bg-white px-8 py-12 text-center shadow-sm">
            <div className="text-base font-semibold text-[#1f2937]">
              {plans.length === 0 ? "Учебные планы пока не добавлены" : "Ничего не найдено"}
            </div>
            <p className="mt-1 text-sm text-[#6b7280]">
              {plans.length === 0
                ? "Импортируйте готовый план из JSON или Excel либо создайте новый вручную."
                : "Измените условия поиска или фильтры."}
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
          <div className="space-y-4 pb-[calc(100vh-220px)]">
            {filteredPlans.map((plan) => (
              <PlanCard
                key={plan.id}
                summary={plan}
                onAddItem={openAddItem}
                onEditPlan={openEdit}
              />
            ))}
          </div>
        )}
      </div>

      {importOpen ? (
        <CurriculumImportModal
          onClose={() => setImportOpen(false)}
          onImported={async (result: CurriculumImportResult | undefined) => {
            await invalidatePlans();
            setNotice(
              result
                ? `Импортировано ${result.importedItems} дисциплин. Найдено ${result.semestersFound} семестров.`
                : "Учебный план импортирован.",
            );
          }}
        />
      ) : null}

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
