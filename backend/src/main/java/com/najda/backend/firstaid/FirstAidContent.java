package com.najda.backend.firstaid;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * The "Learn first aid" section, exactly as stored in {@code content_documents}: awareness videos and the training
 * centres that advertise their courses. NAJDA only shows them; booking, payment and certificates stay with the centre.
 */
public record FirstAidContent(List<Video> videos, List<Partner> partners) {

    /**
     * @param youtubeId the 11-character id in a YouTube link; the video itself stays on YouTube
     * @param language  the language spoken in the video
     * @param source    who published it, shown as the credit
     */
    public record Video(String id, String youtubeId, String language, Map<String, String> title, String source,
                        boolean visible) {
    }

    /**
     * @param logo        a small picture as a {@code data:} address, so it needs no storage and never breaks (null = none)
     * @param offer       what NAJDA users get, e.g. "15% off with code NAJDA15" (null = none)
     * @param offerEndsOn the last day of the offer in Egypt, as yyyy-MM-dd (null = no end)
     */
    public record Partner(String id, Map<String, String> name, String logo, Map<String, String> description,
                          Map<String, String> city, Map<String, String> offer, String offerEndsOn,
                          String website, String phone, String whatsapp, boolean visible) {

        Partner onDay(LocalDate today) {
            boolean ended = offerEndsOn != null && LocalDate.parse(offerEndsOn).isBefore(today);
            return ended
                    ? new Partner(id, name, logo, description, city, null, null, website, phone, whatsapp, visible)
                    : this;
        }
    }

    /** What the public sees on {@code today}: nothing hidden, and no offer that has ended. */
    FirstAidContent publicView(LocalDate today) {
        return new FirstAidContent(
                videos.stream().filter(Video::visible).toList(),
                partners.stream().filter(Partner::visible).map(partner -> partner.onDay(today)).toList());
    }
}
