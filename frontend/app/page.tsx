// app/page.tsx
import { Suspense } from "react";
import ClientNavbar from "@/components/ClientNavbar";
import FacultiesSection from "@/components/FacultiesSection";

export default function HomePage() {
  return (
    <main className="min-h-screen p-6 bg-gray-50 font-sans text-gray-900">
      <header className="max-w-6xl mx-auto mb-10 flex flex-col md:flex-row md:justify-between md:items-start gap-4">
        <div>
          <h1 className="text-3xl font-bold">ИС «Расписание»</h1>
        </div>

        {/* Используем обертку */}
        <ClientNavbar />
      </header>

      <section className="max-w-5xl mx-auto bg-white rounded-lg shadow p-8">
        <Suspense fallback={<div className="p-8 text-center text-gray-500">Loading faculties…</div>}>
          <FacultiesSection />
        </Suspense>
      </section>
    </main>
  );
}