"use client";

import { useEffect, useMemo, useRef, useState } from "react";

export interface MultiSelectOption {
  value: string;
  label: string;
}

interface Props {
  label: string;
  options: MultiSelectOption[];
  selected: string[];
  onChange: (values: string[]) => void;
  placeholder?: string;
  className?: string;
}

export default function MultiSelectDropdown({
  label,
  options,
  selected,
  onChange,
  placeholder = "Выберите...",
  className = "",
}: Props) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement | null>(null);
  const selectedSet = useMemo(() => new Set(selected), [selected]);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", onPointerDown);
    return () => document.removeEventListener("mousedown", onPointerDown);
  }, [open]);

  const toggle = (value: string) => {
    if (selectedSet.has(value)) onChange(selected.filter((item) => item !== value));
    else onChange([...selected, value]);
  };

  const summary = selected.length === 0
    ? placeholder
    : selected.length === 1
      ? (options.find((option) => option.value === selected[0])?.label ?? selected[0])
      : `Выбрано: ${selected.length}`;

  return (
    <div ref={rootRef} className={`relative ${className}`}>
      <button
        type="button"
        onClick={() => setOpen((value) => !value)}
        className="flex w-full items-center justify-between gap-2 rounded-md border border-gray-300 bg-white px-2 py-1.5 text-sm text-gray-800 outline-none hover:bg-gray-50 focus:border-blue-500"
        aria-haspopup="listbox"
        aria-expanded={open}
      >
        <span className="min-w-0 truncate text-left">
          <span className="text-gray-500">{label}: </span>
          <span className={selected.length === 0 ? "text-gray-400" : "text-gray-800"}>{summary}</span>
        </span>
        <span className="text-xs text-gray-400">▾</span>
      </button>
      {open ? (
        <div className="absolute z-30 mt-1 max-h-64 min-w-full overflow-auto rounded-md border border-gray-200 bg-white p-1 shadow-lg">
          {options.length === 0 ? (
            <div className="px-2 py-2 text-sm text-gray-500">Нет вариантов</div>
          ) : (
            options.map((option) => (
              <label key={option.value} className="flex cursor-pointer items-center gap-2 rounded px-2 py-1.5 text-sm text-gray-700 hover:bg-gray-50">
                <input
                  type="checkbox"
                  checked={selectedSet.has(option.value)}
                  onChange={() => toggle(option.value)}
                  className="h-4 w-4 rounded border-gray-300 text-blue-600"
                />
                <span className="truncate">{option.label}</span>
              </label>
            ))
          )}
          {selected.length > 0 ? (
            <button
              type="button"
              onClick={() => onChange([])}
              className="mt-1 w-full rounded px-2 py-1.5 text-left text-xs text-gray-500 hover:bg-gray-50"
            >
              Сбросить
            </button>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
