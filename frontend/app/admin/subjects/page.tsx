"use client";

import { z } from "zod";
import type { ColumnDef } from "@tanstack/react-table";
import CrudPage from "@/components/admin/CrudPage";
import { adminApi, type SubjectPayload } from "@/lib/adminApi";
import type { Subject } from "@/types/schedule";

const schema = z.object({
  name: z.string().min(1, "Укажите название дисциплины"),
});

const columns: ColumnDef<Subject>[] = [
  { accessorKey: "name", header: "Название" },
];

export default function SubjectsPage() {
  return (
    <CrudPage<Subject, SubjectPayload>
      title="Дисциплины"
      description="Справочник учебных дисциплин."
      queryKey={["admin", "subjects"]}
      columns={columns}
      fields={[{ name: "name", label: "Название" }]}
      schema={schema}
      defaultValues={{ name: "" }}
      api={{
        list: adminApi.getSubjects,
        create: adminApi.createSubject,
        update: adminApi.updateSubject,
        remove: adminApi.deleteSubject,
      }}
      toPayload={(values) => ({ name: String(values.name ?? "") })}
      fromItem={(item) => ({ name: item.name })}
    />
  );
}
