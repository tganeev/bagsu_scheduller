"use client";

import { z } from "zod";
import type { ColumnDef } from "@tanstack/react-table";
import CrudPage from "@/components/admin/CrudPage";
import { adminApi, type GroupPayload } from "@/lib/adminApi";
import type { Group } from "@/types/schedule";

const schema = z.object({
  name: z.string().min(1, "Укажите название группы"),
  faculty: z.string().min(1, "Укажите факультет"),
  course: z.number().int().min(1, "Курс от 1 до 6").max(6, "Курс от 1 до 6"),
  studyForm: z.string().min(1, "Укажите форму обучения"),
});

const columns: ColumnDef<Group>[] = [
  { accessorKey: "name", header: "Название" },
  { accessorKey: "faculty", header: "Факультет" },
  { accessorKey: "course", header: "Курс" },
  {
    accessorKey: "studyForm",
    header: "Форма",
    cell: ({ getValue }) => String(getValue() ?? "—"),
  },
];

export default function GroupsPage() {
  return (
    <CrudPage<Group, GroupPayload>
      title="Группы"
      description="Учебные группы, факультеты, курсы и формы обучения."
      queryKey={["admin", "groups"]}
      columns={columns}
      fields={[
        { name: "name", label: "Название" },
        { name: "faculty", label: "Факультет" },
        { name: "course", label: "Курс", type: "number" },
        {
          name: "studyForm",
          label: "Форма обучения",
          type: "select",
          options: [
            { label: "Очная", value: "Очная" },
            { label: "Заочная", value: "Заочная" },
            { label: "Очно-заочная", value: "Очно-заочная" },
          ],
        },
      ]}
      schema={schema}
      defaultValues={{ name: "", faculty: "", course: 1, studyForm: "Очная" }}
      api={{
        list: adminApi.getGroups,
        create: adminApi.createGroup,
        update: adminApi.updateGroup,
        remove: adminApi.deleteGroup,
      }}
      toPayload={(values) => ({
        name: String(values.name ?? ""),
        faculty: String(values.faculty ?? ""),
        course: Number(values.course ?? 1),
        studyForm: String(values.studyForm ?? "Очная"),
      })}
      fromItem={(item) => ({
        name: item.name,
        faculty: item.faculty,
        course: item.course,
        studyForm: item.studyForm ?? "Очная",
      })}
    />
  );
}
