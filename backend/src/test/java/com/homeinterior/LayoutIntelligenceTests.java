package com.homeinterior;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Behaviour tests for the deterministic layout intelligence: layout scoring,
 * A* center-to-exit walkability and the multi-candidate optimizer behind auto-arrange.
 * They go through the HTTP API so ownership checks and persistence are exercised too.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LayoutIntelligenceTests {
    /** One account for the whole class keeps us well under the auth rate limit. */
    private static String token;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    private long projectId;

    @BeforeEach
    void setUp() throws Exception {
        if (token == null) {
            MvcResult result = mockMvc.perform(post("/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"name":"Layout Tester","email":"layout.tester@example.com","password":"password123"}
                                    """))
                    .andExpect(status().isCreated())
                    .andReturn();
            token = json(result).get("token").asText();
        }
        MvcResult project = mockMvc.perform(post("/projects")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Layout Project","description":"Layout tests"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        projectId = json(project).get("id").asLong();
    }

    @Test
    void emptyRoomScoreAsksForFurniture() throws Exception {
        long roomId = addRoom("Bedroom", 12, 12);

        JsonNode score = layoutScore(roomId);

        assertThat(score.get("roomId").asLong()).isEqualTo(roomId);
        assertThat(score.get("unusedSpacePercent").asDouble()).isEqualTo(100.0);
        assertThat(messages(score)).anyMatch(message -> message.contains("Add furniture"));
    }

    @Test
    void aStarFindsExitPathWhenCenterIsClear() throws Exception {
        long roomId = addRoom("Bedroom", 12, 12);
        addFurniture(roomId, "Bed", 2, 2, 25, 20);

        JsonNode score = layoutScore(roomId);

        assertThat(score.get("breakdown").get("safety").asDouble()).isGreaterThanOrEqualTo(90.0);
        assertThat(messages(score)).noneMatch(message -> message.contains("Exit path is blocked"));
    }

    @Test
    void aStarFlagsBlockedExitWhenFurnitureFillsRoom() throws Exception {
        long roomId = addRoom("Living Room", 15, 15);
        addFurniture(roomId, "Sofa", 0, 0, 100, 100);

        JsonNode score = layoutScore(roomId);

        assertThat(messages(score)).anyMatch(message -> message.contains("Exit path is blocked"));
        assertThat(score.get("breakdown").get("safety").asDouble()).isLessThan(50.0);
    }

    @Test
    void overlappingFurnitureIsPenalised() throws Exception {
        long separateRoom = addRoom("Living Room", 15, 15);
        addFurniture(separateRoom, "Sofa", 2, 60, 30, 20);
        addFurniture(separateRoom, "TV unit", 60, 2, 30, 12);

        long overlapRoom = addRoom("Living Room", 15, 15);
        addFurniture(overlapRoom, "Sofa", 2, 60, 30, 20);
        addFurniture(overlapRoom, "TV unit", 5, 62, 30, 12);

        JsonNode separate = layoutScore(separateRoom);
        JsonNode overlapping = layoutScore(overlapRoom);

        assertThat(messages(overlapping)).anyMatch(message -> message.contains("overlapping"));
        assertThat(overlapping.get("overallScore").asDouble()).isLessThan(separate.get("overallScore").asDouble());
    }

    @Test
    void autoArrangeSeedsAnEmptyRoomFromItsRoomType() throws Exception {
        long roomId = addRoom("Bedroom", 14, 12);

        mockMvc.perform(post("/projects/" + projectId + "/rooms/" + roomId + "/furniture/auto-arrange")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].type", containsInAnyOrder("Bed", "Wardrobe", "Table")));
    }

    @Test
    void autoArrangeKeepsTheRoomsFurnitureTypesInsideBounds() throws Exception {
        long roomId = addRoom("Living Room", 15, 15);
        addFurniture(roomId, "Sofa", 40, 40, 30, 22);
        addFurniture(roomId, "TV unit", 45, 45, 26, 12);

        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/rooms/" + roomId + "/furniture/auto-arrange")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].type", containsInAnyOrder("Sofa", "TV unit")))
                .andReturn();

        for (JsonNode item : json(result)) {
            assertThat(item.get("xPercent").asDouble() + item.get("widthPercent").asDouble()).isLessThanOrEqualTo(100.0);
            assertThat(item.get("yPercent").asDouble() + item.get("heightPercent").asDouble()).isLessThanOrEqualTo(100.0);
        }
    }

    @Test
    void optimizerNeverReturnsAWorseLayout() throws Exception {
        long roomId = addRoom("Living Room", 15, 15);
        addFurniture(roomId, "Sofa", 30, 30, 34, 22);
        addFurniture(roomId, "TV unit", 32, 34, 30, 12);
        addFurniture(roomId, "Table", 40, 40, 20, 18);
        double before = layoutScore(roomId).get("overallScore").asDouble();

        mockMvc.perform(post("/projects/" + projectId + "/rooms/" + roomId + "/layout-optimize")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        double after = layoutScore(roomId).get("overallScore").asDouble();
        assertThat(after).isGreaterThanOrEqualTo(before);
    }

    @Test
    void layoutScoreRequiresAuthentication() throws Exception {
        long roomId = addRoom("Kitchen", 10, 10);

        mockMvc.perform(get("/projects/" + projectId + "/rooms/" + roomId + "/layout-score"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void layoutScoreRejectsTamperedToken() throws Exception {
        long roomId = addRoom("Kitchen", 10, 10);
        String tampered = token.substring(0, token.length() - 4) + "AAAA";

        mockMvc.perform(get("/projects/" + projectId + "/rooms/" + roomId + "/layout-score")
                        .header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    private long addRoom(String type, double length, double width) throws Exception {
        MvcResult result = mockMvc.perform(post("/projects/" + projectId + "/rooms")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","type":"%s","length":%s,"width":%s}
                                """.formatted(type, type, length, width)))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result).get("id").asLong();
    }

    private void addFurniture(long roomId, String type, double x, double y, double width, double height) throws Exception {
        mockMvc.perform(post("/projects/" + projectId + "/rooms/" + roomId + "/furniture")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"%s","xPercent":%s,"yPercent":%s,"widthPercent":%s,"heightPercent":%s}
                                """.formatted(type, x, y, width, height)))
                .andExpect(status().isCreated());
    }

    private JsonNode layoutScore(long roomId) throws Exception {
        MvcResult result = mockMvc.perform(get("/projects/" + projectId + "/rooms/" + roomId + "/layout-score")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andReturn();
        return json(result);
    }

    private java.util.List<String> messages(JsonNode score) {
        java.util.List<String> messages = new java.util.ArrayList<>();
        score.get("suggestions").forEach(suggestion -> messages.add(suggestion.get("message").asText()));
        return messages;
    }

    private String bearer() {
        return "Bearer " + token;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
