import { create } from "zustand";

/** `waiting`: nobody is handling it. `mine`: this dispatcher is. `all`: everything still open. */
export type DispatchTab = "waiting" | "mine" | "all";

const SOUND_KEY = "najda-dispatch-sound";

type DispatchStoreState = {
  selectedIncidentId: number | null;
  tab: DispatchTab;
  searchQuery: string;
  soundOn: boolean;
  setSelectedIncidentId: (id: number | null) => void;
  setTab: (tab: DispatchTab) => void;
  setSearchQuery: (q: string) => void;
  setSoundOn: (on: boolean) => void;
};

const readSound = () => {
  try {
    return localStorage.getItem(SOUND_KEY) !== "off";
  } catch {
    return true;
  }
};

export const useDispatchStore = create<DispatchStoreState>((set) => ({
  selectedIncidentId: null,
  tab: "waiting",
  searchQuery: "",
  soundOn: typeof window === "undefined" ? true : readSound(),
  setSelectedIncidentId: (selectedIncidentId) => set({ selectedIncidentId }),
  setTab: (tab) => set({ tab }),
  setSearchQuery: (searchQuery) => set({ searchQuery }),
  setSoundOn: (soundOn) => {
    try {
      localStorage.setItem(SOUND_KEY, soundOn ? "on" : "off");
    } catch {
      // private mode: the choice lasts until the page is closed
    }
    set({ soundOn });
  },
}));
