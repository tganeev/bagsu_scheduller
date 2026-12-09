import { Suspense } from "react";
import ScheduleBuilderPage from "@/components/schedule/ScheduleBuilderPage";

export const instant = false;

export default function Page() {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-screen items-center justify-center bg-gray-100 text-sm text-gray-500">
          Загрузка конструктора…
        </div>
      }
    >
      <ScheduleBuilderPage />
    </Suspense>
  );
}
