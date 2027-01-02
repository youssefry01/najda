import type { Locale } from "@/lib/locale/config";
import type { LocalizedText } from "./guidance";

/** An awareness video. Only the link is ours: YouTube stores and plays it. */
export interface FirstAidVideo {
  id: string;
  youtubeId: string;
  /** The language spoken in the video. */
  language: Locale;
  title: LocalizedText;
  /** Who published it, shown as the credit. */
  source: string;
  visible: boolean;
}

/** A training centre advertising its courses. Booking and payment stay with the centre. */
export interface FirstAidPartner {
  id: string;
  name: LocalizedText;
  /** A small picture as a data: address. */
  logo: string | null;
  description: LocalizedText;
  city: LocalizedText;
  offer: LocalizedText | null;
  /** The last day of the offer, yyyy-MM-dd. */
  offerEndsOn: string | null;
  website: string | null;
  phone: string | null;
  whatsapp: string | null;
  visible: boolean;
}

export interface FirstAidContent {
  videos: FirstAidVideo[];
  partners: FirstAidPartner[];
}

export interface FirstAidDocument {
  version: number;
  updatedAt: string;
  content: FirstAidContent;
}
