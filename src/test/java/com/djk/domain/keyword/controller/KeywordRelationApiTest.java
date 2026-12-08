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
        @DisplayName("depth=1 이면 기준 키워드를 맨 앞 노드로, 연관어를 연관도 순 노드로 두고 기준→연관어 엣지만 내려준다")
        void returnsStarGraphWhenDepthIsOne() throws Exception {
            insertRelation(root, kadaif, "0.9100");
            insertRelation(root, pistachio, "0.9800");
            // depth=1 이면 연관어의 연관어는 펼치지 않는다.
            insertRelation(pistachio, chocolate, "0.7000");

            mockMvc.perform(get(GRAPH_URL, root).param("depth", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.message").value("연관어 그래프 데이터를 조회하였습니다."))
                    .andExpect(jsonPath("$.details.nodes.length()").value(3))
                    .andExpect(jsonPath("$.details.nodes[0].keywordId").value(root))
                    .andExpect(jsonPath("$.details.nodes[0].keywordName").value("두바이 초콜릿"))
                    .andExpect(jsonPath("$.details.nodes[0].root").value(true))
                    .andExpect(jsonPath("$.details.nodes[0].depth").value(0))
                    .andExpect(jsonPath("$.details.nodes[1].keywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.nodes[1].root").value(false))
                    .andExpect(jsonPath("$.details.nodes[1].depth").value(1))
                    .andExpect(jsonPath("$.details.nodes[2].keywordId").value(kadaif))
                    .andExpect(jsonPath("$.details.edges.length()").value(2))
                    .andExpect(jsonPath("$.details.edges[0].source").value(root))
                    .andExpect(jsonPath("$.details.edges[0].target").value(pistachio))
                    .andExpect(jsonPath("$.details.edges[0].relevanceScore").value(98.0))
                    .andExpect(jsonPath("$.details.edges[1].target").value(kadaif));
        }

        @Test
        @DisplayName("depth 를 생략하면 3단계까지 펼치고, 마지막 단계 노드는 펼치지 않는다")
        void expandsToDepthThreeByDefault() throws Exception {
            long cream = insertKeyword("피스타치오 크림");
            insertRelation(root, pistachio, "0.9800");
            insertRelation(pistachio, kadaif, "0.8000");
            insertRelation(kadaif, chocolate, "0.7000");
            // chocolate 은 3단계라 펼치지 않는다.
            insertRelation(chocolate, cream, "0.6000");

            mockMvc.perform(get(GRAPH_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(4))
                    .andExpect(jsonPath("$.details.nodes[1].keywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.nodes[1].depth").value(1))
                    .andExpect(jsonPath("$.details.nodes[2].keywordId").value(kadaif))
                    .andExpect(jsonPath("$.details.nodes[2].depth").value(2))
                    .andExpect(jsonPath("$.details.nodes[3].keywordId").value(chocolate))
                    .andExpect(jsonPath("$.details.nodes[3].depth").value(3))
                    .andExpect(jsonPath("$.details.nodes[3].root").value(false))
                    .andExpect(jsonPath("$.details.edges.length()").value(3))
                    .andExpect(jsonPath("$.details.edges[1].source").value(pistachio))
                    .andExpect(jsonPath("$.details.edges[1].target").value(kadaif))
                    .andExpect(jsonPath("$.details.edges[1].relevanceScore").value(80.0))
                    .andExpect(jsonPath("$.details.edges[2].source").value(kadaif))
                    .andExpect(jsonPath("$.details.edges[2].target").value(chocolate));
        }

        @Test
        @DisplayName("같은 키워드는 가장 얕은 단계에 노드 하나로 두고, 이미 있는 노드나 기준 키워드로 가는 관계도 엣지로 넣는다")
        void keepsNodeOnceButAllEdges() throws Exception {
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");
            insertRelation(pistachio, root, "0.8000");
            insertRelation(pistachio, chocolate, "0.7000");
            insertRelation(kadaif, pistachio, "0.7500");
            insertRelation(chocolate, kadaif, "0.6000");

            mockMvc.perform(get(GRAPH_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(4))
                    .andExpect(jsonPath("$.details.nodes[0].keywordId").value(root))
                    .andExpect(jsonPath("$.details.nodes[1].keywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.nodes[1].depth").value(1))
                    .andExpect(jsonPath("$.details.nodes[2].keywordId").value(kadaif))
                    .andExpect(jsonPath("$.details.nodes[2].depth").value(1))
                    .andExpect(jsonPath("$.details.nodes[3].keywordId").value(chocolate))
                    .andExpect(jsonPath("$.details.nodes[3].depth").value(2))
                    // 1단계(root) → 2단계(pistachio, kadaif 순서) → 3단계(chocolate) 순서로 펼친다.
                    .andExpect(jsonPath("$.details.edges.length()").value(6))
                    .andExpect(jsonPath("$.details.edges[2].source").value(pistachio))
                    .andExpect(jsonPath("$.details.edges[2].target").value(root))
                    .andExpect(jsonPath("$.details.edges[3].source").value(pistachio))
                    .andExpect(jsonPath("$.details.edges[3].target").value(chocolate))
                    .andExpect(jsonPath("$.details.edges[4].source").value(kadaif))
                    .andExpect(jsonPath("$.details.edges[4].target").value(pistachio))
                    .andExpect(jsonPath("$.details.edges[5].source").value(chocolate))
                    .andExpect(jsonPath("$.details.edges[5].target").value(kadaif));
        }

        @Test
        @DisplayName("1단계는 limit 개, 2·3단계는 노드마다 childLimit 개까지만 펼친다")
        void appliesLimitAndChildLimit() throws Exception {
            long cream = insertKeyword("피스타치오 크림");
            long cookie = insertKeyword("쫀득쿠키");
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");
            insertRelation(pistachio, chocolate, "0.5000");
            insertRelation(pistachio, cream, "0.9000");
            insertRelation(pistachio, cookie, "0.5000");

            mockMvc.perform(get(GRAPH_URL, root).param("limit", "1").param("childLimit", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(4))
                    .andExpect(jsonPath("$.details.nodes[1].keywordId").value(pistachio))
                    .andExpect(jsonPath("$.details.nodes[2].keywordId").value(cream))
                    // 연관도가 같으면 연관 키워드 id 가 작은 쪽(chocolate)이 남는다.
                    .andExpect(jsonPath("$.details.nodes[3].keywordId").value(chocolate))
                    .andExpect(jsonPath("$.details.edges.length()").value(3));
        }

        @Test
        @DisplayName("childLimit 은 단계 전체가 아니라 부모 노드마다 적용한다")
        void appliesChildLimitPerParent() throws Exception {
            long a1 = insertKeyword("A1");
            long a2 = insertKeyword("A2");
            long a3 = insertKeyword("A3");
            long b1 = insertKeyword("B1");
            long b2 = insertKeyword("B2");
            long b3 = insertKeyword("B3");
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");
            insertRelation(pistachio, a1, "0.9000");
            insertRelation(pistachio, a2, "0.8000");
            insertRelation(pistachio, a3, "0.7000");
            insertRelation(kadaif, b1, "0.9000");
            insertRelation(kadaif, b2, "0.8000");
            insertRelation(kadaif, b3, "0.7000");

            mockMvc.perform(get(GRAPH_URL, root).param("depth", "2").param("childLimit", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(7))
                    .andExpect(jsonPath("$.details.nodes[3].keywordId").value(a1))
                    .andExpect(jsonPath("$.details.nodes[4].keywordId").value(a2))
                    .andExpect(jsonPath("$.details.nodes[5].keywordId").value(b1))
                    .andExpect(jsonPath("$.details.nodes[6].keywordId").value(b2))
                    .andExpect(jsonPath("$.details.edges.length()").value(6));
        }

        @Test
        @DisplayName("더 펼칠 노드가 없으면 그 단계에서 멈춘다")
        void stopsWhenNothingToExpand() throws Exception {
            insertRelation(root, pistachio, "0.9800");

            mockMvc.perform(get(GRAPH_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(2))
                    .andExpect(jsonPath("$.details.edges.length()").value(1));
        }

        @Test
        @DisplayName("연관어가 없으면 기준 키워드 노드 하나와 빈 엣지를 내려준다")
        void returnsRootOnlyWhenNoRelation() throws Exception {
            mockMvc.perform(get(GRAPH_URL, root))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.nodes.length()").value(1))
                    .andExpect(jsonPath("$.details.nodes[0].root").value(true))
                    .andExpect(jsonPath("$.details.nodes[0].depth").value(0))
                    .andExpect(jsonPath("$.details.edges.length()").value(0));
        }

        @Test
        @DisplayName("단계마다 SQL 한 번이라 depth 3 은 SQL 4번(키워드, 단계 3번)으로 끝난다 (N+1 없음)")
        void loadsOneQueryPerDepth() throws Exception {
            long cream = insertKeyword("피스타치오 크림");
            insertRelation(root, pistachio, "0.9800");
            insertRelation(root, kadaif, "0.9100");
            insertRelation(pistachio, chocolate, "0.7000");
            insertRelation(kadaif, cream, "0.7000");
            insertRelation(chocolate, cream, "0.6000");
            Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
            statistics.clear();

            mockMvc.perform(get(GRAPH_URL, root)).andExpect(status().isOk());

            assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
        }

        @Test
        @DisplayName("없는 키워드면 404 를 내려준다")
        void returns404WhenKeywordNotFound() throws Exception {
            mockMvc.perform(get(GRAPH_URL, 999_999))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("해당 키워드를 찾을 수 없습니다."));
        }

        @ParameterizedTest
        @ValueSource(strings = {"limit=0", "limit=101", "limit=abc", "depth=0", "depth=4", "childLimit=0",
                "childLimit=11"})
        @DisplayName("limit 이 1~100, depth 가 1~3, childLimit 이 1~10 밖이거나 숫자가 아니면 400 을 내려준다")
        void rejectsInvalidParameters(String query) throws Exception {
            String[] pair = query.split("=");
            mockMvc.perform(get(GRAPH_URL, root).param(pair[0], pair[1]))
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
