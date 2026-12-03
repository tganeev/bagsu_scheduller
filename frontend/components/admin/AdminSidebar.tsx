"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const menu = [
  { href: "/admin", label: "Дашборд", icon: "📊", exact: true },
  { href: "/admin/teachers", label: "Преподаватели", icon: "👨‍🏫" },
  { href: "/admin/groups", label: "Группы", icon: "👥" },
  { href: "/admin/subjects", label: "Дисциплины", icon: "📚" },
  { href: "/admin/rooms", label: "Аудитории", icon: "🚪" },
  { href: "/admin/time-slots", label: "Временные слоты", icon: "⏰" },
  { href: "/admin/curriculum", label: "Учебные планы", icon: "📋" },
  { href: "/admin/workload", label: "Нагрузка", icon: "⚖️" },
  { href: "/admin/generator", label: "Генератор расписания", icon: "✨" },
  { href: "/admin/ai-assistant", label: "AI Ассистент", icon: "🤖" },
  { href: "/admin/schedule-builder", label: "Конструктор расписания", icon: "📅" },
];

export default function AdminSidebar() {
  const pathname = usePathname();

  return (
    <aside className="w-full shrink-0 border-b border-gray-200 bg-slate-900 text-slate-100 lg:min-h-screen lg:w-72 lg:border-b-0 lg:border-r">
      <div className="p-5">
        <Link href="/admin" className="block">
          <div className="text-lg font-bold">Way of Learning</div>
          <div className="text-xs text-slate-400">Кабинет деканата</div>
        </Link>
      </div>
      <nav className="flex gap-1 overflow-x-auto px-3 pb-4 lg:flex-col lg:overflow-visible">
        {menu.map((item) => {
          const active = item.exact
            ? pathname === item.href
            : pathname === item.href || pathname.startsWith(`${item.href}/`);
          return (
            <Link
              key={item.href}
              href={item.href}
              className={`flex shrink-0 items-center gap-3 rounded-md px-3 py-2.5 text-sm transition-colors ${
                active
                  ? "bg-blue-600 text-white"
                  : "text-slate-300 hover:bg-slate-800 hover:text-white"
              }`}
            >
              <span aria-hidden>{item.icon}</span>
              <span>{item.label}</span>
            </Link>
          );
        })}
      </nav>
    </aside>
  );
}
