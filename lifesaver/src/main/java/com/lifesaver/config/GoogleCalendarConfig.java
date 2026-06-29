package com.lifesaver.config;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.calendar.Calendar;
import com.google.api.services.calendar.CalendarScopes;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.util.List;

@Slf4j
@Configuration
public class GoogleCalendarConfig {

    private static final String APPLICATION_NAME = "LifeSaver";
    private static final GsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();

    @Value("${google.calendar.credentials.path}")
    private Resource credentialsResource;

    @Bean
    public Calendar googleCalendarService() throws GeneralSecurityException, IOException {
        try (InputStream in = credentialsResource.getInputStream()) {
            GoogleCredentials credentials = GoogleCredentials
                    .fromStream(in)
                    .createScoped(List.of(CalendarScopes.CALENDAR));

            log.info("Google Calendar service initialized.");

            return new Calendar.Builder(
                    GoogleNetHttpTransport.newTrustedTransport(),
                    JSON_FACTORY,
                    new HttpCredentialsAdapter(credentials))
                    .setApplicationName(APPLICATION_NAME)
                    .build();
        } catch (IOException | GeneralSecurityException e) {
            log.error("Failed to initialize Google Calendar service: {}", e.getMessage());
            throw e;
        }
    }
}
