"use client";

import Link from "next/link";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { adminApi } from "@/lib/adminApi";

const PIE_COLORS = ["#2563eb", "#16a34a", "#f59e0b"];

function StatCard({ label, value }: { label: string; value: number }) {
  return (
    <div className="rounded-lg border border-gray-300 bg-white p-5 shadow-sm">
      <div className="text-sm text-gray-500">{label}</div>
      <div className="mt-2 text-3xl font-bold text-gray-900">{value}</div>
    </div>
  );
}

function ChartCard({
  title,
  children,
}: {
  title: string;
  children: React.ReactNode;
}) {
  return (
    <div className="rounded-lg border border-gray-300 bg-white p-4 shadow-sm">
      <h2 className="mb-4 text-base font-semibold text-gray-900">{title}</h2>
      <div className="h-72 w-full">{children}</div>
    </div>
  );
}

export default function AdminDashboardPage() {
  const queryClient = useQueryClient();
  const statsQuery = useQuery({
    queryKey: ["admin", "dashboard-stats"],
    queryFn: adminApi.getDashboard,
  });

  const generateMutation = useMutation({
    mutationFn: adminApi.generateMockData,
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["admin", "dashboard-stats"] });
      await queryClient.invalidateQueries({ queryKey: ["admin", "workload"] });
      await queryClient.invalidateQueries({ queryKey: ["groups"] });
      await queryClient.invalidateQueries({ queryKey: ["teachers"] });
      await queryClient.invalidateQueries({ queryKey: ["subjects"] });
      await queryClient.invalidateQueries({ queryKey: ["rooms"] });
      await queryClient.invalidateQueries({ queryKey: ["time-slots"] });
    },
  });

  if (statsQuery.isPending) {
    return <div className="p-8 text-sm text-gray-500">Загрузка дашборда…</div>;
  }

  if (statsQuery.isError) {
    return (
      <div className="p-8 text-sm text-red-600">
        Не удалось загрузить статистику:{" "}
        {statsQuery.error instanceof Error ? statsQuery.error.message : "ошибка"}
      </div>
    );
  }

  const stats = statsQuery.data;
  const hasTeacherWorkload = stats.teacherWorkload.some((item) => item.value > 0);
  const hasLessonTypes = stats.lessonTypeDistribution.some((item) => item.value > 0);
  const hasDayLoad = stats.dayLoad.some((item) => item.value > 0);

  return (
    <div className="p-4 md:p-6">
      <div className="mx-auto flex max-w-7xl flex-col gap-5">
        <div className="flex flex-col gap-3 rounded-lg border border-gray-300 bg-white p-5 shadow-sm md:flex-row md:items-center md:justify-between">
          <div>
            <h1 className="text-2xl font-bold text-gray-900">Дашборд деканата</h1>
            <p className="mt-1 text-sm text-gray-500">
              Статистика текущей недели, нагрузка преподавателей и учебные планы.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => generateMutation.mutate()}
              disabled={generateMutation.isPending}
              className="rounded-md border border-gray-300 px-3 py-2 text-sm text-gray-700 hover:bg-gray-50 disabled:opacity-50"
            >
              {generateMutation.isPending ? "Генерация…" : "Сгенерировать демо-данные"}
            </button>
            <Link
              href="/admin/schedule-builder"
              className="rounded-md bg-blue-600 px-3 py-2 text-sm font-medium text-white hover:bg-blue-700"
            >
              Перейти к конструктору
            </Link>
          </div>
        </div>

        <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          <StatCard label="Всего групп" value={stats.groupsCount} />
          <StatCard label="Всего преподавателей" value={stats.teachersCount} />
          <StatCard label="Пар на текущей неделе" value={stats.entriesThisWeek} />
        </div>

        <div className="grid gap-4 xl:grid-cols-2">
          <ChartCard title="Нагрузка преподавателей за неделю">
            {hasTeacherWorkload ? (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={stats.teacherWorkload} margin={{ top: 8, right: 16, left: 0, bottom: 48 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} />
                  <XAxis dataKey="name" angle={-25} textAnchor="end" height={70} interval={0} tick={{ fontSize: 11 }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                  <Tooltip />
                  <Bar dataKey="value" name="Пары" fill="#2563eb" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            ) : (
              <div className="flex h-full items-center justify-center text-sm text-gray-500">
                Нет пар на текущей неделе
              </div>
            )}
          </ChartCard>

          <ChartCard title="Распределение пар по типам занятий">
            {hasLessonTypes ? (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={stats.lessonTypeDistribution}
                    dataKey="value"
                    nameKey="name"
                    cx="50%"
                    cy="50%"
                    outerRadius={95}
                    label
                  >
                    {stats.lessonTypeDistribution.map((entry, index) => (
                      <Cell key={entry.name} fill={PIE_COLORS[index % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip />
                  <Legend />
                </PieChart>
              </ResponsiveContainer>
            ) : (
              <div className="flex h-full items-center justify-center text-sm text-gray-500">
                Нет данных о типах занятий
              </div>
            )}
          </ChartCard>
        </div>

        <ChartCard title="Загруженность дней недели">
          {hasDayLoad ? (
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={stats.dayLoad} margin={{ top: 8, right: 16, left: 0, bottom: 8 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                <Tooltip />
                <Bar dataKey="value" name="Пары" fill="#16a34a" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          ) : (
            <div className="flex h-full items-center justify-center text-sm text-gray-500">
              Нет пар на текущей неделе
            </div>
          )}
        </ChartCard>

        <div className="grid gap-4 xl:grid-cols-2">
          <div className="rounded-lg border border-gray-300 bg-white p-4 shadow-sm">
            <h2 className="mb-3 text-base font-semibold text-gray-900">Требует внимания: дефицит часов</h2>
            {stats.curriculumDeficits.length === 0 ? (
              <p className="py-6 text-center text-sm text-gray-500">Дефицита часов нет</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="text-xs uppercase tracking-wide text-gray-500">
                    <tr>
                      <th className="py-2 pr-3 font-medium">Группа</th>
                      <th className="py-2 pr-3 font-medium">Дисциплина</th>
                      <th className="py-2 pr-3 font-medium">План</th>
                      <th className="py-2 pr-3 font-medium">Факт</th>
                      <th className="py-2 font-medium">Дефицит</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-100">
                    {stats.curriculumDeficits.slice(0, 10).map((item) => (
                      <tr key={`${item.groupId}-${item.subjectId}`}>
                        <td className="py-2 pr-3 text-gray-700">{item.groupName}</td>
                        <td className="py-2 pr-3 text-gray-700">{item.subjectName}</td>
                        <td className="py-2 pr-3 text-gray-700">{item.plannedHours} ч.</td>
                        <td className="py-2 pr-3 text-gray-700">{item.actualHours} ч.</td>
                        <td className="py-2 font-medium text-red-600">{item.deficit} ч.</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <Link href="/admin/curriculum" className="mt-3 inline-block text-sm text-blue-700 hover:underline">
              Открыть учебные планы
            </Link>
          </div>

          <div className="rounded-lg border border-gray-300 bg-white p-4 shadow-sm">
            <h2 className="mb-3 text-base font-semibold text-gray-900">Требует внимания: перегрузка</h2>
            {stats.overloadedTeachers.length === 0 ? (
              <p className="py-6 text-center text-sm text-gray-500">
                Преподавателей с нагрузкой выше лимита нет
              </p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="text-xs uppercase tracking-wide text-gray-500">
                    <tr>
                      <th className="py-2 pr-3 font-medium">Преподаватель</th>
                      <th className="py-2 pr-3 font-medium">Пар в неделю</th>
                      <th className="py-2 font-medium">Лимит</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-100">
                    {stats.overloadedTeachers.map((item) => (
                      <tr key={item.teacherId}>
                        <td className="py-2 pr-3 text-gray-700">{item.teacherName}</td>
                        <td className="py-2 pr-3 font-medium text-red-600">{item.pairs}</td>
                        <td className="py-2 text-gray-700">{item.limit}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <Link href="/admin/workload" className="mt-3 inline-block text-sm text-blue-700 hover:underline">
              Открыть нагрузку
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}
