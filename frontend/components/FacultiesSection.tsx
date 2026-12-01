"use client";

import { ReactNode, useState, useEffect, useRef } from "react";
import { useRouter } from "next/navigation"; // <-- Импортируем роутер

// --- Иконки (SVG) ---
const DocumentIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z"/>
    <polyline points="14 2 14 8 20 8"/>
    <line x1="16" y1="13" x2="8" y2="13"/>
    <line x1="16" y1="17" x2="8" y2="17"/>
    <line x1="10" y1="9" x2="8" y2="9"/>
  </svg>
);

const HomeIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="m3 9 9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>
    <polyline points="9 22 9 12 15 12 15 22"/>
  </svg>
);

const BusIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="M8 6v6"/><path d="M15 6v6"/><path d="M2 12h19.6"/>
    <path d="M18 18h3s.5-1.7.8-2.8c.1-.4.2-.8.2-1.2 0-.4-.1-.8-.2-1.2l-1.4-5C20.1 6.8 19.1 6 18 6H4a2 2 0 0 0-2 2v10h3"/>
    <circle cx="7" cy="18" r="2"/><circle cx="17" cy="18" r="2"/>
  </svg>
);

const CalendarIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
    <rect width="18" height="18" x="3" y="4" rx="2" ry="2"/>
    <line x1="16" x2="16" y1="2" y2="6"/>
    <line x1="8" x2="8" y1="2" y2="6"/>
    <line x1="3" x2="21" y1="10" y2="10"/>
    <path d="M8 14h.01"/><path d="M12 14h.01"/><path d="M16 14h.01"/>
    <path d="M8 18h.01"/><path d="M12 18h.01"/><path d="M16 18h.01"/>
  </svg>
);

const CapIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="M21.42 10.922a1 1 0 0 0-.019-1.838L12.83 5.18a2 2 0 0 0-1.66 0L2.6 9.08a1 1 0 0 0 0 1.832l8.57 3.908a2 2 0 0 0 1.66 0z"/>
    <path d="M22 10v6"/>
    <path d="M6 12.5V16a6 3 0 0 0 12 0v-3.5"/>
  </svg>
);

const ScalesIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="m16 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z"/>
    <path d="m2 16 3-8 3 8c-.87.65-1.92 1-3 1s-2.13-.35-3-1Z"/>
    <path d="M7 21h10"/>
    <path d="M12 3v18"/>
    <path d="M3 7h2c2 0 5-1 7-2 2 1 5 2 7 2h2"/>
  </svg>
);

const BookIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H20v20H6.5a2.5 2.5 0 0 1 0-5H20"/>
  </svg>
);

const BuildingIcon = () => (
  <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className="inline-block mr-2 align-middle">
    <path d="M6 22V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v18Z"/>
    <path d="M6 12H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h2"/>
    <path d="M18 9h2a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-2"/>
    <path d="M10 6h4"/><path d="M10 10h4"/><path d="M10 14h4"/><path d="M10 18h4"/>
  </svg>
);

// --- Компоненты ---

function FormBox({ icon, title, onClick, isActive }: { icon: ReactNode; title: string; onClick?: () => void; isActive?: boolean }) {
  return (
    <button
      onClick={onClick}
      className={`w-52 border-2 ${isActive ? 'border-blue-500 bg-[#f0f7ff]' : 'border-gray-600 bg-[#e5e5e5]'} px-2 py-3 flex flex-col items-center justify-center text-center shadow-sm transition-all relative z-10`}
    >
      <div className="flex items-center text-[14px] font-bold text-gray-900 leading-tight">
        {icon}
        <span className="whitespace-pre-wrap">{title}</span>
      </div>
    </button>
  );
}

function LevelSection({ icon, title, forms }: { icon: ReactNode; title: string; forms: ReactNode }) {
  return (
    <div className="mb-10">
      <h3 className="text-2xl font-normal text-gray-800 mb-6 flex justify-center items-center">
        {icon} {title}
      </h3>
      <div className="flex flex-wrap justify-center gap-10">
        {forms}
      </div>
    </div>
  );
}

function FacultySection({ icon, title, children }: { icon: ReactNode; title: string; children: ReactNode }) {
  return (
    <div className="mb-14">
      <h2 className="text-3xl font-normal text-gray-800 mb-8 flex justify-center items-center text-center">
        {icon} {title}
      </h2>
      {children}
    </div>
  );
}

// Выпадающий список без ромбика
function FloatingFileList({ files, onClose, triggerRef }: { files: { title: string; subtitle: string }[]; onClose: () => void; triggerRef: React.RefObject<HTMLDivElement | null> }) {
  const ref = useRef<HTMLDivElement>(null);
  const router = useRouter();

  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      // Проверяем, что клик был не по меню и не по кнопке, которая его открыла
      if (
        ref.current && !ref.current.contains(event.target as Node) &&
        (!triggerRef.current || !triggerRef.current.contains(event.target as Node))
      ) {
        onClose();
      }
    }
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, [onClose, triggerRef]);

  const handleFileClick = (index: number) => {
    // Если нажата первая кнопка, переходим на страницу расписания
    if (index === 0) {
      router.push("/schedule");
    } else {
      // Для остальных кнопок - заглушка
      alert("Эта страница еще в разработке");
    }
  };

  return (
    <div
      ref={ref}
      className="absolute top-1/2 -translate-y-1/2 left-[105%] flex flex-col gap-3 w-72 z-50 ml-4"
    >
      {files.map((file, idx) => (
        <button
          key={idx}
          onClick={() => handleFileClick(idx)}
          className="relative w-full text-left bg-gradient-to-r from-[#1e40af] to-[#172554] text-white rounded-lg shadow-md hover:shadow-lg hover:from-[#1e3a8a] hover:to-[#1e3a8a] transition-all duration-200 animate-in fade-in slide-in-from-left-2 flex items-center p-3 gap-3"
          style={{ animationDelay: `${idx * 60}ms`, animationFillMode: 'both' }}
        >
          <div className="flex-shrink-0 bg-white/20 p-1.5 rounded">
            <CalendarIcon />
          </div>
          <div className="flex flex-col">
            <span className="text-[13px] font-medium opacity-90">{file.title}</span>
            <span className="text-sm font-semibold leading-tight">{file.subtitle}</span>
          </div>
        </button>
      ))}
    </div>
  );
}

export default function FacultiesSection() {
  const [activeForm, setActiveForm] = useState<string | null>(null);
  const buttonRef = useRef<HTMLDivElement>(null); // Реф для кнопки, чтобы не закрывать меню при клике на нее

  const toggleForm = (id: string) => {
    setActiveForm((prev) => (prev === id ? null : id));
  };

  const scheduleFiles = [
    { title: "Расписание:", subtitle: "1 курс — 23—28 ноября" },
    { title: "Расписание:", subtitle: "Магистратура — 30 ноября — 2 декабря" },
    { title: "Расписание:", subtitle: "Магистратура — 23—28 ноября" },
    { title: "Расписание:", subtitle: "1 курс — 30 ноября — 5 декабря" },
  ];

  const renderForms = (facultyId: string, levelId: string) => {
    const forms = [
      { id: "fulltime", icon: <DocumentIcon />, title: "Очная\nформа обучения" },
      { id: "extramural", icon: <HomeIcon />, title: "Заочная\nформа обучения" },
      { id: "parttime", icon: <BusIcon />, title: "Очно-заочная\nформа обучения" },
    ];

    return (
      <>
        {forms.map((form) => {
          const uniqueId = `${facultyId}-${levelId}-${form.id}`;
          const isActive = activeForm === uniqueId;
          // Привязываем реф только к кнопке "Очная форма обучения"
          const isRefNeeded = facultyId === "gmu" && levelId === "bachelor" && form.id === "fulltime";

          return (
            <div key={form.id} className="relative flex justify-center" ref={isRefNeeded ? buttonRef : null}>
              <FormBox
                icon={form.icon}
                title={form.title}
                isActive={isActive}
                onClick={() => toggleForm(uniqueId)}
              />

              {isActive && isRefNeeded && (
                <FloatingFileList
                  files={scheduleFiles}
                  onClose={() => setActiveForm(null)}
                  triggerRef={buttonRef}
                />
              )}
            </div>
          );
        })}
      </>
    );
  };

  return (
    <div className="w-full py-6 relative">
      <FacultySection icon={<BuildingIcon />} title="Факультет государственного и муниципального управления и экономики">
        <LevelSection
          icon={<CapIcon />}
          title="Уровень бакалавриата"
          forms={renderForms("gmu", "bachelor")}
        />
        <LevelSection
          icon={<BookIcon />}
          title="Уровень магистратуры"
          forms={renderForms("gmu", "master")}
        />
      </FacultySection>

      <div className="h-3 w-full bg-gradient-to-r from-gray-200 via-gray-400 to-gray-200 rounded-full my-12 shadow-inner" />

      <FacultySection icon={<ScalesIcon />} title="Юридический факультет">
        <LevelSection
          icon={<CapIcon />}
          title="Уровень бакалавриата"
          forms={renderForms("law", "bachelor")}
        />
        <LevelSection
          icon={<BookIcon />}
          title="Уровень магистратуры"
          forms={renderForms("law", "master")}
        />
      </FacultySection>
    </div>
  );
}