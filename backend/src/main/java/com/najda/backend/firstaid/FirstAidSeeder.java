package com.najda.backend.firstaid;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Fills the section with {@code content/first-aid.json} on the first start. What an admin saved is never touched. */
@Component
public class FirstAidSeeder implements ApplicationRunner {

    private final FirstAidService firstAidService;
    private final ObjectMapper objectMapper;

    public FirstAidSeeder(FirstAidService firstAidService, ObjectMapper objectMapper) {
        this.firstAidService = firstAidService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        try (InputStream in = new ClassPathResource("content/first-aid.json").getInputStream()) {
            firstAidService.seedIfMissing(objectMapper.readValue(in, FirstAidContent.class));
        }
    }
}
