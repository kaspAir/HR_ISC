package org.teampulse.iam;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.teampulse.common.TeamPulseProperties;
import org.teampulse.common.TeamPulseProperties.BindingMode;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** E-28 / US-314: Die Anwendung verweigert den Start bei unzulässiger Bindungskonfiguration (fail closed). */
class BindingPolicyTest {

    static TeamPulseProperties props(String env, BindingMode mode, TeamPulseProperties.Bootstrap b, String seed) {
        return new TeamPulseProperties(UUID.randomUUID(), env,
                new TeamPulseProperties.Security("http://idp/realms/x", "http://idp/jwks", "aud", null, mode, null, null),
                b, new TeamPulseProperties.DevSeed(seed));
    }

    @Test
    void standardIstSubject() {
        assertThat(props("production", null, null, null).security().bindingModeOrDefault()).isEqualTo(BindingMode.SUBJECT);
        assertThat(BindingPolicy.validate(props(null, null, null, null))).isEmpty();
    }

    @Test
    void usernameDevNurInEntwicklung() {
        assertThat(BindingPolicy.validate(props("production", BindingMode.USERNAME_DEV, null, null))).hasSize(1);
        assertThat(BindingPolicy.validate(props(null, BindingMode.USERNAME_DEV, null, null))).hasSize(1);
        assertThat(BindingPolicy.validate(props("development", BindingMode.USERNAME_DEV, null, null))).isEmpty();
    }

    @Test
    void synthetischeDatenNurInEntwicklung() {
        assertThat(BindingPolicy.validate(props("production", BindingMode.SUBJECT, null, "/x.json"))).hasSize(1);
    }

    @Test
    void bootstrapMussImModusBindbarSein() {
        var ohne = new TeamPulseProperties.Bootstrap("admin", "A", null, null, null);
        assertThat(BindingPolicy.validate(props("production", BindingMode.SUBJECT, ohne, null))).hasSize(1);
        assertThat(BindingPolicy.validate(props("production", BindingMode.VERIFIED_EMAIL, ohne, null))).hasSize(1);
        var mitSub = new TeamPulseProperties.Bootstrap("admin", "A", "http://idp/realms/x", "abc", null);
        assertThat(BindingPolicy.validate(props("production", BindingMode.SUBJECT, mitSub, null))).isEmpty();
        var mitMail = new TeamPulseProperties.Bootstrap("admin", "A", null, null, "admin@teampulse.invalid");
        assertThat(BindingPolicy.validate(props("production", BindingMode.VERIFIED_EMAIL, mitMail, null))).isEmpty();
    }

    @Test
    void vertrauenswuerdigeAussteller() {
        var p = new TeamPulseProperties(UUID.randomUUID(), "production",
                new TeamPulseProperties.Security("http://idp/realms/x", "j", "a", null, BindingMode.VERIFIED_EMAIL,
                        List.of("http://idp/realms/x", "http://zentral/realms/y"), null), null, null);
        var policy = new BindingPolicy(p);
        assertThat(policy.isTrustedIssuer("http://zentral/realms/y")).isTrue();
        assertThat(policy.isTrustedIssuer("http://fremd/realms/z")).isFalse();
    }

    @Configuration
    @EnableConfigurationProperties(TeamPulseProperties.class)
    @Import(BindingPolicy.class)
    static class Cfg {
    }

    @Test
    void anwendungskontextStartetNichtBeiUnzulaessigerKonfiguration() {
        new ApplicationContextRunner().withUserConfiguration(Cfg.class)
                .withPropertyValues("teampulse.environment=production", "teampulse.security.binding-mode=USERNAME_DEV",
                        "teampulse.security.issuer=http://idp/realms/x")
                .run(ctx -> assertThat(ctx).hasFailed());
        new ApplicationContextRunner().withUserConfiguration(Cfg.class)
                .withPropertyValues("teampulse.environment=development", "teampulse.security.binding-mode=USERNAME_DEV",
                        "teampulse.security.issuer=http://idp/realms/x")
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }
}
