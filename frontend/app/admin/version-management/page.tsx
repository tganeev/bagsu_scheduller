"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError, scheduleApi } from "@/lib/api";
import { useToastStore } from "@/lib/toastStore";
import type { ScheduleVersion } from "@/types/schedule";
import ToastContainer from "@/components/ui/ToastContainer";

function formatCreatedAt(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat("ru-RU", {
    dateStyle: "short",
    timeStyle: "short",
  }).format(date);
}

function formatIsoDate(value?: string | null) {
  if (!value) return "—";
  const [year, month, day] = value.split("-");
  return year && month && day ? `${day}.${month}.${year}` : value;
}

function asStringArray(value: unknown): string[] {
  return Array.isArray(value) ? value.filter((item): item is string => typeof item === "string") : [];
}

function asNumber(value: unknown) {
  return typeof value === "number" ? value : null;
}

export default function VersionManagementPage() {
  const queryClient = useQueryClient();
  const pushToast = useToastStore((state) => state.push);
  const [periodFilter, setPeriodFilter] = useState("all");
  const [reportVersion, setReportVersion] = useState<ScheduleVersion | null>(null);

  const versionsQuery = useQuery({
    queryKey: ["schedule-version-management"],
    queryFn: scheduleApi.getVersionManagement,
  });

  const reportQuery = useQuery({
    queryKey: ["schedule-version-report", reportVersion?.id],
    queryFn: () => scheduleApi.getVersionReport(reportVersion!.id),
    enabled: Boolean(reportVersion),
  });

  const versions = useMemo(() => versionsQuery.data ?? [], [versionsQuery.data]);

  const periods = useMemo(() => {
    const values = new Set<string>();
    versions.forEach((version) => {
      if (version.periodStart && version.periodEnd) {
        values.add(`${version.periodStart}|${version.periodEnd}`);
      }
    });
    return Array.from(values);
  }, [versions]);

  const filteredVersions = useMemo(() => {
    if (periodFilter === "all") return versions;
    if (periodFilter === "none") {
      return versions.filter((version) => !version.periodStart || !version.periodEnd);
    }
    const [start, end] = periodFilter.split("|");
    return versions.filter(
      (version) => version.periodStart === start && version.periodEnd === end
    );
  }, [periodFilter, versions]);

  const deleteMutation = useMutation({
    mutationFn: (versionId: string) => scheduleApi.deleteVersion(versionId),
    onSuccess: (_, versionId) => {
      pushToast("Версия удалена", "success");
      if (reportVersion?.id === versionId) {
        setReportVersion(null);
      }
      queryClient.invalidateQueries({ queryKey: ["schedule-version-management"] });
      queryClient.invalidateQueries({ queryKey: ["schedule-versions"] });
      queryClient.invalidateQueries({ queryKey: ["schedule"] });
      queryClient.invalidateQueries({ queryKey: ["schedule-master"] });
    },
    onError: (error) => {
      pushToast(
        error instanceof ApiError ? error.message : "Не удалось удалить версию",
        "error"
      );
    },
  });

  const handleDelete = (version: ScheduleVersion) => {
    if (window.confirm(`Удалить ${version.name}? Все её занятия будут удалены.`)) {
      deleteMutation.mutate(version.id);
    }
  };

  const report = reportQuery.data;
  const reportMessage = typeof report?.message === "string" ? report.message : null;
  const appliedConstraints = asStringArray(report?.appliedConstraints);
  const unplacedConstraints = asStringArray(report?.unplacedConstraints);
  const unplaced = asStringArray(report?.unplaced);
  const unplacedReasons =
    report?.unplacedReasons && typeof report.unplacedReasons === "object"
      ? Object.entries(report.unplacedReasons as Record<string, unknown>)
      : [];
  const generatedCount = asNumber(report?.generatedCount);
  const unplacedCount = asNumber(report?.unplacedCount);
  const conflictsCount = asNumber(report?.conflictsCount);
  const mergedCount = asNumber(report?.mergedCount);

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-6xl flex-col gap-5">
        <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
          <h1 className="text-2xl font-bold text-gray-900">Управление версиями</h1>
          <p className="mt-1 text-sm text-gray-500">
            Версии нумеруются отдельно внутри каждого периода генерации. Здесь можно удалить версию
            и посмотреть сохранённый отчёт генерации.
          </p>
          <div className="mt-4 flex flex-wrap items-end gap-3">
            <label className="flex flex-col gap-1 text-xs text-gray-600">
              Период
              <select
                value={periodFilter}
                onChange={(event) => setPeriodFilter(event.target.value)}
                className="min-w-[260px] rounded-md border border-gray-300 bg-white px-3 py-2 text-sm text-gray-800 outline-none focus:border-blue-500"
              >
                <option value="all">Все периоды</option>
                {periods.map((value) => {
                  const [start, end] = value.split("|");
                  return (
                    <option key={value} value={value}>
                      {formatIsoDate(start)} — {formatIsoDate(end)}
                    </option>
                  );
                })}
                {versions.some((version) => !version.periodStart || !version.periodEnd) ? (
                  <option value="none">Без периода</option>
                ) : null}
              </select>
            </label>
            <div className="text-sm text-gray-500">
              Показано версий: <span className="font-semibold text-gray-800">{filteredVersions.length}</span>
            </div>
          </div>
        </div>

        <div className="overflow-hidden rounded-lg border border-gray-300 bg-white shadow-sm">
          {versionsQuery.isPending ? (
            <div className="p-8 text-center text-sm text-gray-500">Загрузка версий…</div>
          ) : versionsQuery.isError ? (
            <div className="m-4 rounded-md border border-red-200 bg-red-50 p-4 text-sm text-red-700">
              Не удалось загрузить версии:{" "}
              {versionsQuery.error instanceof Error ? versionsQuery.error.message : "ошибка"}
            </div>
          ) : filteredVersions.length === 0 ? (
            <div className="p-8 text-center text-sm text-gray-500">Версий за выбранный период нет</div>
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-gray-200 text-sm">
                <thead className="bg-gray-50 text-left text-xs uppercase tracking-wide text-gray-500">
                  <tr>
                    <th className="px-4 py-3 font-semibold">Дата создания</th>
                    <th className="px-4 py-3 font-semibold">Версия</th>
                    <th className="px-4 py-3 font-semibold">Период</th>
                    <th className="px-4 py-3 font-semibold">Пар</th>
                    <th className="px-4 py-3 font-semibold">Статус</th>
                    <th className="px-4 py-3 text-right font-semibold">Действия</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-100">
                  {filteredVersions.map((version) => (
                    <tr key={version.id} className="hover:bg-gray-50">
                      <td className="whitespace-nowrap px-4 py-3 text-gray-700">
                        {formatCreatedAt(version.createdAt)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 font-medium text-gray-900">
                        {version.name}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-gray-600">
                        {version.periodStart && version.periodEnd
                          ? `${formatIsoDate(version.periodStart)} — ${formatIsoDate(version.periodEnd)}`
                          : "—"}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-gray-700">
                        {version.entriesCount ?? "—"}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <span
                          className={`rounded-full px-2 py-1 text-xs font-medium ${
                            version.status === "PUBLISHED"
                              ? "bg-green-100 text-green-700"
                              : "bg-gray-100 text-gray-600"
                          }`}
                        >
                          {version.status === "PUBLISHED" ? "Опубликована" : "Черновик"}
                        </span>
                        {version.isActive ? (
                          <span className="ml-2 rounded-full bg-blue-100 px-2 py-1 text-xs font-medium text-blue-700">
                            Активна
                          </span>
                        ) : null}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => setReportVersion(version)}
                          className="rounded-md border border-gray-300 px-3 py-1.5 text-sm font-medium text-gray-700 hover:bg-gray-50"
                        >
                          Отчёт
                        </button>
                        <button
                          type="button"
                          onClick={() => handleDelete(version)}
                          disabled={deleteMutation.isPending}
                          className="ml-2 rounded-md border border-red-300 bg-red-50 px-3 py-1.5 text-sm font-medium text-red-700 hover:bg-red-100 disabled:opacity-50"
                        >
                          Удалить
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      {reportVersion ? (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
          <div className="max-h-[90vh] w-full max-w-3xl overflow-y-auto rounded-lg bg-white shadow-xl">
            <div className="flex items-start justify-between gap-4 border-b border-gray-200 px-5 py-4">
              <div>
                <h2 className="text-lg font-semibold text-gray-900">
                  Отчёт генерации · {reportVersion.name}
                </h2>
                <p className="mt-1 text-xs text-gray-500">
                  {formatCreatedAt(reportVersion.createdAt)}
                  {reportVersion.periodStart && reportVersion.periodEnd
                    ? ` · ${formatIsoDate(reportVersion.periodStart)} — ${formatIsoDate(reportVersion.periodEnd)}`
                    : ""}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setReportVersion(null)}
                className="rounded-md border border-gray-300 px-3 py-1.5 text-sm text-gray-700 hover:bg-gray-50"
              >
                Закрыть
              </button>
            </div>

            <div className="space-y-4 px-5 py-4 text-sm text-gray-700">
              {reportQuery.isPending ? (
                <div className="py-8 text-center text-gray-500">Загрузка отчёта…</div>
              ) : reportQuery.isError ? (
                <div className="rounded-md border border-red-200 bg-red-50 p-4 text-red-700">
                  Не удалось загрузить отчёт:{" "}
                  {reportQuery.error instanceof Error ? reportQuery.error.message : "ошибка"}
                </div>
              ) : (
                <>
                  {reportMessage ? (
                    <div className="rounded-md border border-blue-200 bg-blue-50 p-3 text-blue-800">
                      {reportMessage}
                    </div>
                  ) : null}

                  <div className="grid gap-3 sm:grid-cols-4">
                    {[
                      ["Сгенерировано", generatedCount],
                      ["Не размещено", unplacedCount],
                      ["Конфликтов", conflictsCount],
                      ["Объединено", mergedCount],
                    ].map(([label, value]) => (
                      <div key={String(label)} className="rounded-md border border-gray-200 bg-gray-50 p-3">
                        <div className="text-xs text-gray-500">{label}</div>
                        <div className="mt-1 text-xl font-semibold text-gray-900">
                          {typeof value === "number" ? value : "—"}
                        </div>
                      </div>
                    ))}
                  </div>

                  <ReportList title="Применённые ограничения" items={appliedConstraints} />
                  <ReportList title="Ослабленные ограничения" items={unplacedConstraints} />
                  <ReportList title="Не размещено" items={unplaced} />

                  {unplacedReasons.length > 0 ? (
                    <div>
                      <h3 className="mb-2 font-semibold text-gray-900">Причины неразмещения</h3>
                      <ul className="space-y-1">
                        {unplacedReasons.map(([reason, count]) => (
                          <li key={reason} className="flex justify-between gap-4 rounded-md bg-gray-50 px-3 py-2">
                            <span>{reason}</span>
                            <span className="shrink-0 font-semibold text-gray-900">{String(count)}</span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  ) : null}

                  {report ? (
                    <details className="rounded-md border border-gray-200 bg-gray-50 p-3">
                      <summary className="cursor-pointer text-sm font-medium text-gray-700">
                        Исходный JSON отчёта
                      </summary>
                      <pre className="mt-2 overflow-x-auto whitespace-pre-wrap text-xs text-gray-600">
                        {JSON.stringify(report, null, 2)}
                      </pre>
                    </details>
                  ) : null}
                </>
              )}
            </div>
          </div>
        </div>
      ) : null}

      <ToastContainer />
    </div>
  );
}

function ReportList({ title, items }: { title: string; items: string[] }) {
  if (items.length === 0) return null;
  return (
    <div>
      <h3 className="mb-2 font-semibold text-gray-900">{title}</h3>
      <ul className="space-y-1">
        {items.map((item, index) => (
          <li key={`${item}-${index}`} className="rounded-md bg-gray-50 px-3 py-2">
            {item}
          </li>
        ))}
      </ul>
    </div>
  );
}
