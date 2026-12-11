"use client";

import { z } from "zod";
import type { ColumnDef } from "@tanstack/react-table";
import CrudPage from "@/components/admin/CrudPage";
import { adminApi, type TimeSlotPayload } from "@/lib/adminApi";
import type { TimeSlot } from "@/types/schedule";

const timeSchema = z.string().regex(/^\d{2}:\d{2}$/, "Время в формате ЧЧ:ММ");

const schema = z.object({
  pairNumber: z.number().int().min(1, "Номер пары должен быть больше нуля"),
  startTime: timeSchema,
  endTime: timeSchema,
});

const columns: ColumnDef<TimeSlot>[] = [
  { accessorKey: "pairNumber", header: "Пара" },
  {
    accessorKey: "startTime",
    header: "Начало",
    cell: ({ getValue }) => String(getValue() ?? "").slice(0, 5),
  },
  {
    accessorKey: "endTime",
    header: "Конец",
    cell: ({ getValue }) => String(getValue() ?? "").slice(0, 5),
  },
];

export default function TimeSlotsPage() {
  return (
    <CrudPage<TimeSlot, TimeSlotPayload>
      title="Временные слоты"
      description="Номера пар и время их проведения."
      queryKey={["admin", "time-slots"]}
      columns={columns}
      fields={[
        { name: "pairNumber", label: "Номер пары", type: "number" },
        { name: "startTime", label: "Время начала", type: "time" },
        { name: "endTime", label: "Время конца", type: "time" },
      ]}
      schema={schema}
      defaultValues={{ pairNumber: 1, startTime: "08:30", endTime: "10:00" }}
      api={{
        list: adminApi.getTimeSlots,
        create: adminApi.createTimeSlot,
        update: adminApi.updateTimeSlot,
        remove: adminApi.deleteTimeSlot,
        removeBulk: adminApi.bulkDeleteTimeSlots,
      }}
      toPayload={(values) => ({
        pairNumber: Number(values.pairNumber ?? 1),
        startTime: String(values.startTime ?? "08:30"),
        endTime: String(values.endTime ?? "10:00"),
      })}
      fromItem={(item) => ({
        pairNumber: item.pairNumber,
        startTime: item.startTime.slice(0, 5),
        endTime: item.endTime.slice(0, 5),
      })}
    />
  );
}
