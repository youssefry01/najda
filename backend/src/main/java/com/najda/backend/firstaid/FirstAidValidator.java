package com.najda.backend.firstaid;

import com.najda.backend.content.LocalizedTextValidator;
import com.najda.backend.firstaid.FirstAidContent.Partner;
import com.najda.backend.firstaid.FirstAidContent.Video;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Returns a trimmed copy of the section, or refuses it with every problem found. */
@Component
public class FirstAidValidator {

    private static final Pattern ID = Pattern.compile("[a-z0-9-]{1,64}");
    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern LOGO = Pattern.compile("data:image/(webp|png|jpeg);base64,[A-Za-z0-9+/]+={0,2}");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ]{2,19}");
    private static final Pattern WHATSAPP = Pattern.compile("\\+?[0-9]{8,15}");
    private static final int MAX_ITEMS = 30;
    private static final int MAX_LOGO = 60_000;
    private static final int MAX_NAME = 120;
    private static final int MAX_TEXT = 400;
    private static final int MAX_URL = 300;

    public FirstAidContent validate(FirstAidContent content) {
        List<String> problems = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        List<Video> videos = list(content.videos(), "videos", problems).stream()
                .map(video -> video(video, ids, problems)).toList();
        List<Partner> partners = list(content.partners(), "partners", problems).stream()
                .map(partner -> partner(partner, ids, problems)).toList();
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" • ", problems));
        }
        return new FirstAidContent(videos, partners);
    }

    private <T> List<T> list(List<T> items, String name, List<String> problems) {
        if (items == null || items.size() > MAX_ITEMS || items.stream().anyMatch(item -> item == null)) {
            problems.add("Send between 0 and " + MAX_ITEMS + " " + name + ".");
            return List.of();
        }
        return items;
    }

    private Video video(Video video, Set<String> ids, List<String> problems) {
        String where = "Video " + video.id();
        id(video.id(), where, ids, problems);
        matches(video.youtubeId(), YOUTUBE_ID, where + ": use a YouTube link.", problems);
        if (!LocalizedTextValidator.LANGUAGES.contains(video.language())) {
            problems.add(where + ": choose the language spoken in it.");
        }
        String source = trim(video.source());
        if (source == null || source.length() > MAX_NAME) {
            problems.add(where + ": say who published it (at most " + MAX_NAME + " characters).");
        }
        return new Video(video.id(), video.youtubeId(), video.language(),
                text(video.title(), where + " title", MAX_NAME, true, problems), source, video.visible());
    }

    private Partner partner(Partner partner, Set<String> ids, List<String> problems) {
        String where = "Partner " + partner.id();
        id(partner.id(), where, ids, problems);
        String logo = trim(partner.logo());
        if (logo != null && (logo.length() > MAX_LOGO || !LOGO.matcher(logo).matches())) {
            problems.add(where + ": the logo must be a small WebP, PNG or JPEG picture.");
        }
        String website = trim(partner.website());
        if (website != null && !isSecureAddress(website)) {
            problems.add(where + ": the website must start with https://");
        }
        String phone = trim(partner.phone());
        if (phone != null) {
            matches(phone, PHONE, where + ": the phone number may only have digits and spaces.", problems);
        }
        String whatsapp = trim(partner.whatsapp());
        if (whatsapp != null) {
            matches(whatsapp, WHATSAPP, where + ": write the WhatsApp number with its country code, like +201012345678.", problems);
        }
        if (website == null && phone == null && whatsapp == null) {
            problems.add(where + ": add a website, a phone number or a WhatsApp number.");
        }
        Map<String, String> offer = text(partner.offer(), where + " offer", MAX_NAME, false, problems);
        return new Partner(partner.id(), text(partner.name(), where + " name", MAX_NAME, true, problems), logo,
                text(partner.description(), where + " description", MAX_TEXT, true, problems),
                text(partner.city(), where + " city", MAX_NAME, true, problems),
                offer, offer == null ? null : day(partner.offerEndsOn(), where, problems), website, phone, whatsapp, partner.visible());
    }

    private void id(String id, String where, Set<String> ids, List<String> problems) {
        if (id == null || !ID.matcher(id).matches() || !ids.add(id)) {
            problems.add(where + ": the id is missing, not valid or used twice.");
        }
    }

    private void matches(String value, Pattern pattern, String problem, List<String> problems) {
        if (value == null || !pattern.matcher(value).matches()) {
            problems.add(problem);
        }
    }

    private String day(String raw, String where, List<String> problems) {
        String day = trim(raw);
        if (day == null) {
            return null;
        }
        try {
            return LocalDate.parse(day).toString();
        } catch (DateTimeParseException e) {
            problems.add(where + ": the last day of the offer is not a date.");
            return null;
        }
    }

    private boolean isSecureAddress(String address) {
        try {
            URI uri = URI.create(address);
            return address.length() <= MAX_URL && "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private Map<String, String> text(Map<String, String> raw, String where, int max, boolean required,
                                     List<String> problems) {
        return LocalizedTextValidator.validate(raw, where, max, required, problems);
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
