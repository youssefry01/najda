package com.najda.backend.firstaid;

import com.najda.backend.user.model.User;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** "Learn first aid": awareness videos and partner training centres, shown on the website and in the app. */
@RestController
@RequestMapping("/api/first-aid")
public class FirstAidController {

    private final FirstAidService firstAidService;

    public FirstAidController(FirstAidService firstAidService) {
        this.firstAidService = firstAidService;
    }

    /** Public, like the landing page that shows it. */
    @GetMapping
    public FirstAidDocument get() {
        return firstAidService.getPublic();
    }

    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    @GetMapping("/all")
    public FirstAidDocument getAll() {
        return firstAidService.getAll();
    }

    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    @PutMapping
    public ResponseEntity<?> update(@AuthenticationPrincipal User user, @Valid @RequestBody UpdateFirstAidRequest request) {
        try {
            return ResponseEntity.ok(firstAidService.update(user.getId(), request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
