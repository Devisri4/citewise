package com.devisri.citewise.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tiny endpoint so the frontend can show it is connected to the backend. */
@RestController
public class InfoController {

    @GetMapping("/api/info")
    public Map<String, String> info() {
        return Map.of("name", "CiteWise", "status", "ok");
    }
}
