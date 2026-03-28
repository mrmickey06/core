package com.pulsegrid.service;

import java.util.List;
import java.util.Map;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AiIntegrationService {

    // Pointing to your FastAPI server
    private final String PYTHON_AI_URL = "http://localhost:8001/api/ai/extract-prescription";

    @SuppressWarnings({"rawtypes", "unchecked"}) // Clears the IDE warnings for Map and List casts!
    public List<String> extractMedicinesFromImage(MultipartFile file) throws Exception {
        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        // Convert MultipartFile to a format RestTemplate can send
        ByteArrayResource fileAsResource = new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return file.getOriginalFilename();
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", fileAsResource);

        HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);

        // Send POST request to Python
        ResponseEntity<Map> response = restTemplate.postForEntity(PYTHON_AI_URL, requestEntity, Map.class);

        if (response.getBody() != null && "success".equals(response.getBody().get("status"))) {
            return (List<String>) response.getBody().get("detected_medicines");
        }
        
        throw new RuntimeException("AI Engine failed to process the image");
    }
}