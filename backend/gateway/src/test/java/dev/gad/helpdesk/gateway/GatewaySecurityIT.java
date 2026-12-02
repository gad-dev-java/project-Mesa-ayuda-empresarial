package dev.gad.helpdesk.gateway;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.server.reactive.context.ReactiveWebServerApplicationContext;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.util.List;
import java.util.Map;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewaySecurityIT {
    private static final String CATEGORY_ID = "00000000-0000-0000-0000-000000000001";

    private static final DisposableServer DOWNSTREAM =
            HttpServer.create()
                    .host("127.0.0.1")
                    .port(0)
                    .route(routes ->
                            routes.get(
                                            "/api/v1/session",
                                            (request, response) -> {
                                                if (!"Bearer employee"
                                                        .equals(
                                                                request.requestHeaders()
                                                                        .get(
                                                                                HttpHeaders
                                                                                        .AUTHORIZATION))) {
                                                    return response.status(401).send();
                                                }
                                                return response.header(
                                                                HttpHeaders.CONTENT_TYPE,
                                                                "application/json")
                                                        .sendString(
                                                                Mono.just(
                                                                        "{\"userId\":\"user-1\",\"roles\":[\"EMPLEADO\"]}"));
                                            })
                                    .get(
                                            "/api/v1/categories",
                                            (request, response) ->
                                                    response.header(
                                                                    HttpHeaders.CONTENT_TYPE,
                                                                    "application/json")
                                                            .sendString(Mono.just("[]")))
                                    .post(
                                            "/api/v1/categories",
                                            (request, response) ->
                                                    response.status(201)
                                                            .header(
                                                                    HttpHeaders.CONTENT_TYPE,
                                                                    "application/json")
                                                            .sendString(
                                                                    Mono.just(
                                                                            "{\"id\":\""
                                                                                    + CATEGORY_ID
                                                                                    + "\",\"name\":\"Hardware\",\"active\":true}")))
                                    .post(
                                            "/api/v1/tickets",
                                            (request, response) -> {
                                                if (!"sample-key-123"
                                                        .equals(
                                                                request.requestHeaders()
                                                                        .get("Idempotency-Key"))) {
                                                    return response.status(400).send();
                                                }
                                                return response.status(201)
                                                        .header(
                                                                HttpHeaders.CONTENT_TYPE,
                                                                "application/json")
                                                        .sendString(
                                                                Mono.just("{\"status\":\"NEW\"}"));
                                            })
                                    .get(
                                            "/api/v1/tickets",
                                            (request, response) ->
                                                    response.header(HttpHeaders.CONTENT_TYPE, "application/json")
                                                            .sendString(Mono.just("{\"items\":[],\"total\":0}")))
                                    .get(
                                            "/api/v1/tickets/" + CATEGORY_ID,
                                            (request, response) ->
                                                    response.header(HttpHeaders.CONTENT_TYPE, "application/json")
                                                            .sendString(Mono.just("{\"id\":\"" + CATEGORY_ID + "\"}")))
                                    .get(
                                            "/api/v1/metrics/overview",
                                            (request, response) ->
                                                    response.header(HttpHeaders.CONTENT_TYPE, "application/json")
                                                            .sendString(Mono.just("{\"total\":0}")))
                                    .route(
                                            request ->
                                                    request.method().name().equals("PATCH")
                                                            && request.uri()
                                                                    .equals(
                                                                            "/api/v1/categories/"
                                                                                    + CATEGORY_ID),
                                            (request, response) ->
                                                    response.header(
                                                                    HttpHeaders.CONTENT_TYPE,
                                                                    "application/json")
                                                            .sendString(
                                                                    Mono.just(
                                                                            "{\"id\":\""
                                                                                    + CATEGORY_ID
                                                                                    + "\",\"name\":\"Hardware\",\"active\":false}"))))
                    .bindNow();

    @DynamicPropertySource
    static void downstream(DynamicPropertyRegistry registry) {
        registry.add("TICKET_SERVICE_URI", () -> "http://127.0.0.1:" + DOWNSTREAM.port());
    }

    @AfterAll
    static void stopDownstream() {
        DOWNSTREAM.disposeNow();
    }

    @Autowired ApplicationContext context;

    @Autowired WebTestClient client;

    @MockitoBean ReactiveJwtDecoder decoder;

    @BeforeEach
    void decodeTestTokens() {
        when(decoder.decode(anyString()))
                .thenAnswer(invocation -> {
                    String token = invocation.getArgument(0);
                    if (!List.of("employee", "no-role").contains(token)) {
                        return Mono.error(new BadJwtException("Invalid token"));
                    }
                    List<String> roles = token.equals("employee") ? List.of("EMPLEADO") : List.of();
                    Jwt jwt =
                            Jwt.withTokenValue(token)
                                    .header("alg", "RS256")
                                    .subject("user-1")
                                    .claim("realm_access", Map.of("roles", roles))
                                    .build();
                    return Mono.just(jwt);
                });
    }

    @Test
    void startsOnReactiveServer() {
        assertInstanceOf(ReactiveWebServerApplicationContext.class, context);
        client.get().uri("/internal/health").exchange().expectStatus().isOk();
    }

    @Test
    void rejectsMissingAndInvalidTokens() {
        client.get()
                .uri("/api/v1/session")
                .exchange()
                .expectStatus()
                .isUnauthorized()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("UNAUTHORIZED");
        client.get()
                .uri("/api/v1/session")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid")
                .exchange()
                .expectStatus()
                .isUnauthorized();
    }

    @Test
    void rejectsTokenWithoutApplicationRole() {
        client.get()
                .uri("/api/v1/session")
                .header(HttpHeaders.AUTHORIZATION, "Bearer no-role")
                .exchange()
                .expectStatus()
                .isForbidden()
                .expectBody()
                .jsonPath("$.code")
                .isEqualTo("FORBIDDEN");
    }

    @Test
    void forwardsAuthorizedRequestAndBearerToken() {
        client.get()
                .uri("/api/v1/session")
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.roles[0]")
                .isEqualTo("EMPLEADO");
    }

    @Test
    void allowsBrowserPreflight() {
        client.options()
                .uri("/api/v1/session")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization")
                .exchange()
                .expectStatus()
                .isOk()
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200");
    }

    @Test
    void routesCategoryReadsAndWrites() {
        client.get()
                .uri("/api/v1/categories")
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .exchange()
                .expectStatus()
                .isOk();
        client.post()
                .uri("/api/v1/categories")
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .bodyValue("{\"name\":\"Hardware\"}")
                .exchange()
                .expectStatus()
                .isCreated();
        client.patch()
                .uri("/api/v1/categories/" + CATEGORY_ID)
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .bodyValue("{\"active\":false}")
                .exchange()
                .expectStatus()
                .isOk()
                .expectBody()
                .jsonPath("$.active")
                .isEqualTo(false);
    }

    @Test
    void allowsCategoryWritePreflight() {
        client.options()
                .uri("/api/v1/categories")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type")
                .exchange()
                .expectStatus()
                .isOk()
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200");
    }

    @Test
    void routesTicketCreationAndAllowsIdempotencyHeader() {
        client.options()
                .uri("/api/v1/tickets")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(
                        HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                        "authorization, content-type, idempotency-key")
                .exchange()
                .expectStatus()
                .isOk()
                .expectHeader()
                .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200");
        client.post()
                .uri("/api/v1/tickets")
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .header("Idempotency-Key", "sample-key-123")
                .bodyValue("{}")
                .exchange()
                .expectStatus()
                .isCreated()
                .expectBody()
                .jsonPath("$.status")
                .isEqualTo("NEW");
    }

    @Test
    void routesTicketListAndDetail() {
        client.get()
                .uri("/api/v1/tickets?page=0&size=20")
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(0);
        client.get()
                .uri("/api/v1/tickets/" + CATEGORY_ID)
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(CATEGORY_ID);
    }

    @Test
    void routesMetricsOverview() {
        client.get()
                .uri("/api/v1/metrics/overview?from=2026-01-01&to=2026-01-31")
                .header(HttpHeaders.AUTHORIZATION, "Bearer employee")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.total").isEqualTo(0);
    }
}
