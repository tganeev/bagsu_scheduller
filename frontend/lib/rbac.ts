import type { AuthUser } from "@/lib/authStorage";

export const STAFF_ROLES = ["ADMIN", "DEAN", "SCHEDULER"];

export const DEFAULT_PERMISSIONS: Record<string, string[]> = {
  ADMIN: [
    "DASHBOARD",
    "TEACHERS",
    "GROUPS",
    "SUBJECTS",
    "ROOMS",
    "TIME_SLOTS",
    "CURRICULUM",
    "ACADEMIC_CALENDAR",
    "WORKLOAD",
    "GENERATOR",
    "AI_ASSISTANT",
    "SCHEDULE_BUILDER",
    "VERSION_MANAGEMENT",
    "CONDUCTED_CONTROL",
    "SCHEDULE_GRAPH",
    "SETTINGS",
    "TEACHER_DASHBOARD",
  ],
  SCHEDULER: [
    "DASHBOARD",
    "TEACHERS",
    "GROUPS",
    "SUBJECTS",
    "ROOMS",
    "TIME_SLOTS",
    "CURRICULUM",
    "ACADEMIC_CALENDAR",
    "GENERATOR",
    "AI_ASSISTANT",
    "SCHEDULE_BUILDER",
    "VERSION_MANAGEMENT",
    "SCHEDULE_GRAPH",
  ],
  DEAN: ["DASHBOARD", "GROUPS", "CURRICULUM", "ACADEMIC_CALENDAR", "WORKLOAD"],
  TEACHER: ["TEACHER_DASHBOARD"],
};

export function permissionsForUser(user: AuthUser | null | undefined): string[] {
  if (!user) return [];
  if (user.role === "ADMIN") {
    return DEFAULT_PERMISSIONS.ADMIN;
  }
  const permissions = user.permissions?.length
    ? user.permissions
    : DEFAULT_PERMISSIONS[user.role] ?? [];
  return permissions.filter((section) => section !== "SETTINGS");
}

export function canAccessSection(
  user: AuthUser | null | undefined,
  section: string,
): boolean {
  return permissionsForUser(user).includes(section);
}

export function isStaffRole(role: string | undefined): boolean {
  return Boolean(role && STAFF_ROLES.includes(role));
}

interface AdminRoute {
  href: string;
  section: string;
  exact?: boolean;
}

const ADMIN_ROUTES: AdminRoute[] = [
  { href: "/admin", section: "DASHBOARD", exact: true },
  { href: "/admin/teachers", section: "TEACHERS" },
  { href: "/admin/groups", section: "GROUPS" },
  { href: "/admin/subjects", section: "SUBJECTS" },
  { href: "/admin/rooms", section: "ROOMS" },
  { href: "/admin/time-slots", section: "TIME_SLOTS" },
  { href: "/admin/curriculum", section: "CURRICULUM" },
  { href: "/admin/academic-calendar", section: "ACADEMIC_CALENDAR" },
  { href: "/admin/workload", section: "WORKLOAD" },
  { href: "/admin/generator", section: "GENERATOR" },
  { href: "/admin/ai-assistant", section: "AI_ASSISTANT" },
  { href: "/admin/schedule-builder", section: "SCHEDULE_BUILDER" },
  { href: "/admin/version-management", section: "VERSION_MANAGEMENT" },
  { href: "/admin/conducted-control", section: "CONDUCTED_CONTROL" },
  { href: "/admin/schedule-graph", section: "SCHEDULE_GRAPH" },
  { href: "/admin/settings", section: "SETTINGS" },
];

export function sectionForAdminPath(pathname: string): string | null {
  const route = [...ADMIN_ROUTES]
    .sort((left, right) => right.href.length - left.href.length)
    .find((item) =>
      item.exact
        ? pathname === item.href
        : pathname === item.href || pathname.startsWith(`${item.href}/`),
    );
  return route?.section ?? null;
}

export function firstAllowedAdminPath(
  user: AuthUser | null | undefined,
): string {
  const permissions = permissionsForUser(user);
  const route = ADMIN_ROUTES.find((item) => permissions.includes(item.section));
  return route?.href ?? "/login";
}

