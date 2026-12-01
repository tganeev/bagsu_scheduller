import { Suspense } from "react";
import dynamic from "next/dynamic"; // <-- Добавляем импорт
import CalendarSection from "@/components/calendar/CalendarSection";

// Загружаем Navbar ТОЛЬКО на клиенте, чтобы избежать конфликта гидратации
const Navbar = dynamic(() => import("@/components/Navbar"), { 
  ssr: false,
  loading: () => <div className="h-10 w-48 animate-pulse bg-gray-200 rounded-md"></div>
});

export default function HomePage() {
  return (
    <main className="min-h-screen p-6 bg-gray-50">
      <header className="max-w-6xl mx-auto mb-6 flex flex-col md:flex-row md:justify-between md:items-start gap-4">
        <div>
          <h1 className="text-3xl font-bold">Way of Learning</h1>
          <p className="text-gray-600 mt-1">
            Free English sessions — find a slot and join.
          </p>
        </div>
        
        <Navbar />
      </header>

      <section className="max-w-6xl mx-auto bg-white rounded-lg shadow p-4">
        <Suspense fallback={<div className="p-8 text-center text-gray-500">Loading calendar…</div>}>
          <CalendarSection />
        </Suspense>
      </section>
    </main>
  );
}