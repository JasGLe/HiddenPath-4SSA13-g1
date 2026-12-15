package com.hiddenpath.userreputationservice.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * mail.* settings.
 *
 * @param enabled false = no email is published (teammates without Mailpit)
 * @param from    sender shown in the email
 * @param appUrl  web app link put in the emails
 */
@ConfigurationProperties(prefix = "mail")
public record MailProperties(boolean enabled, String from, String appUrl) {

    public MailProperties {
        if (from == null || from.isBlank()) {
            from = "HiddenPath <no-reply@hiddenpath.local>";
        }
        if (appUrl == null || appUrl.isBlank()) {
            appUrl = "http://localhost:4200";
        }
    }
}
