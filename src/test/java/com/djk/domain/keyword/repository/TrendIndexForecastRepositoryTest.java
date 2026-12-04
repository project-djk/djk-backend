package com.djk.domain.keyword.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.djk.domain.keyword.entity.TrendIndexForecast;
import com.djk.support.MySqlTestContainer;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(MySqlTestContainer.class)
class TrendIndexForecastRepositoryTest {

    private static final LocalDateTime OLD_BATCH = LocalDateTime.of(2026, 7, 23, 9, 0);
    private static final LocalDateTime LATEST_BATCH = LocalDateTime.of(2026, 7, 24, 9, 0);

    @Autowired
    private TrendIndexForecastRepository trendIndexForecastRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long keywordId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM TREND_INDEX_FORECAST");
        jdbcTemplate.update("DELETE FROM KEYWORD");
        keywordId = insertKeyword("두바이 초콜릿");
    }

    @Nested
    @DisplayName("최신 예측 조회")
    class FindLatestForecast {

        @Test
        @DisplayName("forecasted_at 이 여러 개면 가장 최근 예측만 target_at 오름차순으로 돌려준다")
        void returnsOnlyLatestBatchOrderedByTargetAt() {
            insertForecast(keywordId, OLD_BATCH, LocalDateTime.of(2026, 7, 24, 9, 0), "0.5000");
            insertForecast(keywordId, OLD_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.5100");
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 27, 9, 0), "0.9900");
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9700");
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 26, 9, 0), "0.9800");

            List<TrendIndexForecast> forecasts = trendIndexForecastRepository.findLatestForecast(keywordId);

            assertThat(forecasts).extracting(TrendIndexForecast::getForecastedAt).containsOnly(LATEST_BATCH);
            assertThat(forecasts).extracting(TrendIndexForecast::getTargetAt).containsExactly(
                    LocalDateTime.of(2026, 7, 25, 9, 0),
                    LocalDateTime.of(2026, 7, 26, 9, 0),
                    LocalDateTime.of(2026, 7, 27, 9, 0));
            assertThat(forecasts).extracting(TrendIndexForecast::getPredictedScore).containsExactly(
                    new BigDecimal("0.9700"), new BigDecimal("0.9800"), new BigDecimal("0.9900"));
        }

        @Test
        @DisplayName("최신 forecasted_at 은 키워드마다 따로 본다")
        void latestBatchIsPerKeyword() {
            long other = insertKeyword("피스타치오");
            insertForecast(keywordId, OLD_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.5000");
            insertForecast(other, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9000");

            List<TrendIndexForecast> forecasts = trendIndexForecastRepository.findLatestForecast(keywordId);

            assertThat(forecasts).extracting(TrendIndexForecast::getForecastedAt).containsExactly(OLD_BATCH);
        }

        @Test
        @DisplayName("예측이 없으면 빈 목록이다")
        void returnsEmptyWhenNoForecast() {
            assertThat(trendIndexForecastRepository.findLatestForecast(keywordId)).isEmpty();
        }

        @Test
        @DisplayName("DATETIME 은 JVM 시간대(테스트는 UTC)와 상관없이 저장된 벽시계 값 그대로 읽힌다")
        void readsDatetimeAsWallClock() {
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9700");

            TrendIndexForecast forecast = trendIndexForecastRepository.findLatestForecast(keywordId).get(0);

            assertThat(forecast.getForecastedAt()).isEqualTo(LATEST_BATCH);
            assertThat(forecast.getTargetAt()).isEqualTo(LocalDateTime.of(2026, 7, 25, 9, 0));
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT DATE_FORMAT(target_at, '%Y-%m-%d %H:%i:%s') FROM TREND_INDEX_FORECAST", String.class))
                    .isEqualTo("2026-07-25 09:00:00");
        }
    }

    @Nested
    @DisplayName("스키마 제약")
    class SchemaConstraints {

        @Test
        @DisplayName("predicted_score 가 0~1 밖이면 CHECK 위반으로 INSERT 가 실패한다")
        void rejectsScoreOutOfRange() {
            assertThatThrownBy(() ->
                    insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "1.5000"))
                    .isInstanceOf(DataAccessException.class)
                    .hasMessageContaining("ck_tf_score");
        }

        @Test
        @DisplayName("같은 (keyword_id, forecasted_at, target_at) 를 두 번 넣으면 실패한다")
        void rejectsDuplicateTarget() {
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9000");

            assertThatThrownBy(() ->
                    insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.8000"))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        @DisplayName("forecasted_at 이 다르면 같은 target_at 예측을 누적해서 넣을 수 있다")
        void keepsForecastsOfEachBatch() {
            insertForecast(keywordId, OLD_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9000");
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.8000");

            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM TREND_INDEX_FORECAST", Integer.class))
                    .isEqualTo(2);
        }

        @Test
        @DisplayName("키워드를 지우면 예측도 함께 지워진다")
        void cascadesOnKeywordDelete() {
            insertForecast(keywordId, LATEST_BATCH, LocalDateTime.of(2026, 7, 25, 9, 0), "0.9000");

            jdbcTemplate.update("DELETE FROM KEYWORD WHERE id = ?", keywordId);

            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM TREND_INDEX_FORECAST", Integer.class))
                    .isZero();
        }
    }

    private long insertKeyword(String name) {
        jdbcTemplate.update("INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)",
                name, LocalDateTime.of(2026, 7, 1, 0, 0));
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    private void insertForecast(long keywordId, LocalDateTime forecastedAt, LocalDateTime targetAt, String score) {
        jdbcTemplate.update("""
                        INSERT INTO TREND_INDEX_FORECAST (keyword_id, forecasted_at, target_at, predicted_score, model_name)
                        VALUES (?, ?, ?, ?, 'lightgbm-v1')""",
                keywordId, forecastedAt, targetAt, new BigDecimal(score));
    }
}
