package io.github.fonaziero.presettle.ingestion;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.fonaziero.presettle.TestcontainersConfiguration;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ScreeningApiIntegrationTest {

    private static final String KEY = "pst_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void apiKeys(DynamicPropertyRegistry registry) throws Exception {
        String hash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(KEY.getBytes(StandardCharsets.UTF_8)));
        registry.add("presettle.screening-api.keys[0].client-id", () -> "test-client");
        registry.add("presettle.screening-api.keys[0].sha256", () -> hash);
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void screensAValidMessage() throws Exception {
        String endToEndId = "E2E" + UUID.randomUUID().toString().replace("-", ""); // Max35Text

        HttpResponse<String> response = post(validMessage().replace("E2E-20260929-0001", endToEndId), KEY);

        assertScreened(response);
        String clientId = jdbc.sql("select client_id from screenings where end_to_end_id = :id")
                .param("id", endToEndId).query(String.class).single();
        assertEquals("test-client", clientId);
    }

    @Test
    void refusesACallWithoutAKey() throws Exception {
        HttpResponse<String> response = post(validMessage(), null);

        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("X-API-Key"));
    }

    @Test
    void refusesAnUnknownKey() throws Exception {
        assertEquals(401, post(validMessage(), KEY + "x").statusCode());
    }

    @Test
    void explainsAnInvalidMessage() throws Exception {
        HttpResponse<String> response = post(validMessage().replace("<NbOfTxs>1</NbOfTxs>", "<NbOfTxs>2</NbOfTxs>"), KEY);

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains("one credit transfer per message"), response.body());
    }

    @Test
    void refusesAnOversizedMessage() throws Exception {
        String huge = "<a>" + "x".repeat(ScreeningController.MAX_MESSAGE_BYTES) + "</a>";

        assertEquals(413, post(huge, KEY).statusCode());
    }

    @Test
    void publishesBothScreeningExamplesAndAcceptsTheirXml() throws Exception {
        var xml = JsonMapper.shared().readTree(get("/v3/api-docs"))
                .at("/paths/~1v1~1screenings/post/requestBody/content/application~1xml");
        assertEquals(2, xml.at("/schema/oneOf").size());
        assertFalse(xml.path("schema").has("type"), "A single XML root prevents Swagger UI rendering both examples");
        var examples = xml.path("examples");
        // Swagger UI selects the first example by default.
        assertEquals(List.of("pacs.008", "pacs.008 with AppHdr"), List.copyOf(examples.propertyNames()));
        assertTrue(examples.findValues("externalValue").isEmpty());

        String bare = examples.at("/pacs.008/value").asString();
        String enveloped = examples.at("/pacs.008 with AppHdr/value").asString();
        assertEquals(get("/samples/pacs008.xml"), bare);
        assertEquals(get("/samples/pacs008-enveloped.xml"), enveloped);
        assertFalse(bare.contains("<AppHdr"));
        assertTrue(enveloped.contains("<AppHdr"));
        assertScreened(post(bare, KEY));
        assertScreened(post(enveloped, KEY));
    }

    private static void assertScreened(HttpResponse<String> response) {
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().matches("(?s).*\"decision\":\"(ALLOW|REVIEW|BLOCK)\".*"), response.body());
    }

    private String get(String path) throws Exception {
        var response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), path);
        return response.body();
    }

    private HttpResponse<String> post(String xml, String key) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/screenings"))
                .header("Content-Type", "application/xml")
                .POST(HttpRequest.BodyPublishers.ofString(xml));
        if (key != null) {
            request.header("X-API-Key", key);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String validMessage() throws IOException {
        try (InputStream xml = getClass().getResourceAsStream("/pacs008/valid.xml")) {
            return new String(xml.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
