import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { NextIntlClientProvider } from "next-intl";
import { afterEach, expect, test } from "vitest";
import PartnerCard from "@/components/FirstAid/PartnerCard";
import VideoCard from "@/components/FirstAid/VideoCard";
import { isContentComplete, newPartner, newVideo, normalizeContent } from "@/lib/first-aid/draft";
import { youtubeIdOf } from "@/lib/first-aid/youtube";
import messages from "@/messages/en.json";
import type { FirstAidPartner, FirstAidVideo } from "@/types/firstAid";

afterEach(cleanup);

const show = (element: React.ReactNode) =>
  render(<NextIntlClientProvider locale="en" messages={messages}>{element}</NextIntlClientProvider>);

const both = (text: string) => ({ en: text, ar: text });
const VIDEO: FirstAidVideo = { ...newVideo(), youtubeId: "kTYtDSWtfbA", title: both("CPR"), source: "BBC" };
const PARTNER: FirstAidPartner = { ...newPartner(), name: both("Centre"), description: both("Courses"), city: both("Cairo"), whatsapp: "+201012345678" };

test.each([
  ["https://www.youtube.com/watch?v=kTYtDSWtfbA&t=12s", "kTYtDSWtfbA"],
  ["https://youtu.be/kTYtDSWtfbA?si=abc", "kTYtDSWtfbA"],
  ["youtube.com/shorts/kTYtDSWtfbA", "kTYtDSWtfbA"],
  ["  kTYtDSWtfbA ", "kTYtDSWtfbA"],
  ["https://evil.example/watch?v=kTYtDSWtfbA", null],
  ["https://drive.google.com/file/d/kTYtDSWtfbA", null],
  ["https://www.youtube.com/@BBCArabic", null],
])("reads the video in %s", (link, id) => {
  expect(youtubeIdOf(link)).toBe(id);
});

test("nothing is loaded from the YouTube player until someone presses play", () => {
  const { container } = show(<VideoCard video={VIDEO} />);
  expect(container.querySelector("iframe")).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Play: CPR" }));
  expect(container.querySelector("iframe")?.src).toContain("https://www.youtube-nocookie.com/embed/kTYtDSWtfbA");
});

test("a centre shows only the ways it can be reached", () => {
  show(<PartnerCard partner={PARTNER} />);
  expect(screen.getAllByRole("link").map((link) => link.getAttribute("href"))).toEqual(["https://wa.me/201012345678"]);
});

test("the editor can only save complete items", () => {
  expect(isContentComplete({ videos: [VIDEO], partners: [PARTNER] })).toBe(true);
  expect(isContentComplete({ videos: [{ ...VIDEO, youtubeId: "" }], partners: [] })).toBe(false);
  expect(isContentComplete({ videos: [], partners: [{ ...PARTNER, whatsapp: null }] })).toBe(false);
  expect(isContentComplete({ videos: [], partners: [{ ...PARTNER, offer: { en: "15% off", ar: "" } }] })).toBe(false);
});

test("an offer left blank is no offer", () => {
  const [partner] = normalizeContent({ videos: [], partners: [{ ...PARTNER, offer: both(" "), offerEndsOn: "2027-02-01" }] }).partners;
  expect([partner.offer, partner.offerEndsOn]).toEqual([null, null]);
});
