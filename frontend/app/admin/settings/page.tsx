"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { useQuery } from "@tanstack/react-query";
import { CalendarRange, FileSpreadsheet, ShieldCheck, Users } from "lucide-react";
import { adminApi } from "@/lib/adminApi";
import { useAuthUser } from "@/lib/authStorage";
import RolePermissionsPanel from "@/components/settings/RolePermissionsPanel";
import UsersSettings from "@/components/settings/UsersSettings";
import ImportSettingsPanel from "@/components/settings/ImportSettingsPanel";
import PublicScheduleSettingsPanel from "@/components/settings/PublicScheduleSettingsPanel";

type Tab = "users" | "roles" | "import" | "public-schedule";

export default function SettingsPage() {
  const router = useRouter();
  const user = useAuthUser();
  const [tab, setTab] = useState<Tab>("users");
  const [selectedRoleId, setSelectedRoleId] = useState<string | null>(null);
  const [notice, setNotice] = useState("");

  useEffect(() => {
    if (user && user.role !== "ADMIN") {
      router.replace("/admin");
    }
  }, [router, user]);

  const rolesQuery = useQuery({
    queryKey: ["admin", "roles"],
    queryFn: adminApi.getRoles,
  });
  const roles = rolesQuery.data ?? [];
  const selectedRole =
    roles.find((role) => role.id === selectedRoleId) ?? roles[0] ?? null;

  if (!user || user.role !== "ADMIN") {
    return (
      <div className="flex min-h-[calc(100vh-64px)] items-center justify-center bg-[#f3f4f6] text-sm text-[#6b7280]">
        Проверка доступа…
      </div>
    );
  }

  return (
    <div className="min-h-[calc(100vh-64px)] bg-[#f3f4f6] p-4 md:p-6">
      <div className="mx-auto max-w-[1200px] space-y-4">
        <header className="rounded-[10px] border border-[#e5e7eb] bg-white px-5 py-5 shadow-sm md:px-6">
          <h1 className="text-xl font-bold text-[#111827]">Настройки</h1>
          <p className="mt-1 text-[13px] text-[#6b7280]">
            Управление пользователями, ролями и доступом к разделам системы.
          </p>
        </header>

        <div className="rounded-[10px] border border-[#e5e7eb] bg-white p-2">
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => {
                setTab("users");
                setNotice("");
              }}
              className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
                tab === "users"
                  ? "bg-[#eff6ff] text-[#1d4ed8]"
                  : "text-[#6b7280] hover:bg-[#f9fafb] hover:text-[#111827]"
              }`}
            >
              <Users size={16} />
              Пользователи
            </button>
            <button
              type="button"
              onClick={() => {
                setTab("roles");
                setNotice("");
              }}
              className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
                tab === "roles"
                  ? "bg-[#eff6ff] text-[#1d4ed8]"
                  : "text-[#6b7280] hover:bg-[#f9fafb] hover:text-[#111827]"
              }`}
            >
              <ShieldCheck size={16} />
              Роли и доступы
            </button>
            <button
              type="button"
              onClick={() => {
                setTab("import");
                setNotice("");
              }}
              className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
                tab === "import"
                  ? "bg-[#eff6ff] text-[#1d4ed8]"
                  : "text-[#6b7280] hover:bg-[#f9fafb] hover:text-[#111827]"
              }`}
            >
              <FileSpreadsheet size={16} />
              Настройки импорта
            </button>

            <button
              type="button"
              onClick={() => {
                setTab("public-schedule");
                setNotice("");
              }}
              className={`inline-flex items-center gap-2 rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
                tab === "public-schedule"
                  ? "bg-[#eff6ff] text-[#1d4ed8]"
                  : "text-[#6b7280] hover:bg-[#f9fafb] hover:text-[#111827]"
              }`}
            >
              <CalendarRange size={16} />
              Публичное расписание
            </button>
          </div>
        </div>

        {tab === "users" ? (
          <section className="rounded-[10px] border border-[#e5e7eb] bg-white p-5 shadow-sm md:p-6">
            <UsersSettings />
          </section>
        ) : tab === "roles" ? (
          <section className="space-y-4">
            {notice ? (
              <div className="rounded-lg border border-[#bbf7d0] bg-[#f0fdf4] px-3 py-2 text-sm text-[#166534]">
                {notice}
              </div>
            ) : null}
            <div className="grid gap-4 lg:grid-cols-[260px_minmax(0,1fr)]">
              <div className="rounded-[10px] border border-[#e5e7eb] bg-white p-2 shadow-sm">
                <div className="px-2 py-2 text-xs font-medium uppercase tracking-wide text-[#9ca3af]">
                  Роли
                </div>
                <div className="space-y-1">
                  {roles.map((role) => (
                    <button
                      key={role.id}
                      type="button"
                      onClick={() => {
                        setSelectedRoleId(role.id);
                        setNotice("");
                      }}
                      className={`flex w-full items-center justify-between gap-2 rounded-lg px-3 py-2.5 text-left text-sm transition-colors ${
                        selectedRole?.id === role.id
                          ? "bg-[#eff6ff] font-medium text-[#1d4ed8]"
                          : "text-[#374151] hover:bg-[#f9fafb]"
                      }`}
                    >
                      <span>{role.name}</span>
                      <span className="text-xs text-[#9ca3af]">{role.code}</span>
                    </button>
                  ))}
                  {!roles.length ? (
                    <div className="px-3 py-4 text-sm text-[#9ca3af]">
                      {rolesQuery.isLoading ? "Загрузка…" : "Роли не найдены"}
                    </div>
                  ) : null}
                </div>
              </div>

              {selectedRole ? (
                <RolePermissionsPanel
                  key={selectedRole.id}
                  role={selectedRole}
                  onSaved={setNotice}
                />
              ) : (
                <div className="rounded-[10px] border border-[#e5e7eb] bg-white p-5 text-sm text-[#6b7280]">
                  Выберите роль, чтобы настроить доступ.
                </div>
              )}
            </div>
          </section>
        ) : tab === "import" ? (
          <ImportSettingsPanel />
        ) : (
          <PublicScheduleSettingsPanel />
        )}
      </div>
    </div>
  );
}
