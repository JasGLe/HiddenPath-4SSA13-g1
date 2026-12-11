package com.hiddenpath.userreputationservice.mail;

import java.util.Arrays;
import java.util.Optional;

/**
 * The emails user-reputation sends. Each one has a Thymeleaf template
 * (templates/mail/&lt;id&gt;.html) and a routing key on the hiddenpath.mail exchange.
 */
public enum MailTemplate {

    WELCOME("welcome"),
    GUIDE_APPLICATION_RECEIVED("guide-application-received"),
    GUIDE_APPLICATION_DECIDED("guide-application-decided"),
    ACCOUNT_STATUS_CHANGED("account-status-changed");

    private final String id;

    MailTemplate(String id) {
        this.id = id;
    }

    /** Name used in MailRequest.template and as the template file name. */
    public String id() {
        return id;
    }

    public String routingKey() {
        return "mail.reputation." + id;
    }

    public static Optional<MailTemplate> fromId(String id) {
        return Arrays.stream(values()).filter(t -> t.id.equals(id)).findFirst();
    }
}
