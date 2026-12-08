import { Suspense } from "react";
import TeacherDashboard from "@/components/teacher/TeacherDashboard";

export const instant = false;

export default function TeacherDashboardPage() {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-screen items-center justify-center bg-[#f3f4f6] text-sm text-[#6b7280]">
          Загрузка кабинета…
        </div>
      }
    >
      <TeacherDashboard />
    </Suspense>
  );
}
