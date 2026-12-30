package com.hiddenpath.userreputationservice.mail;

import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Locale;
import java.util.Map;

/** Builds the French subject and renders templates/mail/&lt;template&gt;.html with Thymeleaf. */
@Component
public class MailTemplateRenderer {

    private static final Locale FR = Locale.FRENCH;

    private final ITemplateEngine templateEngine;
    private final MailProperties properties;

    public MailTemplateRenderer(ITemplateEngine templateEngine, MailProperties properties) {
        this.templateEngine = templateEngine;
        this.properties = properties;
    }

    public RenderedMail render(MailTemplate template, MailRequest request) {
        Map<String, Object> params = request.params() == null ? Map.of() : request.params();
        String subject = subject(template, params);

        Context ctx = new Context(FR);
        ctx.setVariables(params);
        ctx.setVariable("name", request.recipientName() == null || request.recipientName().isBlank()
                ? "voyageur" : request.recipientName());
        ctx.setVariable("appUrl", properties.appUrl());
        ctx.setVariable("subject", subject);
        ctx.setVariable("newStatusLabel", statusLabel(params.get("newStatus")));
        ctx.setVariable("previousStatusLabel", statusLabel(params.get("previousStatus")));

        String html = templateEngine.process("mail/" + template.id(), ctx);
        return new RenderedMail(subject, html);
    }

    static String subject(MailTemplate template, Map<String, Object> params) {
        return switch (template) {
            case WELCOME -> "Bienvenue sur HiddenPath";
            case GUIDE_APPLICATION_RECEIVED -> "Nous avons bien reçu votre candidature de guide";
            case GUIDE_APPLICATION_DECIDED -> Boolean.TRUE.equals(params.get("approved"))
                    ? "Félicitations, vous êtes maintenant guide HiddenPath"
                    : "Votre candidature de guide n'a pas été retenue";
            case ACCOUNT_STATUS_CHANGED -> switch (String.valueOf(params.get("newStatus"))) {
                case "ACTIVE" -> "Votre compte HiddenPath est de nouveau actif";
                case "BANNED" -> "Votre compte HiddenPath a été banni";
                default -> "Votre compte HiddenPath a été suspendu";
            };
        };
    }

    static String statusLabel(Object status) {
        if (status == null) {
            return null;
        }
        return switch (status.toString()) {
            case "ACTIVE" -> "actif";
            case "SUSPENDED" -> "suspendu";
            case "BANNED" -> "banni";
            default -> status.toString();
        };
    }
}
