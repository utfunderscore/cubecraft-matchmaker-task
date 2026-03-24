package org.readutf.ccmatchmaker.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.readutf.ccmatchmaker.queue.QueueException;
import org.readutf.ccmatchmaker.queue.QueueService;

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
     * Creates a new queue with valid parameters
     */
    @Test
    void createQueue() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "test-duel",
                        "targetTeamSize", 1,
                        "numberOfTeams", 2
                ))
                .when()
                .put("/")
                .then()
                .statusCode(200)
                .body("entries", notNullValue())
                .body("entries", hasSize(0));
    }

    // PUT / - Rejects request when name is missing
    @Test
    void createQueueWithMissingParams() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "targetTeamSize", 1,
                        "numberOfTeams", 2
                ))
                .when()
                .put("/")
                .then()
                .statusCode(400);


        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "invalid",
                        "targetTeamSize", 0,
                        "numberOfTeams", 1
                ))
                .when()
                .put("/")
                .then()
                .statusCode(400);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "",
                        "targetTeamSize", 1,
                        "numberOfTeams", 2
                ))
                .when()
                .put("/")
                .then()
                .statusCode(400);

    }

    /**
     * Successfully joining a queue
     */
    @Test
    void joinQueue() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        UUID playerId = UUID.randomUUID();

        String response = given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "duel",
                        "players", Map.of(playerId.toString(), 1500)
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(200)
                .extract()
                .asString();

        String uuidStr = response.replace("\"", "");
        UUID.fromString(uuidStr);  // Will throw if invalid
    }

    @Test
    void duplicateJoin() throws QueueException {
        String queueName = UUID.randomUUID().toString();

        UUID playerId = UUID.randomUUID();

        queueService.createQueue(queueName, 2, 1);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", queueName,
                        "players", Map.of(playerId.toString(), 1500)
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(200);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", queueName,
                        "players", Map.of(playerId.toString(), 1500)
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(409);

    }

    /**
     * Reject join when queue name not provided
     */
    @Test
    void joinQueueWithBlankName() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "",
                        "players", Map.of(UUID.randomUUID().toString(), 1500)
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(400);
    }

    /**
     * Rejects when no players are in a party
     */
    @Test
    void joinQueueWithNoPlayers() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "duel",
                        "players", Map.of()
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(400);
    }

    /**
     * Successful join with multiple players
     *
     * @throws QueueException
     */
    @Test
    void joinQueueWithMultiplePlayers() throws QueueException {
        queueService.createQueue("squad", 2, 4);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "squad",
                        "players", Map.of(
                                UUID.randomUUID(), 1400,
                                UUID.randomUUID(), 1600,
                                UUID.randomUUID(), 1600,
                                UUID.randomUUID(), 1600
                        )
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(200);
    }

    @Test
    void joinInvalidSize() throws QueueException {
        queueService.createQueue("joinInvalidSize", 2, 3);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "joinInvalidSize",
                        "players", Map.of(
                                UUID.randomUUID(), 1400,
                                UUID.randomUUID(), 1600,
                                UUID.randomUUID(), 1600,
                                UUID.randomUUID(), 1600
                        )
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(400);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "joinInvalidSize",
                        "players", Map.of(
                                UUID.randomUUID(), 1400,
                                UUID.randomUUID(), 1600
                        )
                ))
                .when()
                .post("/queue")
                .then()
                .statusCode(400);

    }

    /**
     * Leave queue successfully
     *
     * @throws QueueException
     */
    @Test
    void leaveQueue() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        UUID teamId = UUID.randomUUID();
        queueService.addToQueue("duel", teamId, Map.of(UUID.randomUUID(), 1500));

        given()
                .when()
                .delete("/queue/" + teamId)
                .then()
                .statusCode(200);
    }

    /**
     * Doesnt fail on removing nonexistent player
     */
    @Test
    void leaveQueueTwice() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        UUID teamId = UUID.randomUUID();

        given()
                .when()
                .delete("/queue/" + teamId)
                .then()
                .statusCode(200);

        given()
                .when()
                .delete("/queue/" + teamId)
                .then()
                .statusCode(200);
    }

    /**
     * Returns error when UUID format is invalid
     */
    @Test
    void leaveQueueWithInvalidUuid() {
        given()
                .when()
                .delete("/queue/not-a-uuid")
                .then()
                .statusCode(400);
    }


    /**
     * Returns all queues when no filter is provided
     */
    @Test
    void getAllQueues() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        queueService.createQueue("squad", 2, 4);

        given()
                .when()
                .get("/queue")
                .then()
                .statusCode(200)
                .body("size()", equalTo(2));
    }

    /**
     * Filter queues by name and return single one
     */
    @Test
    void getQueueByName() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        queueService.createQueue("squad", 2, 4);

        given()
                .queryParam("queue", "duel")
                .when()
                .get("/queue")
                .then()
                .statusCode(200)
                .body("entries", notNullValue());
    }

    /**
     * Returns 404 when queue doesn't exist by name
     */
    @Test
    void getQueueNotFound() {
        given()
                .queryParam("queue", "nonexistent")
                .when()
                .get("/queue")
                .then()
                .statusCode(404);
    }

    /**
     * Returns empty array when no queues exist
     */
    @Test
    void getAllQueuesWhenEmpty() {
        given()
                .when()
                .get("/queue")
                .then()
                .statusCode(200)
                .body("size()", equalTo(0));
    }

    /**
     * Includes queued players in response
     */
    @Test
    void getQueueWithEntries() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        UUID playerId = UUID.randomUUID();
        queueService.addToQueue("duel", UUID.randomUUID(), Map.of(playerId, 1500));

        given()
                .queryParam("queue", "duel")
                .when()
                .get("/queue")
                .then()
                .statusCode(200)
                .body("entries", notNullValue())
                .body("entries.size()", equalTo(1));
    }

    /**
     * Matchmake returns 404 when queue doesn't exist
     */
    @Test
    void matchmakeNotFound() {
        given()
                .contentType(ContentType.JSON)
                .when()
                .post("/matchmake/nonexistent")
                .then()
                .statusCode(404);
    }

    /**
     * Successfully matchmake
     */
    @Test
    void matchmake() throws QueueException {
        queueService.createQueue("duel", 2, 1);
        UUID pivotEntryId = UUID.randomUUID();
        UUID closeEntryId = UUID.randomUUID();
        UUID farEntryId = UUID.randomUUID();
        UUID pivotMemberId = UUID.randomUUID();
        UUID closeMemberId = UUID.randomUUID();

        queueService.addToQueue("duel", pivotEntryId, Map.of(pivotMemberId, 1200));
        queueService.addToQueue("duel", closeEntryId, Map.of(closeMemberId, 1240));
        queueService.addToQueue("duel", farEntryId, Map.of(UUID.randomUUID(), 1400));

        given()
                .contentType(ContentType.JSON)
                .when()
                .post("/matchmake/duel")
                .then()
                .statusCode(200)
                .body("teams.partyId", containsInAnyOrder(
                        pivotEntryId.toString(),
                        closeEntryId.toString()
                ))
                .body("teams.partyId", not(hasItem(farEntryId.toString())));
    }

    @Test
    void matchmakeNoTeamFound() throws QueueException {

        String queueName = UUID.randomUUID().toString();

        queueService.createQueue(queueName, 2, 1);
        queueService.addToQueue(queueName, UUID.randomUUID(), Map.of(UUID.randomUUID(), 1));

        given()
                .contentType(ContentType.JSON)
                .when()
                .post("/matchmake/" + queueName)
                .then()
                .statusCode(204);
    }

}