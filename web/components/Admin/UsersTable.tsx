"use client";

import { useEffect } from "react";
import { useTranslations } from "next-intl";
import { Search, RotateCcw, Check, X, ChevronLeft, ChevronRight } from "lucide-react";
import { useUsersPage } from "@/hooks/users/useUsersPage";
import { useUserSummary } from "@/hooks/users/useUserSummary";
import { useDebouncedValue } from "@/hooks/shared/useDebouncedValue";
import { ROLE_CONFIG } from "@/lib/auth/roles";
import { useAdminUsersStore } from "@/store/admin-users-store";
import type { User } from "@/types/user";
import KycBadge from "../Kyc/KycBadge";

const PAGE_SIZE = 20;

function roleBadgeClasses(roleName: string) {
  switch (roleName) {
    case "ADMIN":
    case "SUPER_ADMIN":
      return "bg-red-50 text-red-700 dark:bg-red-950/40 dark:text-red-300";
    case "DISPATCHER":
      return "bg-blue-50 text-blue-700 dark:bg-blue-950/40 dark:text-blue-300";
    case "HOSPITAL_STAFF":
      return "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300";
    default:
      return "bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300";
  }
}

function VerifiedIcon({ verified, label }: { verified: boolean; label: string }) {
  return verified ? (
    <Check className="w-4 h-4 text-emerald-500" role="img">
      <title>{`${label} verified`}</title>
    </Check>
  ) : (
    <X className="w-4 h-4 text-slate-300 dark:text-slate-600" role="img">
      <title>{`${label} not verified`}</title>
    </X>
  );
}
export default function UsersTable() {
  const tLabel = useTranslations("labels");
  const t = useTranslations("admin.users");
  const tRole = useTranslations("enums.role");
  const tCommon = useTranslations("common");
  const { searchQuery, setSearchQuery, roleFilter, setRoleFilter, page, setPage, setSelectedUserId } =
    useAdminUsersStore();

  // The server does the filtering and the paging: role and search cover every user, not just the page on screen.
  const search = useDebouncedValue(searchQuery.trim(), 300);
  const { data, isLoading, isError, error, refetch, isFetching } = useUsersPage({
    page,
    size: PAGE_SIZE,
    role: roleFilter === "all" ? undefined : roleFilter,
    search: search || undefined,
  });
  const { data: summary } = useUserSummary();

  const users = data?.content ?? [];
  const totalPages = data?.totalPages ?? 0;
  const totalElements = data?.totalElements ?? 0;

  // The chips are the roles that exist, not whichever happen to be on this page.
  const roles = Object.keys(ROLE_CONFIG).filter((role) => !summary || (summary.byRole[role] ?? 0) > 0 || role === roleFilter);

  // A page that no longer exists (users were removed, or a filter narrowed the list): step back to the last one.
  useEffect(() => {
    if (data && page > 0 && page >= data.totalPages) setPage(Math.max(0, data.totalPages - 1));
  }, [data, page, setPage]);

  return (
    <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl overflow-hidden">
      <div className="flex flex-col lg:flex-row lg:items-center gap-3 p-4 border-b border-slate-200 dark:border-slate-800">
        <div className="relative min-w-56 flex-1">
          <Search className="absolute inset-s-3 top-1/2 -translate-y-1/2 w-4 h-4 text-slate-400" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder={tLabel("searchUsers")}
            className="w-full ps-9 pe-3 py-2 bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded-md text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-blue-500 transition-colors"
          />
        </div>

        <div className="flex items-center gap-2 overflow-x-auto pb-1 sm:pb-0">
          <FilterChip active={roleFilter === "all"} onClick={() => setRoleFilter("all")}>
            {tCommon("all")}
          </FilterChip>
          {roles.map((role) => (
            <FilterChip key={role} active={roleFilter === role} onClick={() => setRoleFilter(role)}>
              {tRole(role)}
            </FilterChip>
          ))}
        </div>

        <button
          type="button"
          onClick={() => refetch()}
          disabled={isFetching}
          className="flex items-center gap-1.5 px-3 py-2 text-sm font-medium cursor-pointer text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-md transition-colors disabled:opacity-50"
        >
          <RotateCcw className={`w-4 h-4 ${isFetching ? "animate-spin" : ""}`} />
          <span className="hidden sm:inline">{tCommon("refresh")}</span>
        </button>
      </div>

      {isLoading ? (
        <div className="p-10 text-center text-sm text-slate-500 dark:text-slate-400">{tLabel("users")} {tCommon("loading")}…</div>
      ) : isError ? (
        <div className="p-10 text-center text-sm text-red-600 dark:text-red-400">
          {error instanceof Error ? error.message : tLabel("loadUsersError")}
        </div>
      ) : users.length === 0 ? (
        <div className="p-10 text-center text-sm text-slate-500 dark:text-slate-400">{tLabel("noUsers")}</div>
      ) : (
        <>
          <div className="hidden lg:block overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-slate-800 text-start text-xs uppercase tracking-wide text-slate-500 dark:text-slate-400">
                  <th className="px-4 py-3 font-medium">{tLabel("name")}</th>
                  <th className="px-4 py-3 font-medium">{tLabel("email")}</th>
                  <th className="px-4 py-3 font-medium">{tLabel("phone")}</th>
                  <th className="px-4 py-3 font-medium">{tLabel("role")}</th>
                  <th className="px-4 py-3 font-medium">{tLabel("status")}</th>
                  <th className="px-4 py-3 font-medium text-end">{tLabel("actions")}</th>
                </tr>
              </thead>
              <tbody>
                {users.map((u) => (
                  <UserRow key={u.id} user={u} onView={() => setSelectedUserId(u.id)} />
                ))}
              </tbody>
            </table>
          </div>

          <div className="lg:hidden divide-y divide-slate-200 dark:divide-slate-800">
            {users.map((u) => (
              <button
                key={u.id}
                type="button"
                onClick={() => setSelectedUserId(u.id)}
                className="w-full text-start p-4 hover:bg-slate-50 dark:hover:bg-slate-800/50 transition-colors"
              >
                <div className="flex items-center justify-between gap-2">
                  <p className="font-medium text-slate-900 dark:text-slate-100 truncate">
                    {u.firstName} {u.lastName}
                  </p>
                  <span className={`shrink-0 px-2 py-0.5 rounded-full text-xs font-medium ${roleBadgeClasses(u.roleName)}`}>
                    {tRole(u.roleName)}
                  </span>
                </div>
                <p className="text-sm text-slate-500 dark:text-slate-400 truncate mt-0.5">{u.email}</p>
              </button>
            ))}
          </div>
        </>
      )}
      
      {totalPages > 0 && (
        <div className="flex items-center justify-between gap-3 border-t border-slate-200 dark:border-slate-800 px-4 py-3 text-xs text-slate-500 dark:text-slate-400">
          <span>{t("pageOf", { page: page + 1, total: totalPages, count: totalElements })}</span>
          <div className="flex items-center gap-1">
            <button type="button" onClick={() => setPage(Math.max(0, page - 1))} disabled={page === 0} aria-label={t("previousPage")} className="cursor-pointer rounded-md border border-slate-200 dark:border-slate-700 p-1.5 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-40">
              <ChevronLeft className="h-4 w-4" />
            </button>
            <button type="button" onClick={() => setPage(Math.min(totalPages - 1, page + 1))} disabled={page >= totalPages - 1} aria-label={t("nextPage")} className="cursor-pointer rounded-md border border-slate-200 dark:border-slate-700 p-1.5 hover:bg-slate-50 dark:hover:bg-slate-800 disabled:opacity-40">
              <ChevronRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      )}

    </div>
  );
}

function FilterChip({ active, onClick, children }: { active: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={`shrink-0 px-3 py-1.5 rounded-full text-xs font-medium transition-colors cursor-pointer ${
        active
          ? "bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-900"
          : "bg-slate-100 text-slate-600 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700"
      }`}
    >
      {children}
    </button>
  );
}

function UserRow({ user, onView }: { user: User; onView: () => void }) {
  const tLabel = useTranslations("labels");
  const tRole = useTranslations("enums.role");
  
  return (
    <tr className="border-b border-slate-100 dark:border-slate-800/60 hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors">
      <td className="px-4 py-3 gap-1.5 font-medium text-slate-900 dark:text-slate-100 whitespace-nowrap">
        <span className="inline-flex items-center gap-1.5">
          {user.firstName} {user.lastName}
          <KycBadge status={user.kycStatus} badgeOnly />
        </span>
      </td>
      <td className="px-4 py-3 text-slate-600 dark:text-slate-300">
        <span className="inline-flex items-center gap-1.5">
          {user.email}
          <VerifiedIcon verified={user.emailVerified} label={tLabel("email")} />
        </span>
      </td>
      <td className="px-4 py-3 text-slate-600 dark:text-slate-300 whitespace-nowrap">
        {user.phone ? (
          <span className="inline-flex items-center gap-1.5">
            <span dir="ltr">{user.phone}</span>
            <VerifiedIcon verified={user.phoneVerified} label={tLabel("phone")} />
          </span>
        ) : (
          "—"
        )}
      </td>
      <td className="px-4 py-3">
        <span className={`px-2 py-0.5 rounded-full text-xs font-medium ${roleBadgeClasses(user.roleName)}`}>
          {tRole(user.roleName)}
        </span>
      </td>
      <td className="px-4 py-3">
        <span
          className={`px-2 py-0.5 rounded-full text-xs font-medium ${
            user.enabled
              ? "bg-emerald-50 text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-300"
              : "bg-slate-100 text-slate-500 dark:bg-slate-800 dark:text-slate-400"
          }`}
        >
          {user.enabled ? tLabel("active") : tLabel("disabled")}
        </span>
      </td>
      <td className="px-4 py-3 text-end">
        <button
          type="button"
          onClick={onView}
          className="px-3 py-1.5 text-xs font-medium cursor-pointer text-blue-600 dark:text-blue-400 hover:bg-blue-50 dark:hover:bg-blue-950/40 rounded-md transition-colors"
        >
          {tLabel("view")}
        </button>
      </td>
    </tr>
  );
}