"use client";

import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import {
  flexRender,
  getCoreRowModel,
  getFilteredRowModel,
  getSortedRowModel,
  useReactTable,
  type ColumnDef,
  type SortingState,
} from "@tanstack/react-table";
import { adminApi } from "@/lib/adminApi";
import type { WorkloadItem } from "@/types/admin";

const columns: ColumnDef<WorkloadItem>[] = [
  { accessorKey: "teacherName", header: "Преподаватель" },
  { accessorKey: "department", header: "Кафедра" },
  { accessorKey: "totalPairs", header: "Всего пар за семестр" },
  {
    accessorKey: "weeklyAverage",
    header: "Пар в неделю (среднее)",
    cell: ({ getValue }) => Number(getValue() ?? 0).toFixed(2),
  },
  {
    id: "types",
    header: "Типы занятий (ЛК / ПЗ / ЛАБ)",
    cell: ({ row }) =>
      `${row.original.lecturePairs} / ${row.original.practicePairs} / ${row.original.labPairs}`,
  },
];

export default function WorkloadPage() {
  const [sorting, setSorting] = useState<SortingState>([]);
  const [globalFilter, setGlobalFilter] = useState("");
  const query = useQuery({ queryKey: ["admin", "workload"], queryFn: adminApi.getWorkload });
  const data = query.data ?? [];

  const table = useReactTable({
    data,
    columns,
    state: { sorting, globalFilter },
    onSortingChange: setSorting,
    onGlobalFilterChange: setGlobalFilter,
    getCoreRowModel: getCoreRowModel(),
    getFilteredRowModel: getFilteredRowModel(),
    getSortedRowModel: getSortedRowModel(),
  });

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-6xl flex-col gap-4">
        <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-4 shadow-sm md:flex-row md:items-center md:justify-between">
          <div>
            <h1 className="text-2xl font-bold text-gray-900">Нагрузка преподавателей</h1>
            <p className="mt-1 text-sm text-gray-500">
              Пар за семестр, средняя недельная нагрузка и распределение по типам занятий.
            </p>
          </div>
          <input
            value={globalFilter}
            onChange={(event) => setGlobalFilter(event.target.value)}
            placeholder="Поиск…"
            className="rounded-md border border-gray-300 px-3 py-2 text-sm outline-none focus:border-blue-500"
          />
        </div>

        <div className="overflow-x-auto rounded-lg border border-gray-300 bg-white shadow-sm">
          <table className="w-full min-w-[820px] text-left text-sm">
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
              {query.isPending ? (
                <tr>
                  <td colSpan={columns.length} className="px-4 py-10 text-center text-gray-500">
                    Загрузка…
                  </td>
                </tr>
              ) : query.isError ? (
                <tr>
                  <td colSpan={columns.length} className="px-4 py-10 text-center text-red-600">
                    {query.error instanceof Error ? query.error.message : "Ошибка загрузки"}
                  </td>
                </tr>
              ) : table.getRowModel().rows.length === 0 ? (
                <tr>
                  <td colSpan={columns.length} className="px-4 py-10 text-center text-gray-500">
                    Нет данных о нагрузке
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
  );
}
