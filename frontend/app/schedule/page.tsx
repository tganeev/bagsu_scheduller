"use client";

import Link from "next/link";

// Типизация для ячейки расписания
type Lesson = {
  title: string;
  type: string;
  teacher: string;
  room: string;
  note?: string;
} | null;

// Данные для таблицы (чтобы не дублировать HTML)
const scheduleData: Record<string, Lesson[][]> = {
  "ПНД 23.11.2026": [
    [
      { title: "Физическая подготовка", type: "ПЗ", teacher: "Канд.пед.наук Хужин Р.А.", room: "Спортзал" },
      null,
      { title: "Основы российской государственности", note: "(III. Российское мировоззрение и ценности российской цивилизации)", type: "ПЗ", teacher: "Канд.филос.наук Шарипов А.Р.", room: "205" },
      null
    ],
    [
      { title: "Основы российской государственности", note: "(III. Российское мировоззрение и ценности российской цивилизации)", type: "ПЗ", teacher: "Канд.филос.наук Шарипов А.Р.", room: "205" },
      { title: "Экономическая теория", type: "ЛК", teacher: "Канд.экон.наук Жилина Е.В.", room: "406" },
      { title: "История государства и права зарубежных стран", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "201Ц" },
      { title: "История государства и права зарубежных стран", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "201Ц" }
    ],
    [
      { title: "Математика", type: "ЛК", teacher: "Канд.физ/мат.наук Кондратьев Д.В.", room: "415" },
      { title: "Математика", type: "ЛК", teacher: "Канд.физ/мат.наук Кондратьев Д.В.", room: "415" },
      { title: "История государства и права России", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "201Ц" },
      { title: "История государства и права России", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "201Ц" }
    ],
    [null, null, null, null]
  ],
  "ВТ 24.11.2026": [
    [
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ПЗ", teacher: "Канд.пед.наук Савельева Е.А.", room: "206" },
      { title: "Иностранный язык", type: "ПЗ", teacher: "Канд.экон.наук Иркабаева З.Р., Преподаватель Кривошина М.А.", room: "404 / 407" },
      null,
      { title: "Русский язык и культура речи", type: "ПЗ", teacher: "Д-р филол.наук Салихова Э.А.", room: "415" }
    ],
    [
      { title: "Иностранный язык", type: "ПЗ", teacher: "Канд.экон.наук Иркабаева З.Р., Преподаватель Кривошина М.А.", room: "404 / 407" },
      { title: "Экономическая теория", type: "ЛК", teacher: "Канд.экон.наук Жилина Е.В.", room: "205" },
      { title: "Русский язык и культура речи", type: "ПЗ", teacher: "Д-р филол.наук Салихова Э.А.", room: "415" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ПЗ", teacher: "Канд.пед.наук Савельева Е.А.", room: "206" }
    ],
    [
      { title: "Введение в профессиональную деятельность", type: "ПЗ", teacher: "Канд.социол.наук Заборовская С.Г.", room: "205" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ПЗ", teacher: "Канд.пед.наук Савельева Е.А.", room: "206" },
      { title: "История государства и права зарубежных стран", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "209" },
      { title: "История государства и права зарубежных стран", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "209" }
    ],
    [
      null,
      null,
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ПЗ", teacher: "Канд.пед.наук Савельева Е.А.", room: "206" },
      null
    ]
  ],
  "СРД 25.11.2026": [
    [
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" }
    ],
    [
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" },
      { title: "Организация добровольческой (волонтерской) деятельности", type: "ЛК", teacher: "Канд.пед.наук Савельева Е.А.", room: "420" }
    ],
    [
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" }
    ],
    [
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" }
    ]
  ],
  "ЧТВ 26.11.2026": [
    [
      null,
      null,
      { title: "Физическая подготовка", type: "ПЗ", teacher: "Канд.пед.наук Хужин Р.А.", room: "Спортзал" },
      { title: "Иностранный язык", type: "ПЗ", teacher: "Преподаватель Кривошина М.А.", room: "415" }
    ],
    [
      null,
      { title: "Физическая подготовка", type: "ПЗ", teacher: "Канд.пед.наук Хужин Р.А.", room: "Спортзал" },
      { title: "Иностранный язык", type: "ПЗ", teacher: "Преподаватель Кривошина М.А.", room: "415" },
      { title: "Теория государства и права", type: "ПЗ", teacher: "Канд.юрид.наук Воронцова Н.Л.", room: "413" }
    ],
    [
      null,
      { title: "Экономическая теория", type: "ПЗ", teacher: "Канд.экон.наук Жилина Е.В.", room: "301Ц" },
      { title: "Теория государства и права", type: "ПЗ", teacher: "Канд.юрид.наук Воронцова Н.Л.", room: "413" },
      { title: "Физическая подготовка", type: "ПЗ", teacher: "Канд.пед.наук Хужин Р.А.", room: "Спортзал" }
    ],
    [null, null, null, null]
  ],
  "ПТН 27.11.2026": [
    [
      { title: "Русский язык и культура речи", type: "ПЗ", teacher: "Д-р филол.наук Салихова Э.А.", room: "201Ц" },
      { title: "Основы российской государственности", note: "(III. Российское мировоззрение и ценности российской цивилизации)", type: "ПЗ", teacher: "Канд.филос.наук Шарипов А.Р.", room: "102Ц" },
      null,
      null
    ],
    [
      { title: "Основы российской государственности", note: "(III. Российское мировоззрение и ценности российской цивилизации)", type: "ПЗ", teacher: "Канд.филос.наук Шарипов А.Р.", room: "102Ц" },
      { title: "Русский язык и культура речи", type: "ПЗ", teacher: "Д-р филол.наук Салихова Э.А.", room: "201Ц" },
      { title: "История государства и права России", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "209" },
      { title: "История государства и права России", type: "ЛК", teacher: "Канд.ист.наук Ибрагимова Е.Р.", room: "209" }
    ],
    [
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" }
    ],
    [
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" },
      { title: "История России", type: "ЛК", teacher: "Канд.ист.наук Исхакова Г.Р.", room: "209" }
    ]
  ]
};

const timeSlots = ["8.30-10.00", "10.10-11.40", "12.30-14.00", "14.10-15.40"];
const groups = ["ОБ-11-3", "ОЭБ-11-1", "ОЮБ-11-1", "ОЮБ-11-2"];

export default function SchedulePage() {
  return (
    <div className="min-h-screen bg-gray-50 p-4 md:p-8 font-sans">
      <div className="max-w-[1400px] mx-auto bg-white shadow-md rounded-lg overflow-hidden border border-gray-300">
        <div className="p-4 border-b border-gray-300 flex justify-between items-center bg-gray-100">
          <h1 className="text-xl font-bold text-gray-800">Расписание занятий</h1>
          <Link href="/" className="px-4 py-2 bg-blue-600 text-white rounded hover:bg-blue-700 text-sm transition-colors">
            ← Назад
          </Link>
        </div>
        
        <div className="overflow-x-auto p-2">
          <table className="w-full text-center border-collapse text-sm text-gray-900 border-2 border-gray-400">
            <thead>
              <tr className="bg-gray-100">
                <th className="border border-gray-400 p-2 w-12">Дн</th>
                <th className="border border-gray-400 p-2 w-16">Пара</th>
                {groups.map(g => <th key={g} className="border border-gray-400 p-2">{g}</th>)}
              </tr>
            </thead>
            <tbody>
              {Object.entries(scheduleData).map(([dayInfo, rows]) => {
                const [dayName, date] = dayInfo.split(" ");
                return rows.map((row, rowIndex) => (
                  <tr key={`${dayInfo}-${rowIndex}`}>
                    {rowIndex === 0 && (
                      <td rowSpan={4} className="border border-gray-400 p-2 font-bold bg-gray-50">
                        {dayName}<br/><span className="text-[10px] font-normal">{date}</span>
                      </td>
                    )}
                    <td className="border border-gray-400 p-2 text-xs">{timeSlots[rowIndex]}</td>
                    {row.map((lesson, colIndex) => (
                      <td key={colIndex} className="border border-gray-400 p-2 align-top">
                        {lesson ? (
                          <div className="flex flex-col h-full justify-between">
                            <div>
                              <div className="font-semibold leading-tight">{lesson.title}</div>
                              {lesson.note && <div className="text-[10px] text-gray-500 mt-1">{lesson.note}</div>}
                              <div className="text-xs text-gray-600 mt-1">{lesson.type}</div>
                              <div className="text-[11px] mt-1">{lesson.teacher}</div>
                            </div>
                            <div className="text-right text-xs mt-2 font-bold">{lesson.room}</div>
                          </div>
                        ) : null}
                      </td>
                    ))}
                  </tr>
                ));
              })}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}