package com.gennadiysinigur.foodapi.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A public answer that the API is up. The frontend calls it when the site opens,
 * so that a sleeping instance starts before the first real request.
 * It touches neither Auth0 nor the database.
 */
@RestController
public class HealthController {
    @GetMapping("/api/health")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void health() {
    }
}
