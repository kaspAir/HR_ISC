package org.teampulse.it;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Absichtlich fehlerhafter Endpunkt ohne Berechtigungsprüfung (nur im Testklassenpfad). */
@RestController
public class UncheckedTestController {
    @GetMapping("/api/test-only/unchecked")
    public Map<String, String> unchecked() {
        return Map.of("geheim", "darf nie ausgeliefert werden");
    }
}
