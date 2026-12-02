"use client";

import type { Group, ScheduleEntry, TimeSlot } from "@/types/schedule";
import { LESSON_TYPE_LABEL } from "@/types/schedule";
import { formatTimeRange, getWeekDates, WEEK_DAYS } from "@/lib/date";

interface Props {
  weekStart: string;
  timeSlots: TimeSlot[];
  groups: Group[];
  entries: ScheduleEntry[];
}

function shortTeacher(entry: ScheduleEntry): string {
  const teacher = entry.teacher;
  const initials = [teacher.firstName, teacher.middleName]
    .filter(Boolean)
    .map((part) => `${part?.[0] ?? ""}.`)
    .join(" ");
  return `${teacher.lastName}${initials ? ` ${initials}` : ""}`.trim();
}

export default function MasterScheduleGrid({
  weekStart,
  timeSlots,
  groups,
  entries,
}: Props) {
  const dates = getWeekDates(weekStart);

  const entriesByKey = new Map<string, ScheduleEntry[]>();
  for (const entry of entries) {
    const key = `${entry.date}|${entry.timeSlot.id}|${entry.group.id}`;
    const bucket = entriesByKey.get(key) ?? [];
    bucket.push(entry);
    entriesByKey.set(key, bucket);
  }

  return (
    <div className="overflow-auto rounded-lg border border-gray-300 bg-white shadow-sm">
      <table className="min-w-[1100px] w-full border-separate border-spacing-0 text-sm">
        <thead>
          <tr>
            <th className="sticky left-0 top-0 z-30 w-[110px] border-b border-r border-gray-300 bg-gray-100 px-2 py-3 text-left text-xs font-semibold text-gray-700">
              День / Дата
            </th>
            <th className="sticky left-[110px] top-0 z-30 w-[120px] border-b border-r border-gray-300 bg-gray-100 px-2 py-3 text-left text-xs font-semibold text-gray-700">
              Пара
            </th>
            {groups.map((group) => (
              <th
                key={group.id}
                className="sticky top-0 z-20 min-w-[170px] border-b border-r border-gray-300 bg-gray-100 px-2 py-3 text-left text-xs font-semibold text-gray-700 last:border-r-0"
              >
                <div>{group.name}</div>
                <div className="mt-0.5 font-normal text-gray-500">{group.faculty}</div>
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {dates.map((date, dayIndex) =>
            timeSlots.map((slot, slotIndex) => {
              const dayLabel = WEEK_DAYS[dayIndex]?.label ?? "";
              const dateLabel = new Date(`${date}T00:00:00`).toLocaleDateString("ru-RU", {
                day: "2-digit",
                month: "2-digit",
                year: "numeric",
              });
              return (
                <tr key={`${date}-${slot.id}`}>
                  {slotIndex === 0 ? (
                    <td
                      rowSpan={timeSlots.length || 1}
                      className="sticky left-0 z-10 border-b border-r border-gray-300 bg-gray-50 px-2 py-3 align-top text-xs font-semibold text-gray-700"
                    >
                      <div className="uppercase">{dayLabel}</div>
                      <div className="mt-1 text-gray-500">{dateLabel}</div>
                    </td>
                  ) : null}
                  <td className="sticky left-[110px] z-10 border-b border-r border-gray-300 bg-white px-2 py-3 align-top text-xs text-gray-700">
                    <div className="font-semibold">{slot.pairNumber}.</div>
                    <div className="text-gray-500">
                      {formatTimeRange(slot.startTime, slot.endTime)}
                    </div>
                  </td>
                  {groups.map((group) => {
                    const cellEntries =
                      entriesByKey.get(`${date}|${slot.id}|${group.id}`) ?? [];
                    return (
                      <td
                        key={group.id}
                        className="border-b border-r border-gray-200 px-2 py-2 align-top last:border-r-0"
                      >
                        {cellEntries.length === 0 ? (
                          <div className="h-16" />
                        ) : (
                          <div className="flex flex-col gap-2">
                            {cellEntries.map((entry) => (
                              <div
                                key={entry.id}
                                className="min-h-16 rounded border border-gray-200 bg-white p-2"
                              >
                                <div className="text-[13px] font-semibold leading-snug text-gray-900">
                                  {entry.subject.name}
                                </div>
                                <div className="mt-1 text-[11px] text-gray-600">
                                  {LESSON_TYPE_LABEL[entry.lessonType]}
                                </div>
                                <div className="mt-1 text-[11px] text-gray-500">
                                  {shortTeacher(entry)}
                                </div>
                                <div className="mt-2 text-right text-[11px] font-semibold text-gray-800">
                                  {entry.room.number}
                                </div>
                              </div>
                            ))}
                          </div>
                        )}
                      </td>
                    );
                  })}
                </tr>
              );
            })
          )}
        </tbody>
      </table>
    </div>
  );
}
