package com.djk.domain.ranking.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.support.MySqlTestContainer;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
class RankingApiTest {

    private static final String TREND_URL = "/api/v1/rankings/trend";
    private static final String RISING_URL = "/api/v1/rankings/rising";
    private static final String POTENTIAL_URL = "/api/v1/rankings/potential";
    private static final LocalDateTime LATEST = LocalDateTime.of(2026, 7, 24, 9, 0);
    private static final LocalDateTime PREVIOUS = LocalDateTime.of(2026, 7, 23, 9, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM RANKING_SNAPSHOT_BADGE");
        jdbcTemplate.update("DELETE FROM RANKING_SNAPSHOT");
        jdbcTemplate.update("DELETE FROM TREND_INDEX_HISTORY");
        jdbcTemplate.update("DELETE FROM KEYWORD_CATEGORY");
        jdbcTemplate.update("DELETE FROM CATEGORY");
        jdbcTemplate.update("DELETE FROM KEYWORD");
    }

    @Test
    @DisplayName("TREND 최신 스냅샷을 순위 순으로, 순위 변화와 100점 환산 지수와 함께 내려준다")
    void returnsLatestTrendRanking() throws Exception {
        long mala = insertKeyword("마라탕");
        long tanghulu = insertKeyword("탕후루");
        insertSnapshot(RankingType.TREND, tanghulu, 2, "0.7000", null, LATEST);
        insertSnapshot(RankingType.TREND, mala, 1, "0.8234", null, LATEST);
        insertSnapshot(RankingType.TREND, mala, 3, "0.6000", null, PREVIOUS);

        mockMvc.perform(get(TREND_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.message").value("트렌드 랭킹을 조회하였습니다."))
                .andExpect(jsonPath("$.details.rankingType").value("TREND"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.page").value(0))
                .andExpect(jsonPath("$.details.size").value(100))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[0].rankChange").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("마라탕"))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(82.34))
                .andExpect(jsonPath("$.details.items[0].changeAmount").doesNotExist())
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tanghulu))
                .andExpect(jsonPath("$.details.items[1].rankChange").value(nullValue()));
    }

    @Test
    @DisplayName("RISING 은 changeAmount 를 환산 없이 함께 내려준다")
    void returnsRisingWithChangeAmount() throws Exception {
        long dubai = insertKeyword("두바이 초콜릿");
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.RISING, dubai, 1, "0.9600", "76.00", LATEST);
        insertSnapshot(RankingType.RISING, mala, 2, "0.5000", null, LATEST);

        mockMvc.perform(get(RISING_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Rising 트렌드를 조회하였습니다."))
                .andExpect(jsonPath("$.details.rankingType").value("RISING"))
                .andExpect(jsonPath("$.details.items[0].changeAmount").value(76.0))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(96.0))
                .andExpect(jsonPath("$.details.items[1].changeAmount").value(nullValue()));
    }

    @Test
    @DisplayName("POTENTIAL 최신 스냅샷을 내려준다")
    void returnsPotentialRanking() throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.POTENTIAL, mala, 9, "0.6100", null, LATEST);
        insertSnapshot(RankingType.TREND, insertKeyword("탕후루"), 1, "0.9000", null, LATEST);

        mockMvc.perform(get(POTENTIAL_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Potential 트렌드를 조회하였습니다."))
                .andExpect(jsonPath("$.details.rankingType").value("POTENTIAL"))
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(9))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(61.0));
    }

    @Test
    @DisplayName("직전 스냅샷의 row 는 목록에 넣지 않는다")
    void excludesPreviousSnapshot() throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("예전 키워드"), 1, "0.9000", null, PREVIOUS);
        insertSnapshot(RankingType.TREND, insertKeyword("지금 키워드"), 1, "0.8000", null, LATEST);

        mockMvc.perform(get(TREND_URL))
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("지금 키워드"));
    }

    @Test
    @DisplayName("categoryId 로 거르면 그 카테고리 키워드만 남기고 원래 순위를 유지한다")
    void filtersByCategoryKeepingOriginalRank() throws Exception {
        long food = insertCategory("음식");
        long dessert = insertCategory("디저트");
        long mala = insertKeyword("마라탕");
        long tanghulu = insertKeyword("탕후루");
        long tteokbokki = insertKeyword("떡볶이");
        linkCategory(mala, food);
        linkCategory(tanghulu, dessert);
        linkCategory(tteokbokki, food);
        insertSnapshot(RankingType.TREND, mala, 1, "0.9000", null, LATEST);
        insertSnapshot(RankingType.TREND, tanghulu, 2, "0.8000", null, LATEST);
        insertSnapshot(RankingType.TREND, tteokbokki, 3, "0.7000", null, LATEST);

        mockMvc.perform(get(TREND_URL).param("categoryId", String.valueOf(food)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tteokbokki))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(3));
    }

    @Test
    @DisplayName("없는 categoryId 면 404 를 내려준다")
    void returns404WhenCategoryNotFound() throws Exception {
        mockMvc.perform(get(TREND_URL).param("categoryId", "999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("해당 카테고리를 찾을 수 없습니다."))
                .andExpect(jsonPath("$.details").value(nullValue()));
    }

    @Test
    @DisplayName("page 와 size 로 순위 순 목록을 자르고, totalElements 는 전체 개수다")
    void paginates() throws Exception {
        for (int rank = 1; rank <= 5; rank++) {
            insertSnapshot(RankingType.TREND, insertKeyword("키워드" + rank), rank, "0.5000", null, LATEST);
        }

        mockMvc.perform(get(TREND_URL).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.page").value(1))
                .andExpect(jsonPath("$.details.size").value(2))
                .andExpect(jsonPath("$.details.totalElements").value(5))
                .andExpect(jsonPath("$.details.items.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(3))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(4));

        mockMvc.perform(get(TREND_URL).param("page", "3").param("size", "2"))
                .andExpect(jsonPath("$.details.totalElements").value(5))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("trendLine 은 snapshotAt - period < measured_at <= snapshotAt (시작 미포함) 의 지수를 측정 시각 순으로 담는다")
    void includesTrendLineWithinPeriod() throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, mala, 1, "0.8200", null, LATEST);
        insertHistory(mala, LATEST.minusDays(31), "0.1000");
        insertHistory(mala, LATEST.minusDays(30), "0.2000"); // 30D 시작 시각: 미포함
        insertHistory(mala, LATEST, "0.8200");
        insertHistory(mala, LATEST.minusDays(7), "0.3000"); // 7D 시작 시각: 미포함
        insertHistory(mala, LATEST.minusDays(6), "0.8800");
        insertHistory(mala, LATEST.minusDays(20), "0.5000");

        mockMvc.perform(get(TREND_URL))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(4))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].measuredAt").value("2026-07-04T09:00:00"))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].trendScore").value(50.0))
                .andExpect(jsonPath("$.details.items[0].trendLine[3].measuredAt").value("2026-07-24T09:00:00"));

        mockMvc.perform(get(TREND_URL).param("period", "7D"))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].trendScore").value(88.0));
    }

    @Test
    @DisplayName("하루 단위 이력이면 7D trendLine 은 정확히 7개다")
    void dailyHistoryGivesExactlyPeriodDaysPoints() throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, mala, 1, "0.8200", null, LATEST);
        for (int day = 0; day <= 10; day++) {
            insertHistory(mala, LATEST.minusDays(day), "0.5000");
        }

        mockMvc.perform(get(TREND_URL).param("period", "7D"))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(7))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].measuredAt").value("2026-07-18T09:00:00"));
    }

    @Test
    @DisplayName("badges 는 최신 TREND·POTENTIAL·RISING 스냅샷 row 에 붙은 뱃지를 중복 없이 모은다")
    void collectsBadgesFromLatestSnapshots() throws Exception {
        long dubai = insertKeyword("두바이 초콜릿");
        long rising = insertSnapshot(RankingType.RISING, dubai, 1, "0.9600", "76.00", LATEST);
        long trend = insertSnapshot(RankingType.TREND, dubai, 3, "0.9600", null, LATEST);
        long oldTrend = insertSnapshot(RankingType.TREND, dubai, 50, "0.2000", null, PREVIOUS);
        insertBadge(rising, BadgeType.RISING);
        insertBadge(trend, BadgeType.TREND_NEW);
        insertBadge(trend, BadgeType.RISING);
        insertBadge(oldTrend, BadgeType.STEADY);

        mockMvc.perform(get(RISING_URL))
                .andExpect(jsonPath("$.details.items[0].badges.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].badges[0]").value("TREND_NEW"))
                .andExpect(jsonPath("$.details.items[0].badges[1]").value("RISING"));
    }

    /** POTENTIAL·RISING 은 AI 배치가 0건을 내는 날이 정상적으로 있다. 그런 유형은 에러 없이 빈 목록이다. */
    @ParameterizedTest
    @CsvSource({"/api/v1/rankings/potential, POTENTIAL", "/api/v1/rankings/rising, RISING"})
    @DisplayName("최신 배치에 그 유형이 0건이면 200 과 빈 목록을 내려주고, snapshotAt 은 최신 배치 시각이다")
    void returnsEmptyWhenTypeHasNoRowInLatestBatch(String url, String rankingType) throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", null, LATEST);

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.details.rankingType").value(rankingType))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/rankings/potential, POTENTIAL", "/api/v1/rankings/rising, RISING"})
    @DisplayName("그 유형이 이전 배치에만 있으면 이전 배치의 순위를 보여주지 않고 빈 목록이다")
    void doesNotFallBackToOlderBatchOfType(String url, String rankingType) throws Exception {
        insertSnapshot(RankingType.valueOf(rankingType), insertKeyword("어제만"), 1, "0.7000", "10.00", PREVIOUS);
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", null, LATEST);

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("스냅샷이 하나도 없으면 200 과 snapshotAt=null, 빈 목록을 내려준다")
    void returnsEmptyWhenNoSnapshotAtAll() throws Exception {
        mockMvc.perform(get(TREND_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("categoryId 로 거른 결과가 없으면 200 과 빈 목록을 내려주고, snapshotAt 은 그 유형의 최신 시각이다")
    void returnsEmptyWhenCategoryHasNoRankedKeyword() throws Exception {
        long food = insertCategory("음식");
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", null, LATEST);

        mockMvc.perform(get(TREND_URL).param("categoryId", String.valueOf(food)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("항목 수와 관계없이 SQL 개수가 일정하다 (N+1 없음)")
    void loadsWithoutNPlusOne() throws Exception {
        for (int rank = 1; rank <= 10; rank++) {
            long keywordId = insertKeyword("키워드" + rank);
            insertBadge(insertSnapshot(RankingType.TREND, keywordId, rank, "0.5000", null, LATEST), BadgeType.STEADY);
            insertSnapshot(RankingType.TREND, keywordId, rank, "0.5000", null, PREVIOUS);
            insertHistory(keywordId, LATEST, "0.5000");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get(TREND_URL)).andExpect(status().isOk());

        // 최신 시각, 목록, 개수, 직전 시각, 직전 순위, 뱃지, trendLine
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(7);
    }

    @ParameterizedTest
    @CsvSource({"period,1D", "page,-1", "size,0", "size,101", "categoryId,abc"})
    @DisplayName("파라미터가 범위·형식에 맞지 않으면 400 을 내려준다")
    void rejectsInvalidParameters(String name, String value) throws Exception {
        mockMvc.perform(get(TREND_URL).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @ParameterizedTest
    @ValueSource(strings = {TREND_URL, RISING_URL, POTENTIAL_URL})
    @DisplayName("세 랭킹 API 모두 같은 파라미터 검증을 한다")
    void allEndpointsValidateSize(String url) throws Exception {
        mockMvc.perform(get(url).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    private long insertKeyword(String name) {
        jdbcTemplate.update("INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)",
                name, LocalDateTime.of(2026, 7, 1, 0, 0));
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    private long insertCategory(String name) {
        jdbcTemplate.update("INSERT INTO CATEGORY (name) VALUES (?)", name);
        return jdbcTemplate.queryForObject("SELECT id FROM CATEGORY WHERE name = ?", Long.class, name);
    }

    private void linkCategory(long keywordId, long categoryId) {
        jdbcTemplate.update("INSERT INTO KEYWORD_CATEGORY (keyword_id, category_id) VALUES (?, ?)",
                keywordId, categoryId);
    }

    private long insertSnapshot(RankingType rankingType, long keywordId, int rank, String score,
                                String changeAmount, LocalDateTime snapshotAt) {
        jdbcTemplate.update(
                "INSERT INTO RANKING_SNAPSHOT"
                        + " (ranking_type, keyword_id, rank_position, trend_score, change_amount, snapshot_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?)",
                rankingType.name(), keywordId, rank, new BigDecimal(score),
                changeAmount == null ? null : new BigDecimal(changeAmount), snapshotAt);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM RANKING_SNAPSHOT WHERE ranking_type = ? AND keyword_id = ? AND snapshot_at = ?",
                Long.class, rankingType.name(), keywordId, snapshotAt);
    }

    private void insertBadge(long snapshotId, BadgeType badgeType) {
        jdbcTemplate.update("INSERT INTO RANKING_SNAPSHOT_BADGE (ranking_snapshot_id, badge_type) VALUES (?, ?)",
                snapshotId, badgeType.name());
    }

    private void insertHistory(long keywordId, LocalDateTime measuredAt, String score) {
        jdbcTemplate.update(
                "INSERT INTO TREND_INDEX_HISTORY (keyword_id, measured_at, trend_score) VALUES (?, ?, ?)",
                keywordId, measuredAt, new BigDecimal(score));
    }
}
