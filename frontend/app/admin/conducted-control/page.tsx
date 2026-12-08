import { Suspense } from "react";
import ConductedControlPage from "@/components/conducted/ConductedControlPage";

export const instant = false;

export default function Page() {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-[calc(100vh-64px)] items-center justify-center bg-[#f3f4f6] text-sm text-[#6b7280]">
          Загрузка…
        </div>
      }
    >
      <ConductedControlPage />
    </Suspense>
  );
}
