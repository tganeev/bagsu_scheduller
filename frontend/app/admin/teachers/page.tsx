"use client";

import { z } from "zod";
import type { ColumnDef } from "@tanstack/react-table";
import CrudPage from "@/components/admin/CrudPage";
import { adminApi, type TeacherPayload } from "@/lib/adminApi";
import type { Teacher } from "@/types/schedule";

const schema = z.object({
  lastName: z.string().min(1, "Укажите фамилию"),
  firstName: z.string().min(1, "Укажите имя"),
  middleName: z.string().optional(),
  department: z.string().min(1, "Укажите кафедру"),
});

const columns: ColumnDef<Teacher>[] = [
  { accessorKey: "lastName", header: "Фамилия" },
  { accessorKey: "firstName", header: "Имя" },
  { accessorKey: "middleName", header: "Отчество" },
  { accessorKey: "department", header: "Кафедра" },
];

export default function TeachersPage() {
  return (
    <CrudPage<Teacher, TeacherPayload>
      title="Преподаватели"
      description="Справочник преподавателей и кафедр."
      queryKey={["admin", "teachers"]}
      columns={columns}
      fields={[
        { name: "lastName", label: "Фамилия" },
        { name: "firstName", label: "Имя" },
        { name: "middleName", label: "Отчество" },
        { name: "department", label: "Кафедра" },
      ]}
      schema={schema}
      defaultValues={{ lastName: "", firstName: "", middleName: "", department: "" }}
      api={{
        list: adminApi.getTeachers,
        create: adminApi.createTeacher,
        update: adminApi.updateTeacher,
        remove: adminApi.deleteTeacher,
        removeBulk: adminApi.bulkDeleteTeachers,
      }}
      toPayload={(values) => ({
        lastName: String(values.lastName ?? ""),
        firstName: String(values.firstName ?? ""),
        middleName: String(values.middleName ?? ""),
        department: String(values.department ?? ""),
      })}
      fromItem={(item) => ({
        lastName: item.lastName,
        firstName: item.firstName,
        middleName: item.middleName ?? "",
        department: item.department,
      })}
    />
  );
}
