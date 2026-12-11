package org.teampulse.common;

import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Liefert den aktuellen Mandanten. Im MVP gibt es genau einen konfigurierten Mandanten (ARC-02);
 * die Indirektion erlaubt später die Auflösung aus Token oder Hostname.
 */
@Component
public class TenantContext {

    private final UUID tenantId;

    public TenantContext(TeamPulseProperties properties) {
        this.tenantId = properties.tenantId();
    }

    public UUID tenantId() {
        return tenantId;
    }
}
