import { Suspense } from "react";
import AdminDashboardPage from "@/components/admin/AdminDashboardPage";

export const instant = false;

export default function Page() {
  return (
    <Suspense fallback={<div className="p-8 text-sm text-gray-500">Загрузка дашборда…</div>}>
      <AdminDashboardPage />
    </Suspense>
  );
}
