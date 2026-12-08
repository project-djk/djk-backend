package com.djk.domain.ranking.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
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
    @DisplayName("POTENTIAL 최신 스냅샷을 내려주고, POTENTIAL 에 없는 키워드는 순위 없이 뒤에 붙인다")
    void returnsPotentialRanking() throws Exception {
        long mala = insertKeyword("마라탕");
        long tanghulu = insertKeyword("탕후루");
        insertSnapshot(RankingType.POTENTIAL, mala, 9, "0.6100", null, LATEST);
        insertSnapshot(RankingType.TREND, tanghulu, 1, "0.9000", null, LATEST);

        mockMvc.perform(get(POTENTIAL_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Potential 트렌드를 조회하였습니다."))
                .andExpect(jsonPath("$.details.rankingType").value("POTENTIAL"))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(9))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(61.0))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tanghulu))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(nullValue()));
    }

    @Test
    @DisplayName("직전 스냅샷의 순위는 쓰지 않는다. 최신 배치에 없는 키워드는 순위 없이 뒤에 붙는다")
    void excludesPreviousSnapshot() throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("예전 키워드"), 1, "0.9000", null, PREVIOUS);
        insertSnapshot(RankingType.TREND, insertKeyword("지금 키워드"), 1, "0.8000", null, LATEST);

        mockMvc.perform(get(TREND_URL))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("지금 키워드"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("예전 키워드"))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].rankChange").value(nullValue()));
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

    /** RISING 은 AI 배치가 0건을 내는 날이 정상적으로 있다. 그런 날은 에러 없이 빈 목록이다. */
    @Test
    @DisplayName("RISING 은 최신 배치에 0건이면 200 과 빈 목록을 내려주고, snapshotAt 은 최신 배치 시각이다")
    void risingReturnsEmptyWhenNoRowInLatestBatch() throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", null, LATEST);

        mockMvc.perform(get(RISING_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.details.rankingType").value("RISING"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("RISING 이 이전 배치에만 있으면 이전 배치의 순위를 보여주지 않고 빈 목록이다")
    void risingDoesNotFallBackToOlderBatch() throws Exception {
        insertSnapshot(RankingType.RISING, insertKeyword("어제만"), 1, "0.7000", "10.00", PREVIOUS);
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", null, LATEST);

        mockMvc.perform(get(RISING_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("POTENTIAL 이 최신 배치에 0건이면 이전 배치의 순위를 쓰지 않고, 모든 키워드를 순위 없이 내려준다")
    void potentialReturnsOnlyUnrankedWhenNoRowInLatestBatch() throws Exception {
        long yesterday = insertKeyword("어제만");
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.POTENTIAL, yesterday, 1, "0.7000", null, PREVIOUS);
        insertSnapshot(RankingType.TREND, mala, 1, "0.9000", null, LATEST);
        insertHistory(yesterday, LATEST, "0.7000");
        insertHistory(mala, LATEST, "0.9000");

        mockMvc.perform(get(POTENTIAL_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(yesterday))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].rankChange").value(nullValue()));
    }

    @Test
    @DisplayName("스냅샷도 키워드도 없으면 200 과 snapshotAt=null, 빈 목록을 내려준다")
    void returnsEmptyWhenNoSnapshotAtAll() throws Exception {
        mockMvc.perform(get(TREND_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("categoryId 에 속한 키워드가 없으면 200 과 빈 목록을 내려주고, snapshotAt 은 최신 배치 시각이다")
    void returnsEmptyWhenCategoryHasNoKeyword() throws Exception {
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
        for (int i = 1; i <= 10; i++) {
            insertHistory(insertKeyword("순위 없음" + i), LATEST, "0.4000");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get(TREND_URL)).andExpect(status().isOk());

        // 최신 시각, 목록(순위 없는 키워드 포함), 개수, 직전 시각, 직전 순위, 뱃지, trendLine, prevDate, nextDate
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(9);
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

    @ParameterizedTest
    @ValueSource(strings = {TREND_URL, POTENTIAL_URL})
    @DisplayName("순위 있는 키워드만 있으면 순위 순으로만 내려준다")
    void returnsOnlyRankedKeywords(String url) throws Exception {
        RankingType rankingType = typeOf(url);
        long second = insertKeyword("둘째");
        long first = insertKeyword("첫째");
        insertSnapshot(rankingType, second, 2, "0.9000", null, LATEST);
        insertSnapshot(rankingType, first, 1, "0.5000", null, LATEST);

        mockMvc.perform(get(url))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(first))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(second))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {TREND_URL, POTENTIAL_URL})
    @DisplayName("순위 없는 키워드만 있으면 snapshotAt 이전 최신 지수 내림차순, 지수 없는 키워드는 맨 뒤, 동점은 keywordId 순이다")
    void returnsOnlyUnrankedKeywordsByLatestScore(String url) throws Exception {
        long batchOnly = insertKeyword("배치 기준용");
        insertSnapshot(RankingType.RISING, batchOnly, 1, "0.1000", null, LATEST);
        insertHistory(batchOnly, LATEST, "0.1000");
        long noScore = insertKeyword("지수 없음");
        long tieA = insertKeyword("동점A");
        long tieB = insertKeyword("동점B");
        long top = insertKeyword("최고");
        insertHistory(tieA, LATEST, "0.5000");
        insertHistory(tieB, LATEST.minusDays(1), "0.5000");
        insertHistory(top, LATEST.minusDays(1), "0.2000");
        insertHistory(top, LATEST, "0.8000");
        insertHistory(top, LATEST.plusDays(1), "0.0100"); // snapshotAt 이후: 쓰지 않는다

        mockMvc.perform(get(url))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(5))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(top))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(80.0))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[0].rankChange").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tieA))
                .andExpect(jsonPath("$.details.items[2].keywordId").value(tieB))
                .andExpect(jsonPath("$.details.items[3].keywordId").value(batchOnly))
                .andExpect(jsonPath("$.details.items[3].trendScore").value(10.0))
                .andExpect(jsonPath("$.details.items[4].keywordId").value(noScore))
                .andExpect(jsonPath("$.details.items[4].trendScore").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {TREND_URL, POTENTIAL_URL})
    @DisplayName("순위 있는 키워드를 순위 순으로 먼저, 순위 없는 키워드를 지수 순으로 그 뒤에 내려준다")
    void appendsUnrankedAfterRanked(String url) throws Exception {
        RankingType rankingType = typeOf(url);
        long unrankedHigh = insertKeyword("순위 없음 높음");
        long ranked2 = insertKeyword("2위");
        long unrankedLow = insertKeyword("순위 없음 낮음");
        long ranked1 = insertKeyword("1위");
        insertSnapshot(rankingType, ranked2, 2, "0.3000", null, LATEST);
        insertSnapshot(rankingType, ranked1, 1, "0.2000", null, LATEST);
        insertHistory(unrankedHigh, LATEST, "0.9900");
        insertHistory(unrankedLow, LATEST, "0.1000");
        insertHistory(ranked1, LATEST, "0.0100");

        mockMvc.perform(get(url))
                .andExpect(jsonPath("$.details.totalElements").value(4))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(ranked1))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(20.0))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(ranked2))
                .andExpect(jsonPath("$.details.items[2].keywordId").value(unrankedHigh))
                .andExpect(jsonPath("$.details.items[2].trendScore").value(99.0))
                .andExpect(jsonPath("$.details.items[3].keywordId").value(unrankedLow));
    }

    @ParameterizedTest
    @ValueSource(strings = {TREND_URL, POTENTIAL_URL})
    @DisplayName("페이지 경계에서 순위 있는/없는 키워드가 나뉘어도 빠지거나 겹치는 항목이 없다")
    void paginatesAcrossRankedAndUnrankedBoundary(String url) throws Exception {
        RankingType rankingType = typeOf(url);
        for (int rank = 1; rank <= 3; rank++) {
            insertSnapshot(rankingType, insertKeyword("순위" + rank), rank, "0.5000", null, LATEST);
        }
        for (int i = 1; i <= 3; i++) {
            insertHistory(insertKeyword("순위 없음" + i), LATEST, "0.%d000".formatted(10 - i));
        }

        mockMvc.perform(get(url).param("page", "0").param("size", "2"))
                .andExpect(jsonPath("$.details.totalElements").value(6))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(2));
        mockMvc.perform(get(url).param("page", "1").param("size", "2"))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(3))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("순위 없음1"));
        mockMvc.perform(get(url).param("page", "2").param("size", "2"))
                .andExpect(jsonPath("$.details.items.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("순위 없음2"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("순위 없음3"));
        mockMvc.perform(get(url).param("page", "3").param("size", "2"))
                .andExpect(jsonPath("$.details.totalElements").value(6))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("categoryId 필터는 순위 없는 키워드에도 똑같이 적용된다")
    void filtersUnrankedKeywordsByCategory() throws Exception {
        long food = insertCategory("음식");
        long dessert = insertCategory("디저트");
        long mala = insertKeyword("마라탕");
        long tteokbokki = insertKeyword("떡볶이");
        long tanghulu = insertKeyword("탕후루");
        linkCategory(mala, food);
        linkCategory(tteokbokki, food);
        linkCategory(tanghulu, dessert);
        insertSnapshot(RankingType.TREND, mala, 1, "0.9000", null, LATEST);
        insertHistory(tteokbokki, LATEST, "0.4000");
        insertHistory(tanghulu, LATEST, "0.9900");

        mockMvc.perform(get(TREND_URL).param("categoryId", String.valueOf(food)))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tteokbokki))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(nullValue()));
    }

    @Test
    @DisplayName("순위 없는 키워드도 다른 유형의 최신 스냅샷에 붙은 뱃지와 trendLine 을 담는다")
    void unrankedKeywordCarriesBadgesAndTrendLine() throws Exception {
        long mala = insertKeyword("마라탕");
        insertBadge(insertSnapshot(RankingType.POTENTIAL, mala, 1, "0.6000", null, LATEST), BadgeType.POTENTIAL_NEW);
        insertHistory(mala, LATEST.minusDays(1), "0.5000");
        insertHistory(mala, LATEST, "0.6000");

        mockMvc.perform(get(TREND_URL))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[0].badges[0]").value("POTENTIAL_NEW"))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(2));
    }

    @Test
    @DisplayName("스냅샷이 하나도 없으면 snapshotAt=null 이고, 키워드를 가장 최근 지수 순으로 내려준다")
    void returnsUnrankedKeywordsWhenNoSnapshotAtAll() throws Exception {
        long low = insertKeyword("낮음");
        long high = insertKeyword("높음");
        insertHistory(low, LATEST, "0.2000");
        insertHistory(high, LATEST.minusDays(40), "0.1000");
        insertHistory(high, LATEST.minusDays(1), "0.7000");

        mockMvc.perform(get(TREND_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(high))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(70.0))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(1))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(low));
    }

    @Test
    @DisplayName("date 를 주면 그 날짜의 배치를 기준으로 순위와 순위 변화를 내려준다")
    void returnsRankingOfGivenDate() throws Exception {
        long mala = insertKeyword("마라탕");
        long tanghulu = insertKeyword("탕후루");
        insertSnapshot(RankingType.TREND, mala, 3, "0.5000", null, PREVIOUS.minusDays(1));
        insertSnapshot(RankingType.TREND, mala, 1, "0.6000", null, PREVIOUS);
        insertSnapshot(RankingType.TREND, tanghulu, 2, "0.4000", null, PREVIOUS);
        insertSnapshot(RankingType.TREND, tanghulu, 1, "0.9000", null, LATEST);

        mockMvc.perform(get(TREND_URL).param("date", "2026-07-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[0].rankChange").value(2))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(60.0))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tanghulu))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(2));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            // date,      snapshotAt,            prevDate,     nextDate
            "2026-07-22, 2026-07-21T09:00:00, NULL,       2026-07-23", // 배치 없는 날: 이전 가장 가까운 배치
            "2026-07-23, 2026-07-23T09:00:00, 2026-07-21, 2026-07-24",
            "2026-08-30, 2026-07-24T09:00:00, 2026-07-23, NULL",       // 미래: 최신 배치
            "NULL,       2026-07-24T09:00:00, 2026-07-23, NULL"})      // date 없음: 최신 배치
    @DisplayName("기준 배치는 그 날짜가 끝나기 전 가장 늦은 배치이고, 앞뒤로 배치가 있는 날짜를 함께 내려준다")
    void picksReferenceBatchWithPrevAndNextDate(String date, String snapshotAt, String prevDate, String nextDate)
            throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, LocalDateTime.of(2026, 7, 21, 9, 0));
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, PREVIOUS);
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, LATEST);

        var request = get(TREND_URL);
        if (date != null) {
            request.param("date", date);
        }
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(snapshotAt))
                .andExpect(jsonPath("$.details.prevDate").value(prevDate == null ? nullValue() : equalTo(prevDate)))
                .andExpect(jsonPath("$.details.nextDate").value(nextDate == null ? nullValue() : equalTo(nextDate)));
    }

    @Test
    @DisplayName("하루에 배치가 여러 번이면 그날 마지막 배치가 기준이고, prevDate·nextDate 는 다른 날짜다")
    void usesLastBatchOfDayAndSkipsSameDayForPrevNext() throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, LocalDateTime.of(2026, 7, 22, 23, 0));
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, LocalDateTime.of(2026, 7, 23, 0, 0));
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, LocalDateTime.of(2026, 7, 23, 23, 0));
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, LocalDateTime.of(2026, 7, 24, 0, 0));

        mockMvc.perform(get(TREND_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T23:00:00"))
                .andExpect(jsonPath("$.details.prevDate").value("2026-07-22"))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"));
    }

    @Test
    @DisplayName("date 를 주면 뱃지·trendLine·순위 없는 키워드의 지수도 그 배치 기준이다")
    void badgesAndTrendLineFollowReferenceBatch() throws Exception {
        long mala = insertKeyword("마라탕");
        long tanghulu = insertKeyword("탕후루");
        insertBadge(insertSnapshot(RankingType.TREND, mala, 1, "0.6000", null, PREVIOUS), BadgeType.TREND_NEW);
        insertBadge(insertSnapshot(RankingType.TREND, mala, 1, "0.7000", null, LATEST), BadgeType.STEADY);
        insertHistory(mala, PREVIOUS, "0.6000");
        insertHistory(mala, LATEST, "0.7000");
        insertHistory(tanghulu, PREVIOUS, "0.3000");
        insertHistory(tanghulu, LATEST, "0.9000");

        mockMvc.perform(get(TREND_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].badges.length()").value(1))
                .andExpect(jsonPath("$.details.items[0].badges[0]").value("TREND_NEW"))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(1))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].measuredAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tanghulu))
                .andExpect(jsonPath("$.details.items[1].trendScore").value(30.0));
    }

    @Test
    @DisplayName("첫 배치보다 이전 날짜면 snapshotAt=null 이고, 지수는 그 날짜까지의 측정값, nextDate 는 첫 배치 날짜다")
    void beforeFirstBatchActsAsNoSnapshot() throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, mala, 1, "0.9000", null, LATEST);
        insertHistory(mala, LocalDateTime.of(2026, 7, 20, 9, 0), "0.2000");
        insertHistory(mala, LATEST, "0.9000");

        mockMvc.perform(get(TREND_URL).param("date", "2026-07-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.prevDate").value(nullValue()))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(20.0))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(1))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].measuredAt").value("2026-07-20T09:00:00"));
        mockMvc.perform(get(RISING_URL).param("date", "2026-07-20"))
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"))
                .andExpect(jsonPath("$.details.items.length()").value(0));
    }

    @Test
    @DisplayName("POTENTIAL 도 date 의 배치를 기준으로 순위와 지수를 내려준다")
    void potentialFollowsReferenceBatch() throws Exception {
        long mala = insertKeyword("마라탕");
        long tanghulu = insertKeyword("탕후루");
        insertSnapshot(RankingType.POTENTIAL, mala, 1, "0.6100", null, PREVIOUS);
        insertSnapshot(RankingType.POTENTIAL, tanghulu, 1, "0.9000", null, LATEST);
        insertHistory(tanghulu, PREVIOUS, "0.3000");

        mockMvc.perform(get(POTENTIAL_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(mala))
                .andExpect(jsonPath("$.details.items[0].trendScore").value(61.0))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tanghulu))
                .andExpect(jsonPath("$.details.items[1].rankPosition").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].trendScore").value(30.0));
    }

    @Test
    @DisplayName("RISING 도 date 의 배치를 기준으로 순위 변화와 changeAmount 를 내려준다")
    void risingFollowsReferenceBatch() throws Exception {
        long dubai = insertKeyword("두바이 초콜릿");
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.RISING, dubai, 4, "0.5000", "10.00", PREVIOUS.minusDays(1));
        insertSnapshot(RankingType.RISING, dubai, 1, "0.9600", "76.00", PREVIOUS);
        insertSnapshot(RankingType.RISING, mala, 1, "0.8000", "50.00", LATEST);

        mockMvc.perform(get(RISING_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.prevDate").value("2026-07-22"))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"))
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(dubai))
                .andExpect(jsonPath("$.details.items[0].rankChange").value(3))
                .andExpect(jsonPath("$.details.items[0].changeAmount").value(76.0));
    }

    @Test
    @DisplayName("date 의 배치에 그 유형이 0건이면 이전 배치로 돌아가지 않는다")
    void referenceBatchWithoutTypeDoesNotFallBack() throws Exception {
        long mala = insertKeyword("마라탕");
        insertSnapshot(RankingType.RISING, mala, 1, "0.5000", null, PREVIOUS.minusDays(1));
        insertSnapshot(RankingType.TREND, mala, 1, "0.5000", null, PREVIOUS);

        mockMvc.perform(get(RISING_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.items.length()").value(0));
        mockMvc.perform(get(POTENTIAL_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.items[0].rankPosition").value(nullValue()));
    }

    @Test
    @DisplayName("date 를 주면 그 배치의 다른 유형 row 뱃지도 합쳐서 내려준다")
    void mergesBadgesOfAllTypesInReferenceBatch() throws Exception {
        long mala = insertKeyword("마라탕");
        insertBadge(insertSnapshot(RankingType.TREND, mala, 1, "0.6000", null, PREVIOUS), BadgeType.TREND_NEW);
        insertBadge(insertSnapshot(RankingType.RISING, mala, 1, "0.6000", null, PREVIOUS), BadgeType.RISING);
        insertBadge(insertSnapshot(RankingType.POTENTIAL, mala, 1, "0.6000", null, LATEST), BadgeType.POTENTIAL_NEW);

        mockMvc.perform(get(TREND_URL).param("date", "2026-07-23"))
                .andExpect(jsonPath("$.details.items[0].badges.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].badges[0]").value("TREND_NEW"))
                .andExpect(jsonPath("$.details.items[0].badges[1]").value("RISING"));
    }

    @Test
    @DisplayName("date 를 줘도 항목 수와 관계없이 SQL 개수가 일정하다 (N+1 없음)")
    void loadsWithoutNPlusOneForDate() throws Exception {
        for (int rank = 1; rank <= 10; rank++) {
            long keywordId = insertKeyword("키워드" + rank);
            insertBadge(insertSnapshot(RankingType.TREND, keywordId, rank, "0.5000", null, PREVIOUS),
                    BadgeType.STEADY);
            insertSnapshot(RankingType.TREND, keywordId, rank, "0.5000", null, PREVIOUS.minusDays(1));
            insertSnapshot(RankingType.TREND, keywordId, rank, "0.5000", null, LATEST);
            insertHistory(keywordId, PREVIOUS, "0.5000");
        }
        for (int i = 1; i <= 10; i++) {
            insertHistory(insertKeyword("순위 없음" + i), PREVIOUS, "0.4000");
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mockMvc.perform(get(TREND_URL).param("date", "2026-07-23")).andExpect(status().isOk());

        // 기준 시각, 목록, 개수, 직전 시각, 직전 순위, 뱃지, trendLine, prevDate, nextDate
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(9);
    }

    @Test
    @DisplayName("date 형식이 잘못되면 400 을 내려준다")
    void rejectsInvalidDate() throws Exception {
        mockMvc.perform(get(TREND_URL).param("date", "2026/07/23"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    private static RankingType typeOf(String url) {
        return url.equals(TREND_URL) ? RankingType.TREND : RankingType.POTENTIAL;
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
