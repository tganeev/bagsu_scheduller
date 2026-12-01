"use client";

import { useEffect, useSyncExternalStore, type ReactNode } from "react";
import { useRouter } from "next/navigation";

function subscribe(callback: () => void) {
  window.addEventListener("storage", callback);
  return () => window.removeEventListener("storage", callback);
}

function getSnapshot() {
  const token = localStorage.getItem("token");
  const storedUser = localStorage.getItem("user");
  try {
    return Boolean(token) && JSON.parse(storedUser ?? "{}").role === "ADMIN";
  } catch {
    return false;
  }
}

function getServerSnapshot() {
  return false;
}

export default function AdminLayout({ children }: { children: ReactNode }) {
  const router = useRouter();
  const isAdmin = useSyncExternalStore(subscribe, getSnapshot, getServerSnapshot);

  useEffect(() => {
    if (!isAdmin) {
      router.replace("/login");
    }
  }, [isAdmin, router]);

  if (!isAdmin) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-gray-50 text-sm text-gray-500">
        Проверка доступа…
      </div>
    );
  }

  return <>{children}</>;
}
