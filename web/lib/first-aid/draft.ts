import { emptyText } from "@/lib/guidance/draft";
import type { FirstAidContent, FirstAidPartner, FirstAidVideo } from "@/types/firstAid";
import type { LocalizedText } from "@/types/guidance";

const newId = (kind: string) => `${kind}-${crypto.randomUUID().slice(0, 8)}`;

export const newVideo = (): FirstAidVideo => ({
  id: newId("video"), youtubeId: "", language: "ar", title: emptyText(), source: "", visible: true,
});

export const newPartner = (): FirstAidPartner => ({
  id: newId("partner"), name: emptyText(), logo: null, description: emptyText(), city: emptyText(), offer: null,
  offerEndsOn: null, website: null, phone: null, whatsapp: null, visible: true,
});

const isFilled = (text: LocalizedText) => Object.values(text).every((value) => value.trim() !== "");
const isBlank = (text: LocalizedText) => Object.values(text).every((value) => value.trim() === "");

/** An offer that was opened but left blank means "no offer". */
export const normalizeContent = (content: FirstAidContent): FirstAidContent => ({
  ...content,
  partners: content.partners.map((partner) =>
    partner.offer && isBlank(partner.offer) ? { ...partner, offer: null, offerEndsOn: null } : partner),
});

/** A quick check so Save can be disabled with a hint. The server re-checks everything. */
export function isContentComplete(content: FirstAidContent): boolean {
  const { videos, partners } = normalizeContent(content);
  return (
    videos.every((video) => video.youtubeId !== "" && video.source.trim() !== "" && isFilled(video.title)) &&
    partners.every((partner) =>
      [partner.name, partner.description, partner.city, ...(partner.offer ? [partner.offer] : [])].every(isFilled) &&
      [partner.website, partner.phone, partner.whatsapp].some((contact) => contact?.trim()))
  );
}
