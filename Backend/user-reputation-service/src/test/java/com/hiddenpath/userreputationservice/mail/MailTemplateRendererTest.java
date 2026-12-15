package com.hiddenpath.userreputationservice.mail;

import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MailTemplateRendererTest {

    MailTemplateRenderer renderer = new MailTemplateRenderer(engine(),
            new MailProperties(true, null, "http://localhost:4200"));

    static SpringTemplateEngine engine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    static MailRequest request(MailTemplate t, Map<String, Object> params) {
        return new MailRequest(UUID.randomUUID(), Instant.now(), "test", t.id(), "sara@h.p", "Sara", "fr", params);
    }

    @Test
    void welcome() {
        RenderedMail m = renderer.render(MailTemplate.WELCOME, request(MailTemplate.WELCOME, Map.of()));

        assertThat(m.subject()).isEqualTo("Bienvenue sur HiddenPath");
        assertThat(m.html()).contains("Bonjour <strong>Sara</strong>", "devenir guide",
                "href=\"http://localhost:4200/app\"", "HiddenPath");
    }

    @Test
    void guideApplicationReceived_mentionsCity() {
        RenderedMail m = renderer.render(MailTemplate.GUIDE_APPLICATION_RECEIVED,
                request(MailTemplate.GUIDE_APPLICATION_RECEIVED, Map.of("city", "Tunis")));

        assertThat(m.subject()).contains("candidature de guide");
        assertThat(m.html()).contains("<strong>Tunis</strong>", "Devenir guide");
    }

    @Test
    void guideApplicationApproved_withEscapedAdminNote() {
        RenderedMail m = renderer.render(MailTemplate.GUIDE_APPLICATION_DECIDED,
                request(MailTemplate.GUIDE_APPLICATION_DECIDED, Map.of("approved", true, "adminNote", "Bravo <b>!</b>")));

        assertThat(m.subject()).isEqualTo("Félicitations, vous êtes maintenant guide HiddenPath");
        assertThat(m.html()).contains("acceptée", "Bravo &lt;b&gt;!&lt;/b&gt;").doesNotContain("n'a pas été retenue");
    }

    @Test
    void guideApplicationRejected_withoutNote() {
        RenderedMail m = renderer.render(MailTemplate.GUIDE_APPLICATION_DECIDED,
                request(MailTemplate.GUIDE_APPLICATION_DECIDED, Map.of("approved", false)));

        assertThat(m.subject()).isEqualTo("Votre candidature de guide n'a pas été retenue");
        assertThat(m.html()).contains("n'a pas été retenue").doesNotContain("Message de l'équipe");
    }

    @Test
    void autoSuspension_explainsReports() {
        RenderedMail m = renderer.render(MailTemplate.ACCOUNT_STATUS_CHANGED,
                request(MailTemplate.ACCOUNT_STATUS_CHANGED, Map.of("previousStatus", "ACTIVE",
                        "newStatus", "SUSPENDED", "trigger", "AUTO_REPORT_THRESHOLD",
                        "confirmedReports", 3, "windowDays", 90)));

        assertThat(m.subject()).isEqualTo("Votre compte HiddenPath a été suspendu");
        assertThat(m.html()).contains("suspendu automatiquement", "<strong>3</strong>", "90");
    }

    @Test
    void adminBan_and_reactivation() {
        RenderedMail ban = renderer.render(MailTemplate.ACCOUNT_STATUS_CHANGED,
                request(MailTemplate.ACCOUNT_STATUS_CHANGED, Map.of("previousStatus", "ACTIVE",
                        "newStatus", "BANNED", "trigger", "ADMIN")));
        assertThat(ban.subject()).isEqualTo("Votre compte HiddenPath a été banni");
        assertThat(ban.html()).contains("<strong>actif</strong>", "<strong>banni</strong>");

        RenderedMail back = renderer.render(MailTemplate.ACCOUNT_STATUS_CHANGED,
                request(MailTemplate.ACCOUNT_STATUS_CHANGED, Map.of("previousStatus", "BANNED",
                        "newStatus", "ACTIVE", "trigger", "ADMIN")));
        assertThat(back.subject()).isEqualTo("Votre compte HiddenPath est de nouveau actif");
        assertThat(back.html()).contains("de nouveau actif");
    }
}
