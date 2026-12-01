"use client";

import dynamic from "next/dynamic";

const Navbar = dynamic(() => import("@/components/Navbar"), {
  ssr: false,
  loading: () => <div className="h-10 w-48 animate-pulse bg-gray-200 rounded-md"></div>,
});

export default function ClientNavbar() {
  return <Navbar />;
}