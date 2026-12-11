package org.teampulse.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Öffentliche, nicht schützenswerte Angaben (z. B. Version für die Anmeldeseite). */
@RestController
public class PublicController {

    private final String version;

    public PublicController(@Value("${teampulse.version:dev}") String version) {
        this.version = version;
    }

    public record Info(String product, String version, String dataNotice) {
    }

    @PublicEndpoint
    @GetMapping("/api/public/info")
    public Info info() {
        return new Info("TeamPulse", version,
                "Entwicklungs- und Teststand – ausschliesslich synthetische Daten.");
    }
}
