"use client";

import { useDraggable } from "@dnd-kit/core";
import type { Subject, Teacher } from "@/types/schedule";

interface Props {
  subjects: Subject[];
  teachers: Teacher[];
}

function PaletteItem({
  id,
  data,
  title,
  subtitle,
}: {
  id: string;
  data: Record<string, string>;
  title: string;
  subtitle?: string;
}) {
  const { attributes, listeners, setNodeRef, isDragging } = useDraggable({ id, data });

  return (
    <div
      ref={setNodeRef}
      {...listeners}
      {...attributes}
      className={`cursor-grab rounded-md border border-gray-200 bg-white px-3 py-2 text-left shadow-sm transition hover:border-blue-300 hover:shadow active:cursor-grabbing ${
        isDragging ? "opacity-40" : ""
      }`}
    >
      <div className="text-sm font-medium text-gray-800">{title}</div>
      {subtitle && <div className="mt-0.5 text-[11px] text-gray-500">{subtitle}</div>}
    </div>
  );
}

export default function Palette({ subjects, teachers }: Props) {
  return (
    <aside className="flex w-full flex-col gap-4 rounded-lg border border-gray-300 bg-gray-50 p-3 lg:w-64 lg:shrink-0">
      <section>
        <h2 className="mb-2 text-xs font-bold uppercase tracking-wide text-gray-500">
          Дисциплины
        </h2>
        <div className="flex flex-col gap-2">
          {subjects.map((subject) => (
            <PaletteItem
              key={subject.id}
              id={`subject-${subject.id}`}
              data={{ type: "subject", subjectId: subject.id }}
              title={subject.name}
            />
          ))}
          {subjects.length === 0 && (
            <p className="text-xs text-gray-400">Нет дисциплин</p>
          )}
        </div>
      </section>

      <section>
        <h2 className="mb-2 text-xs font-bold uppercase tracking-wide text-gray-500">
          Преподаватели
        </h2>
        <div className="flex flex-col gap-2">
          {teachers.map((teacher) => (
            <PaletteItem
              key={teacher.id}
              id={`teacher-${teacher.id}`}
              data={{ type: "teacher", teacherId: teacher.id }}
              title={`${teacher.lastName} ${teacher.firstName}`}
              subtitle={teacher.department}
            />
          ))}
          {teachers.length === 0 && (
            <p className="text-xs text-gray-400">Нет преподавателей</p>
          )}
        </div>
      </section>

      <p className="mt-auto text-[11px] leading-snug text-gray-400">
        Перетащите дисциплину или преподавателя в ячейку, чтобы создать пару.
      </p>
    </aside>
  );
}
