package com.djk.domain.keyword.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.support.MySqlTestContainer;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(MySqlTestContainer.class)
class KeywordRelationApiTest {

    private static final String RELATIONS_URL = "/api/v1/keywords/{keywordId}/relations";
    private static final String GRAPH_URL = "/api/v1/keywords/{keywordId}/relation-graph";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private long root;
    private long pistachio;
    private long kadaif;
    private long chocolate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM KEYWORD_RELATION");
        jdbcTemplate.update("DELETE FROM KEYWORD");
        root = insertKeyword("두바이 초콜릿");
        pistachio = insertKeyword("피스타치오");
        kadaif = insertKeyword("카다이프");
        chocolate = insertKeyword("초콜릿");
    }

    @Nested
    @DisplayName("연관어 랭킹")
    class Relations {

        @Test
        @DisplayName("연관도 높은 순으로 순위를 붙여 내려주고, 연관도는 100점으로 환산한다")
        void returnsRelationsByRelevanceDesc() throws Exception {
            insertRelation(root, kadaif, "0.9100");
            insertRelation(root, pistachio, "0.9850");

            mockMvc.perform(get(RELATIONS_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isSuccess").value(true))
                    .andExpect(jsonPath("$.message").value("연관어 랭킹을 조회하였습니다."))
                    .andExpect(jsonPath("$.details.keywordId").value(root))
                    .andExpect(jsonPath("$.details.keywordName").value("두바이 초콜릿"))
                    .andExpect(jsonPath("$.details.relations.length()").value(2))
                    .andExpect(jsonPath("$.details.relations[0].rank").value(1))
                    .andExpect(jsonPath("$.details.relations[0].relatedKeywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.relations[0].relatedKeywordName").value("피스타치오"))
                    .andExpect(jsonPath("$.details.relations[0].relevanceScore").value(98.5))
                    .andExpect(jsonPath("$.details.relations[1].rank").value(2))
                    .andExpect(jsonPath("$.details.relations[1].relatedKeywordId").value(kadaif));
        }

        @Test
        @DisplayName("sort=ASC 면 연관도 낮은 순이고, rank 는 응답 목록의 위치다")
        void sortsAscending() throws Exception {
            insertRelation(root, kadaif, "0.9100");
            insertRelation(root, pistachio, "0.9800");

            mockMvc.perform(get(RELATIONS_URL, root).param("sort", "ASC"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.relations[0].rank").value(1))
                    .andExpect(jsonPath("$.details.relations[0].relatedKeywordId").value(kadaif))
                    .andExpect(jsonPath("$.details.relations[1].relatedKeywordId").value(pistachio));
        }

        @Test
        @DisplayName("연관도가 같으면 연관 키워드 id 가 작은 쪽이 앞이다")
        void breaksTieByRelatedKeywordId() throws Exception {
            insertRelation(root, chocolate, "0.5000");
            insertRelation(root, pistachio, "0.5000");

            mockMvc.perform(get(RELATIONS_URL, root))
                    .andExpect(jsonPath("$.details.relations[0].relatedKeywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.relations[1].relatedKeywordId").value(chocolate));
        }

        @Test
        @DisplayName("limit 개까지만 내려준다")
        void appliesLimit() throws Exception {
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");
            insertRelation(root, chocolate, "0.5000");

            mockMvc.perform(get(RELATIONS_URL, root).param("limit", "2"))
                    .andExpect(jsonPath("$.details.relations.length()").value(2))
                    .andExpect(jsonPath("$.details.relations[1].relatedKeywordId").value(kadaif));
        }

        @Test
        @DisplayName("이 키워드를 연관어로 가진 역방향 row 는 보지 않는다")
        void ignoresReverseRelations() throws Exception {
            insertRelation(pistachio, root, "0.9900");

            mockMvc.perform(get(RELATIONS_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.relations.length()").value(0));
        }

        @Test
        @DisplayName("연관어 조회는 SQL 2번(키워드, 연관어+연관 키워드)으로 끝난다 (N+1 없음)")
        void loadsWithoutNPlusOne() throws Exception {
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");
            insertRelation(root, chocolate, "0.5000");
            Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
            statistics.clear();

            mockMvc.perform(get(RELATIONS_URL, root)).andExpect(status().isOk());

            assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("없는 키워드면 404 를 내려준다")
        void returns404WhenKeywordNotFound() throws Exception {
            mockMvc.perform(get(RELATIONS_URL, 999_999))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("해당 키워드를 찾을 수 없습니다."))
                    .andExpect(jsonPath("$.details").value(nullValue()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"limit=0", "limit=101", "limit=abc", "sort=RANDOM"})
        @DisplayName("limit 이 1~100 밖이거나 sort 가 DESC/ASC 가 아니면 400 을 내려준다")
        void rejectsInvalidParameters(String query) throws Exception {
            String[] pair = query.split("=");
            mockMvc.perform(get(RELATIONS_URL, root).param(pair[0], pair[1]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
        }
    }

    @Nested
    @DisplayName("연관어 그래프")
    class Graph {

        @Test
        @DisplayName("기준 키워드를 맨 앞 노드로, 연관어를 연관도 순 노드로 두고 기준→연관어 엣지만 내려준다")
        void returnsStarGraph() throws Exception {
            insertRelation(root, kadaif, "0.9100");
            insertRelation(root, pistachio, "0.9800");
            // 연관어끼리의 관계는 그래프에 넣지 않는다.
            insertRelation(pistachio, kadaif, "0.7000");

            mockMvc.perform(get(GRAPH_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("연관어 그래프 데이터를 조회하였습니다."))
                    .andExpect(jsonPath("$.details.nodes.length()").value(3))
                    .andExpect(jsonPath("$.details.nodes[0].keywordId").value(root))
                    .andExpect(jsonPath("$.details.nodes[0].keywordName").value("두바이 초콜릿"))
                    .andExpect(jsonPath("$.details.nodes[0].root").value(true))
                    .andExpect(jsonPath("$.details.nodes[1].keywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.nodes[1].root").value(false))
                    .andExpect(jsonPath("$.details.nodes[2].keywordId").value(kadaif))
                    .andExpect(jsonPath("$.details.edges.length()").value(2))
                    .andExpect(jsonPath("$.details.edges[0].source").value(root))
                    .andExpect(jsonPath("$.details.edges[0].target").value(pistachio))
                    .andExpect(jsonPath("$.details.edges[0].relevanceScore").value(98.0))
                    .andExpect(jsonPath("$.details.edges[1].target").value(kadaif));
        }

        @Test
        @DisplayName("limit 개까지만 연관어 노드를 둔다")
        void appliesLimit() throws Exception {
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");

            mockMvc.perform(get(GRAPH_URL, root).param("limit", "1"))
                    .andExpect(jsonPath("$.details.nodes.length()").value(2))
                    .andExpect(jsonPath("$.details.edges.length()").value(1))
                    .andExpect(jsonPath("$.details.edges[0].target").value(pistachio));
        }

        @Test
        @DisplayName("연관어가 없으면 기준 키워드 노드 하나와 빈 엣지를 내려준다")
        void returnsRootOnlyWhenNoRelation() throws Exception {
            mockMvc.perform(get(GRAPH_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(1))
                    .andExpect(jsonPath("$.details.nodes[0].root").value(true))
                    .andExpect(jsonPath("$.details.edges.length()").value(0));
        }

        @Test
        @DisplayName("없는 키워드면 404 를 내려준다")
        void returns404WhenKeywordNotFound() throws Exception {
            mockMvc.perform(get(GRAPH_URL, 999_999))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("해당 키워드를 찾을 수 없습니다."));
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "101", "abc"})
        @DisplayName("limit 이 1~100 밖이거나 숫자가 아니면 400 을 내려준다")
        void rejectsInvalidLimit(String limit) throws Exception {
            mockMvc.perform(get(GRAPH_URL, root).param("limit", limit))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
        }
    }

    private long insertKeyword(String name) {
        jdbcTemplate.update("INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)",
                name, LocalDateTime.of(2026, 7, 1, 0, 0));
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    private void insertRelation(long keywordId, long relatedKeywordId, String score) {
        jdbcTemplate.update(
                "INSERT INTO KEYWORD_RELATION (keyword_id, related_keyword_id, relevance_score) VALUES (?, ?, ?)",
                keywordId, relatedKeywordId, new BigDecimal(score));
    }
}
