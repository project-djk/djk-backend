package com.djk.domain.keyword.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.support.MySqlTestContainer;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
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

@SpringBootTest
@AutoConfigureMockMvc
@Import(MySqlTestContainer.class)
class KeywordTrendIndexApiTest {

    private static final String URL = "/api/v1/keywords/{keywordId}/trend-index";
    /** 키워드의 가장 최근 측정 시각. history 기간은 여기서 거꾸로 센다. */
    private static final LocalDateTime LATEST_MEASURED = LocalDateTime.of(2026, 7, 24, 9, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long keywordId;

    @BeforeEach
    void setUp() {
        cleanUp();
        keywordId = insertKeyword("두바이 초콜릿");
    }

    /**
     * KEYWORD_FORECAST 의 FK 에는 ON DELETE CASCADE 가 없다. 예측 row 를 남기면
     * 같은 컨테이너를 쓰는 다른 테스트의 DELETE FROM KEYWORD 가 FK 위반으로 실패한다.
     */
    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM KEYWORD_FORECAST");
        jdbcTemplate.update("DELETE FROM RANKING_SNAPSHOT");
        jdbcTemplate.update("DELETE FROM TREND_INDEX_HISTORY");
        jdbcTemplate.update("DELETE FROM KEYWORD");
    }

    @Nested
    @DisplayName("history")
    class History {

        @Test
        @DisplayName("기본 기간은 14D 이고, 최근 측정 시각 - 14일 < measured_at <= 최근 측정 시각 을 오름차순으로, 지수는 100점으로 환산해 내려준다")
        void returnsDefault14DaysAscending() throws Exception {
            insertHistory(keywordId, LATEST_MEASURED.minusDays(14), "0.1000", null);
            insertHistory(keywordId, LATEST_MEASURED.minusDays(13), "0.2000", "0.00");
            insertHistory(keywordId, LATEST_MEASURED, "0.9600", "4.50");
            insertHistory(keywordId, LATEST_MEASURED.minusDays(1), "0.9187", null);

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isSuccess").value(true))
                    .andExpect(jsonPath("$.message").value("트렌드 지수 그래프 데이터를 조회하였습니다."))
                    .andExpect(jsonPath("$.details.keywordId").value(keywordId))
                    .andExpect(jsonPath("$.details.keywordName").value("두바이 초콜릿"))
                    .andExpect(jsonPath("$.details.period").value("14D"))
                    .andExpect(jsonPath("$.details.history.length()").value(3))
                    .andExpect(jsonPath("$.details.history[0].measuredAt").value("2026-07-11T09:00:00"))
                    .andExpect(jsonPath("$.details.history[0].trendScore").value(20.0))
                    .andExpect(jsonPath("$.details.history[0].changeRate").value(0.0))
                    .andExpect(jsonPath("$.details.history[1].measuredAt").value("2026-07-23T09:00:00"))
                    .andExpect(jsonPath("$.details.history[1].trendScore").value(91.87))
                    .andExpect(jsonPath("$.details.history[1].changeRate").value(nullValue()))
                    .andExpect(jsonPath("$.details.history[2].measuredAt").value("2026-07-24T09:00:00"))
                    .andExpect(jsonPath("$.details.history[2].trendScore").value(96.0))
                    .andExpect(jsonPath("$.details.history[2].changeRate").value(4.5));
        }

        @Test
        @DisplayName("하루 단위 데이터면 14D 는 정확히 14개다 (시작 시각 미포함, 끝 시각 포함)")
        void returnsExactly14DailyPoints() throws Exception {
            for (int daysAgo = 0; daysAgo <= 20; daysAgo++) {
                insertHistory(keywordId, LATEST_MEASURED.minusDays(daysAgo), "0.5000", null);
            }

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(jsonPath("$.details.history.length()").value(14))
                    .andExpect(jsonPath("$.details.history[0].measuredAt").value("2026-07-11T09:00:00"))
                    .andExpect(jsonPath("$.details.history[13].measuredAt").value("2026-07-24T09:00:00"));
        }

        @Test
        @DisplayName("period 로 기간을 바꾼다")
        void appliesPeriod() throws Exception {
            insertHistory(keywordId, LATEST_MEASURED.minusDays(7), "0.1000", null);
            insertHistory(keywordId, LATEST_MEASURED.minusDays(6), "0.2000", null);
            insertHistory(keywordId, LATEST_MEASURED, "0.3000", null);

            mockMvc.perform(get(URL, keywordId).param("period", "7D"))
                    .andExpect(jsonPath("$.details.period").value("7D"))
                    .andExpect(jsonPath("$.details.history.length()").value(2))
                    .andExpect(jsonPath("$.details.history[0].trendScore").value(20.0));
        }

        @Test
        @DisplayName("다른 키워드의 이력은 섞이지 않는다")
        void ignoresOtherKeywords() throws Exception {
            long other = insertKeyword("피스타치오");
            insertHistory(other, LATEST_MEASURED.plusDays(10), "0.5000", null);
            insertHistory(keywordId, LATEST_MEASURED, "0.3000", null);

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(jsonPath("$.details.history.length()").value(1))
                    .andExpect(jsonPath("$.details.history[0].measuredAt").value("2026-07-24T09:00:00"));
        }

        @Test
        @DisplayName("이력이 없으면 history 는 빈 배열이다")
        void returnsEmptyHistory() throws Exception {
            mockMvc.perform(get(URL, keywordId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.history.length()").value(0));
        }
    }

    @Nested
    @DisplayName("forecast")
    class Forecast {

        @Test
        @DisplayName("최신 배치(snapshot_at)의 예측만 target_at 오름차순으로, measuredAt 에 target_at 을 담아 100점으로 환산한다")
        void returnsLatestBatchForecastAscending() throws Exception {
            insertSnapshot(keywordId, LATEST_MEASURED);
            LocalDateTime oldBatch = LocalDateTime.of(2026, 7, 23, 9, 0);
            insertForecast(keywordId, oldBatch, LocalDateTime.of(2026, 7, 25, 9, 0), "0.5000");
            insertForecast(keywordId, oldBatch, LocalDateTime.of(2026, 7, 28, 9, 0), "0.5100");
            insertForecast(keywordId, LATEST_MEASURED, LocalDateTime.of(2026, 7, 26, 9, 0), "0.9900");
            insertForecast(keywordId, LATEST_MEASURED, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9712");

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.forecast.length()").value(2))
                    .andExpect(jsonPath("$.details.forecast[0].measuredAt").value("2026-07-25T09:00:00"))
                    .andExpect(jsonPath("$.details.forecast[0].trendScore").value(97.12))
                    .andExpect(jsonPath("$.details.forecast[1].measuredAt").value("2026-07-26T09:00:00"))
                    .andExpect(jsonPath("$.details.forecast[1].trendScore").value(99.0));
        }

        @Test
        @DisplayName("최신 배치가 이 키워드를 예측하지 않았으면 이전 배치의 예측을 쓰지 않고 빈 배열이다")
        void doesNotFallBackToOlderForecastBatch() throws Exception {
            insertSnapshot(insertKeyword("피스타치오"), LATEST_MEASURED);
            LocalDateTime oldBatch = LocalDateTime.of(2026, 7, 23, 9, 0);
            insertForecast(keywordId, oldBatch, LocalDateTime.of(2026, 7, 24, 9, 0), "0.5000");

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.forecast.length()").value(0));
        }

        @Test
        @DisplayName("forecasted_at 은 최신 배치의 snapshot_at 과 정확히 같아야 한다")
        void requiresForecastedAtEqualToSnapshotAt() throws Exception {
            insertSnapshot(keywordId, LATEST_MEASURED);
            insertForecast(keywordId, LATEST_MEASURED.plusSeconds(1), LocalDateTime.of(2026, 7, 25, 9, 0), "0.9000");

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(jsonPath("$.details.forecast.length()").value(0));
        }

        @Test
        @DisplayName("랭킹 스냅샷이 하나도 없으면 예측이 있어도 빈 배열이다")
        void returnsEmptyWhenNoBatch() throws Exception {
            insertForecast(keywordId, LATEST_MEASURED, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9000");

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.forecast.length()").value(0));
        }

        @Test
        @DisplayName("예측이 없으면 forecast 는 빈 배열이고 에러가 아니다")
        void returnsEmptyWhenNoForecast() throws Exception {
            insertHistory(keywordId, LATEST_MEASURED, "0.3000", null);

            mockMvc.perform(get(URL, keywordId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.forecast.length()").value(0));
        }

        @Test
        @DisplayName("forecast=false 면 예측이 있어도 빈 배열이다")
        void omitsForecastWhenDisabled() throws Exception {
            insertSnapshot(keywordId, LATEST_MEASURED);
            insertHistory(keywordId, LATEST_MEASURED, "0.3000", null);
            insertForecast(keywordId, LATEST_MEASURED, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9900");

            mockMvc.perform(get(URL, keywordId).param("forecast", "false"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.details.history.length()").value(1))
                    .andExpect(jsonPath("$.details.forecast.length()").value(0));
        }
    }

    @Test
    @DisplayName("없는 키워드면 404 를 내려준다")
    void returns404WhenKeywordNotFound() throws Exception {
        mockMvc.perform(get(URL, 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.message").value("해당 키워드를 찾을 수 없습니다."))
                .andExpect(jsonPath("$.details").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"period=1D", "period=14d", "forecast=maybe"})
    @DisplayName("period 가 7D/14D/30D/90D 가 아니거나 forecast 가 boolean 이 아니면 400 을 내려준다")
    void rejectsInvalidParameters(String query) throws Exception {
        String[] pair = query.split("=");
        mockMvc.perform(get(URL, keywordId).param(pair[0], pair[1]))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @Test
    @DisplayName("keywordId 가 1 미만이면 400 을 내려준다")
    void rejectsInvalidKeywordId() throws Exception {
        mockMvc.perform(get(URL, 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    private long insertKeyword(String name) {
        jdbcTemplate.update("INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)",
                name, LocalDateTime.of(2026, 7, 1, 0, 0));
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    private void insertHistory(long keywordId, LocalDateTime measuredAt, String score, String changeRate) {
        jdbcTemplate.update(
                "INSERT INTO TREND_INDEX_HISTORY (keyword_id, measured_at, trend_score, change_rate) VALUES (?, ?, ?, ?)",
                keywordId, measuredAt, new BigDecimal(score), changeRate == null ? null : new BigDecimal(changeRate));
    }

    /** 최신 배치를 만든다. 한 배치는 랭킹 스냅샷과 예측을 같은 snapshot_at(= forecasted_at)으로 저장한다. */
    private void insertSnapshot(long keywordId, LocalDateTime snapshotAt) {
        jdbcTemplate.update(
                "INSERT INTO RANKING_SNAPSHOT (ranking_type, keyword_id, rank_position, trend_score, snapshot_at)"
                        + " VALUES ('TREND', ?, 1, 0.5000, ?)",
                keywordId, snapshotAt);
    }

    private void insertForecast(long keywordId, LocalDateTime forecastedAt, LocalDateTime targetAt, String score) {
        jdbcTemplate.update("""
                        INSERT INTO KEYWORD_FORECAST (keyword_id, forecasted_at, target_at, horizon, predicted_score)
                        VALUES (?, ?, ?, ?, ?)""",
                keywordId, forecastedAt, targetAt,
                Duration.between(forecastedAt, targetAt).toDays(), new BigDecimal(score));
    }
}
