import { create } from "zustand";

/** `waiting`: nobody is handling it. `mine`: this dispatcher is. `all`: everything still open. */
export type DispatchTab = "waiting" | "mine" | "all";

type DispatchStoreState = {
  selectedIncidentId: number | null;
  tab: DispatchTab;
  searchQuery: string;
  setSelectedIncidentId: (id: number | null) => void;
  setTab: (tab: DispatchTab) => void;
  setSearchQuery: (q: string) => void;
};

export const useDispatchStore = create<DispatchStoreState>((set) => ({
  selectedIncidentId: null,
  tab: "waiting",
  searchQuery: "",
  setSelectedIncidentId: (selectedIncidentId) => set({ selectedIncidentId }),
  setTab: (tab) => set({ tab }),
  setSearchQuery: (searchQuery) => set({ searchQuery }),
}));
