package com.hiddenpath.userreputationservice.keycloak;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** setUserEnabled against a small local HTTP server that plays Keycloak's admin API. */
class KeycloakAdminClientTest {

    HttpServer server;
    List<String> puts = new CopyOnWriteArrayList<>();
    int userStatus = 200;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean token = exchange.getRequestURI().getPath().endsWith("/token");
            int status = token ? 200 : userStatus;
            String json = token ? "{\"access_token\":\"t\"}"
                    : "{\"id\":\"kc-1\",\"email\":\"a@b.c\",\"firstName\":\"A\",\"enabled\":true}";
            if ("PUT".equals(exchange.getRequestMethod())) {
                puts.add(exchange.getRequestURI().getPath() + " " + body);
                exchange.sendResponseHeaders(204, -1);
            } else {
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private KeycloakAdminClient client(String secret) {
        return new KeycloakAdminClient("http://127.0.0.1:" + server.getAddress().getPort(), "hiddenpath", "c", secret);
    }

    @Test
    void disable_keepsTheRestOfTheProfile() {
        client("s").setUserEnabled("kc-1", false);

        assertThat(puts).singleElement().satisfies(put -> assertThat(put)
                .startsWith("/admin/realms/hiddenpath/users/kc-1 ")
                .contains("\"enabled\":false", "\"email\":\"a@b.c\"", "\"firstName\":\"A\""));
    }

    @Test
    void accountDeletedFromKeycloak_isSkipped() {
        userStatus = 404;

        assertThatCode(() -> client("s").setUserEnabled("kc-1", false)).doesNotThrowAnyException();
        assertThat(puts).isEmpty();
    }

    @Test
    void keycloakErrorOrMissingSecret_throws() {
        userStatus = 500;
        assertThatThrownBy(() -> client("s").setUserEnabled("kc-1", false)).isInstanceOf(KeycloakAdminException.class);
        assertThatThrownBy(() -> client("").setUserEnabled("kc-1", false)).isInstanceOf(KeycloakAdminException.class);
        assertThat(puts).isEmpty();
    }
}
