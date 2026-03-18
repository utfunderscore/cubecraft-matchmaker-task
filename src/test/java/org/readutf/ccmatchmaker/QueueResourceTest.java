package org.readutf.ccmatchmaker;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.readutf.ccmatchmaker.queue.Gamemode;
import org.readutf.ccmatchmaker.queue.QueueService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
class QueueResourceTest {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    @Inject
    QueueService queueService;

    @AfterEach
    public void resetAfter() {
        queueService.reset();
    }

    /**
     * Tests the happy-path flow of adding a player to the queue.
     *
     * <p><b>Scenario:</b>
     * A valid player submits a queue join request via POST /queue.</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The request is accepted (HTTP 200).</li>
     *     <li>The player is persisted in the queue.</li>
     *     <li>A subsequent GET /queue call with the same mode returns the player.</li>
     * </ul>
     *
     * @throws JsonProcessingException if serialization of expected response fails
     */
    @Test
    void joinQueueReturnsOkForValidRequest() throws JsonProcessingException {
        UUID playerId = UUID.randomUUID();
        Map<String, Object> request = Map.of(
                "playerId", playerId.toString(),
                "mode", Gamemode.DUEL.name(),
                "rating", 1200
        );

        String players = objectMapper.writeValueAsString(List.of(playerId));

        given()
                .contentType("application/json")
                .body(request)
                .when().post("/queue")
                .then()
                .statusCode(200);

        given()
                .contentType("application/json")
                .queryParam("mode", Gamemode.DUEL.name())
                .when().get("/queue")
                .then()
                .statusCode(200)
                .body(equalTo(players));
    }

    /**
     * Tests validation of playerId format.
     *
     * <p><b>Scenario:</b>
     * A request is submitted with an invalid UUID string.</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The request is rejected.</li>
     *     <li>HTTP 400 (Bad Request) is returned.</li>
     * </ul>
     */
    @Test
    void joinQueueRejectsInvalidUuid() {
        Map<String, Object> request = Map.of(
                "playerId", "not-a-uuid",
                "mode", "DUAL",
                "rating", 1200
        );

        given()
                .contentType("application/json")
                .body(request)
                .when().post("/queue")
                .then()
                .statusCode(400);
    }

    /**
     * Tests validation of required fields.
     *
     * <p><b>Scenario:</b>
     * A request is submitted without a required "mode" field.</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The request is rejected due to missing required data.</li>
     *     <li>HTTP 400 (Bad Request) is returned.</li>
     * </ul>
     */
    @Test
    void joinQueueRejectsMissingMode() {
        UUID playerId = UUID.randomUUID();
        Map<String, Object> request = Map.of(
                "playerId", playerId.toString(),
                "rating", 1200
        );

        given()
                .contentType("application/json")
                .body(request)
                .when().post("/queue")
                .then()
                .statusCode(400);
    }

    /**
     * Tests validation of rating constraints.
     *
     * <p><b>Scenario:</b>
     * A request is submitted with a rating outside the allowed range (e.g., negative value).</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The request is rejected as invalid input.</li>
     *     <li>HTTP 400 (Bad Request) is returned.</li>
     * </ul>
     */
    @Test
    void joinQueueRejectsOutOfRangeRating() {
        UUID playerId = UUID.randomUUID();
        Map<String, Object> request = Map.of(
                "playerId", playerId.toString(),
                "mode", "DUAL",
                "rating", -5
        );

        given()
                .contentType("application/json")
                .body(request)
                .when().post("/queue")
                .then()
                .statusCode(400);
    }

    /**
     * Tests duplicate queue entry prevention.
     *
     * <p><b>Scenario:</b>
     * The same player attempts to join the queue twice with identical parameters.</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The first request succeeds (HTTP 200).</li>
     *     <li>The second request is rejected as a conflict.</li>
     *     <li>HTTP 409 (Conflict) is returned on the second attempt.</li>
     * </ul>
     */
    @Test
    void joinQueueAlreadyQueued() {
        UUID playerId = UUID.randomUUID();

        Map<String, Object> request = Map.of(
                "playerId", playerId.toString(),
                "mode", Gamemode.DUEL.name(),
                "rating", 10
        );

        given()
                .contentType("application/json")
                .body(request)
                .when().post("/queue")
                .then()
                .statusCode(200);

        given()
                .contentType("application/json")
                .body(request)
                .when().post("/queue")
                .then()
                .statusCode(409);
    }

    /**
     * Tests validation of query parameters for GET /queue.
     *
     * <p><b>Scenario:</b>
     * A request is made with an unsupported or unknown game mode.</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The request is rejected due to invalid query parameter.</li>
     *     <li>HTTP 400 (Bad Request) is returned.</li>
     * </ul>
     */
    @Test
    void getQueueWithInvalidModeReturnsBadRequest() {
        given()
                .queryParam("mode", "unknown")
                .when().get("/queue")
                .then()
                .statusCode(400);
    }

    /**
     * Tests successful retrieval of a queue.
     *
     * <p><b>Scenario:</b>
     * A request is made with a valid game mode.</p>
     *
     * <p><b>Expected behavior:</b>
     * <ul>
     *     <li>The request succeeds (HTTP 200).</li>
     *     <li>The response body is a JSON array.</li>
     *     <li>The array may be empty but must always be present.</li>
     * </ul>
     */
    @Test
    void getQueueWithValidModeReturnsArray() {
        given()
                .queryParam("mode", Gamemode.DUEL.name())
                .when().get("/queue")
                .then()
                .statusCode(200)
                .body("$", hasSize(greaterThanOrEqualTo(0)));
    }

}