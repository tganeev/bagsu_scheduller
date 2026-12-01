"use client";

import { useEffect, type ReactNode } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import AdminSidebar from "@/components/admin/AdminSidebar";
import { clearAuthSession, useAuthUser } from "@/lib/authStorage";

export default function AdminLayout({ children }: { children: ReactNode }) {
  const router = useRouter();
  const user = useAuthUser();
  const isAdmin = user?.role === "ADMIN";

  useEffect(() => {
    if (user && !isAdmin) {
      router.replace("/login");
    }
  }, [isAdmin, router, user]);

  if (!isAdmin) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-gray-50 text-sm text-gray-500">
        Проверка доступа…
      </div>
    );
  }

  const handleLogout = () => {
    clearAuthSession();
    router.push("/login");
  };

  return (
    <div className="min-h-screen bg-gray-100 lg:flex">
      <AdminSidebar />
      <div className="min-w-0 flex-1">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-gray-200 bg-white px-4 py-3">
          <div>
            <div className="text-sm font-semibold text-gray-900">Личный кабинет администратора</div>
            <div className="text-xs text-gray-500">Управление расписанием и справочниками</div>
          </div>
          <div className="flex items-center gap-3">
            <Link
              href="/admin"
              className="text-sm font-medium text-blue-700 hover:underline"
            >
              {user.email || user.name}
            </Link>
            <button
              type="button"
              onClick={handleLogout}
              className="rounded-md border border-gray-300 bg-white px-3 py-1.5 text-sm text-gray-700 hover:bg-gray-50"
            >
              Выйти
            </button>
          </div>
        </header>
        <main className="min-w-0">{children}</main>
      </div>
    </div>
  );
}
