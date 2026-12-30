package com.najda.backend.incident.controller;

import com.najda.backend.incident.dto.AddressMatch;
import com.najda.backend.incident.dto.IncidentResponse;
import com.najda.backend.incident.dto.NearbyIncidentResponse;
import com.najda.backend.incident.dto.PhoneReportRequest;
import com.najda.backend.incident.service.AddressSearchService;
import com.najda.backend.incident.service.PhoneReportService;
import com.najda.backend.security.ratelimit.InMemoryRateLimiter;
import com.najda.backend.user.model.User;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Emergencies a dispatcher takes over the phone. */
@RestController
@RequestMapping("/api/phone-reports")
@PreAuthorize("hasAnyRole('DISPATCHER','ADMIN','SUPER_ADMIN')")
public class PhoneReportController {

    private static final int MAX_SEARCHES_PER_MINUTE = 30;

    private final PhoneReportService phoneReports;
    private final AddressSearchService addressSearch;
    private final InMemoryRateLimiter rateLimiter;

    public PhoneReportController(PhoneReportService phoneReports, AddressSearchService addressSearch,
                                 InMemoryRateLimiter rateLimiter) {
        this.phoneReports = phoneReports;
        this.addressSearch = addressSearch;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentResponse create(@AuthenticationPrincipal User dispatcher, @Valid @RequestBody PhoneReportRequest request) {
        try {
            return phoneReports.create(dispatcher, request);
        } catch (DataIntegrityViolationException raced) {
            // A double click sent the same report twice at once: answer with the one that was saved.
            return phoneReports.findByRequestId(dispatcher, request.clientRequestId()).orElseThrow(() -> raced);
        }
    }

    @PutMapping("/{incidentId}")
    public IncidentResponse update(@AuthenticationPrincipal User dispatcher, @PathVariable Long incidentId, @Valid @RequestBody PhoneReportRequest request) {
        return phoneReports.update(dispatcher, incidentId, request);
    }

    /** Open incidents close to the pin: maybe someone already reported it. */
    @GetMapping("/nearby")
    public List<NearbyIncidentResponse> nearby(@RequestParam double latitude, @RequestParam double longitude) {
        return phoneReports.nearby(latitude, longitude);
    }

    @GetMapping("/address-search")
    public List<AddressMatch> searchAddress(
            @AuthenticationPrincipal User dispatcher,
            @RequestParam("q") String text,
            @RequestParam(defaultValue = "en") String language) {
        if (text.strip().length() < 3) {
            return List.of();
        }
        rateLimiter.check("address-search:user:" + dispatcher.getId(), MAX_SEARCHES_PER_MINUTE, Duration.ofMinutes(1));
        return addressSearch.search(text.strip(), language);
    }
}
