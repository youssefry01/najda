import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { apiFetch } from "@/lib/api/client";
import { flattenPage, type Page, type RawPage } from "@/lib/api/page";
import { useLiveInvalidation } from "@/hooks/shared/useLiveInvalidation";
import type { User } from "@/types/user";

export type UsersPage = Page<User>;

/**
 * One page of users for the admin table. The server applies the role and the search, so they cover every user and
 * not just the page on screen. The previous page stays visible while the next one loads.
 */
export function useUsersPage({
  page,
  size,
  role,
  search,
  enabled,
}: {
  page: number;
  size: number;
  role?: string;
  search?: string;
  /** true: only active accounts; false: only disabled ones; omitted: both. */
  enabled?: boolean;
}) {
  // Any admin's edit (role, status, verification...) refreshes every open admin screen. The other users queries share
  // the ["users"] prefix, so this one subscription refreshes them too.
  useLiveInvalidation("/topic/users", ["users"]);

  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (role) params.set("role", role);
  if (search) params.set("search", search);
  if (enabled !== undefined) params.set("enabled", String(enabled));

  return useQuery({
    queryKey: ["users", "page", page, size, role ?? "all", search ?? "", enabled ?? "any"],
    queryFn: async () => flattenPage(await apiFetch<RawPage<User>>(`/api/users?${params.toString()}`)),
    placeholderData: keepPreviousData,
    staleTime: 30_000,
  });
}