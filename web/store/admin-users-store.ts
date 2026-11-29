import { create } from "zustand";

type AdminUsersState = {
  searchQuery: string;
  roleFilter: string | "all";
  page: number;
  selectedUserId: number | null;
  setSearchQuery: (q: string) => void;
  setRoleFilter: (r: string | "all") => void;
  setPage: (page: number) => void;
  setSelectedUserId: (id: number | null) => void;
};

export const useAdminUsersStore = create<AdminUsersState>((set) => ({
  searchQuery: "",
  roleFilter: "all",
  page: 0,
  selectedUserId: null,
  // A different search or role is a different list: start it from its first page.
  setSearchQuery: (searchQuery) => set({ searchQuery, page: 0 }),
  setRoleFilter: (roleFilter) => set({ roleFilter, page: 0 }),
  setPage: (page) => set({ page }),
  setSelectedUserId: (selectedUserId) => set({ selectedUserId }),
}));