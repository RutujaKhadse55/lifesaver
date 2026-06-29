package com.lifesaver.controller;

import com.google.firebase.auth.FirebaseToken;
import com.lifesaver.service.GoogleCalendarService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/calendar")
public class GoogleCalendarController {

    @Autowired
    private GoogleCalendarService googleCalendarService;

    /**
     * Exposes endpoint to generate Google Calendar OAuth2 authorization URL.
     */
    @GetMapping("/auth-url")
    public ResponseEntity<Map<String, String>> getAuthUrl(@RequestParam String redirectUri) {
        log.info("REST request to get Google Calendar auth URL with redirect: {}", redirectUri);
        
        String userId = getAuthenticatedUserId();
        String authUrl = googleCalendarService.getAuthorizationUrl(userId, redirectUri);
        return ResponseEntity.ok(Map.of("authUrl", authUrl));
    }

    /**
     * Callback endpoint to exchange OAuth2 authorization code for tokens.
     */
    @PostMapping("/callback")
    public ResponseEntity<Map<String, String>> handleCallback(@RequestBody Map<String, String> payload) {
        String code = payload.get("code");
        String redirectUri = payload.get("redirectUri");
        log.info("REST request to handle Google Calendar OAuth callback");

        if (code == null || redirectUri == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Missing code or redirectUri"));
        }

        String userId = getAuthenticatedUserId();
        try {
            googleCalendarService.handleCallback(userId, code, redirectUri);
            return ResponseEntity.ok(Map.of("status", "success", "message", "Successfully linked Google Calendar."));
        } catch (IOException e) {
            log.error("Failed to handle Google Calendar authorization callback", e);
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to exchange token: " + e.getMessage()));
        }
    }

    private String getAuthenticatedUserId() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof FirebaseToken) {
            FirebaseToken token = (FirebaseToken) principal;
            return token.getUid();
        } else {
            throw new AccessDeniedException("Invalid authentication credentials");
        }
    }
}
