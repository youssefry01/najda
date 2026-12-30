package com.najda.backend.incident.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.najda.backend.incident.dto.AddressMatch;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Finds places in Egypt by name (OpenStreetMap Nominatim), so a dispatcher can type what the caller says. */
@Service
public class AddressSearchService {

    private static final Logger log = LoggerFactory.getLogger(AddressSearchService.class);
    private static final String ENDPOINT = "https://nominatim.openstreetmap.org/search?format=jsonv2&countrycodes=eg&limit=5";

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    /** Empty when nothing matches or the service is unavailable: the dispatcher can always place the pin by hand. */
    public List<AddressMatch> search(String text, String language) {
        try {
            URI uri = URI.create(ENDPOINT
                    + "&accept-language=" + ("ar".equals(language) ? "ar" : "en")
                    + "&q=" + URLEncoder.encode(text, StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "NAJDA-dispatch-simulation")
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("Address search answered HTTP {}", response.statusCode());
                return List.of();
            }
            return parse(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (Exception e) {
            log.warn("Address search failed: {}", e.getMessage());
            return List.of();
        }
    }

    List<AddressMatch> parse(String json) throws Exception {
        List<AddressMatch> matches = new ArrayList<>();
        for (JsonNode place : mapper.readTree(json)) {
            matches.add(new AddressMatch(
                    place.path("display_name").asText(), place.path("lat").asDouble(), place.path("lon").asDouble()));
        }
        return matches;
    }
}
