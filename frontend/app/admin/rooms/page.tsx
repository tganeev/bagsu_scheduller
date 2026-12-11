"use client";

import { z } from "zod";
import type { ColumnDef } from "@tanstack/react-table";
import CrudPage from "@/components/admin/CrudPage";
import { adminApi, type RoomPayload } from "@/lib/adminApi";
import type { Room } from "@/types/schedule";

const schema = z.object({
  number: z.string().min(1, "Укажите номер аудитории"),
  building: z.string().min(1, "Укажите здание"),
  capacity: z.number().int().min(1, "Вместимость должна быть больше нуля"),
});

const columns: ColumnDef<Room>[] = [
  { accessorKey: "number", header: "Номер" },
  {
    accessorKey: "building",
    header: "Здание",
    cell: ({ getValue }) => String(getValue() ?? "—"),
  },
  {
    accessorKey: "capacity",
    header: "Вместимость",
    cell: ({ getValue }) => String(getValue() ?? "—"),
  },
];

export default function RoomsPage() {
  return (
    <CrudPage<Room, RoomPayload>
      title="Аудитории"
      description="Аудиторный фонд с указанием здания и вместимости."
      queryKey={["admin", "rooms"]}
      columns={columns}
      fields={[
        { name: "number", label: "Номер" },
        { name: "building", label: "Здание" },
        { name: "capacity", label: "Вместимость", type: "number" },
      ]}
      schema={schema}
      defaultValues={{ number: "", building: "Главный корпус", capacity: 30 }}
      api={{
        list: adminApi.getRooms,
        create: adminApi.createRoom,
        update: adminApi.updateRoom,
        remove: adminApi.deleteRoom,
        removeBulk: adminApi.bulkDeleteRooms,
      }}
      toPayload={(values) => ({
        number: String(values.number ?? ""),
        building: String(values.building ?? ""),
        capacity: Number(values.capacity ?? 0),
      })}
      fromItem={(item) => ({
        number: item.number,
        building: item.building ?? "Главный корпус",
        capacity: item.capacity ?? 30,
      })}
    />
  );
}
