package com.djk.domain.keyword.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.djk.domain.keyword.entity.KeywordForecast;
import com.djk.support.MySqlTestContainer;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(MySqlTestContainer.class)
class KeywordForecastRepositoryTest {

    private static final LocalDateTime OLD_BATCH = LocalDateTime.of(2026, 7, 23, 9, 0);
    private static final LocalDateTime LATEST_BATCH = LocalDateTime.of(2026, 7, 24, 9, 0);

    @Autowired
    private KeywordForecastRepository keywordForecastRepository;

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
        jdbcTemplate.update("DELETE FROM KEYWORD");
    }

    @Nested
    @DisplayName("한 배치의 예측 조회")
    class FindBatchForecast {

        @Test
        @DisplayName("지정한 forecasted_at 의 예측만 target_at 오름차순으로 돌려준다")
        void returnsOnlyGivenBatchOrderedByTargetAt() {
            insertForecast(keywordId, OLD_BATCH, 1, "0.5000");
            insertForecast(keywordId, OLD_BATCH, 2, "0.5100");
            insertForecast(keywordId, LATEST_BATCH, 3, "0.9900");
            insertForecast(keywordId, LATEST_BATCH, 1, "0.9700");
            insertForecast(keywordId, LATEST_BATCH, 2, "0.9800");

            List<KeywordForecast> forecasts = findBatch(keywordId, LATEST_BATCH);

            assertThat(forecasts).extracting(KeywordForecast::getForecastedAt).containsOnly(LATEST_BATCH);
            assertThat(forecasts).extracting(KeywordForecast::getTargetAt).containsExactly(
                    LocalDateTime.of(2026, 7, 25, 9, 0),
                    LocalDateTime.of(2026, 7, 26, 9, 0),
                    LocalDateTime.of(2026, 7, 27, 9, 0));
            assertThat(forecasts).extracting(KeywordForecast::getPredictedScore).containsExactly(
                    new BigDecimal("0.9700"), new BigDecimal("0.9800"), new BigDecimal("0.9900"));
        }

        @Test
        @DisplayName("horizon, score_low, score_high 도 매핑한다. 예측 구간은 비어 있을 수 있다")
        void mapsHorizonAndInterval() {
            jdbcTemplate.update("""
                            INSERT INTO KEYWORD_FORECAST
                                (keyword_id, forecasted_at, target_at, horizon, predicted_score, score_low, score_high)
                            VALUES (?, ?, ?, 1, 0.9700, 0.9100, 0.9900),
                                   (?, ?, ?, 2, 0.9800, NULL, NULL)""",
                    keywordId, LATEST_BATCH, LATEST_BATCH.plusDays(1),
                    keywordId, LATEST_BATCH, LATEST_BATCH.plusDays(2));

            List<KeywordForecast> forecasts = findBatch(keywordId, LATEST_BATCH);

            assertThat(forecasts.get(0).getHorizon()).isEqualTo(1);
            assertThat(forecasts.get(0).getScoreLow()).isEqualByComparingTo("0.91");
            assertThat(forecasts.get(0).getScoreHigh()).isEqualByComparingTo("0.99");
            assertThat(forecasts.get(1).getHorizon()).isEqualTo(2);
            assertThat(forecasts.get(1).getScoreLow()).isNull();
            assertThat(forecasts.get(1).getScoreHigh()).isNull();
        }

        @Test
        @DisplayName("다른 키워드의 예측은 섞이지 않는다")
        void ignoresOtherKeywords() {
            long other = insertKeyword("피스타치오");
            insertForecast(keywordId, LATEST_BATCH, 1, "0.5000");
            insertForecast(other, LATEST_BATCH, 2, "0.9000");

            assertThat(findBatch(keywordId, LATEST_BATCH))
                    .extracting(KeywordForecast::getPredictedScore).containsExactly(new BigDecimal("0.5000"));
        }

        @Test
        @DisplayName("그 배치에 이 키워드의 예측이 없으면 빈 목록이다 (이전 배치로 돌아가지 않는다)")
        void returnsEmptyWhenBatchHasNoForecast() {
            insertForecast(keywordId, OLD_BATCH, 1, "0.5000");

            assertThat(findBatch(keywordId, LATEST_BATCH)).isEmpty();
        }

        @Test
        @DisplayName("DATETIME 은 JVM 시간대(테스트는 UTC)와 상관없이 저장된 벽시계 값 그대로 읽힌다")
        void readsDatetimeAsWallClock() {
            insertForecast(keywordId, LATEST_BATCH, 1, "0.9700");

            KeywordForecast forecast = findBatch(keywordId, LATEST_BATCH).get(0);

            assertThat(forecast.getForecastedAt()).isEqualTo(LATEST_BATCH);
            assertThat(forecast.getTargetAt()).isEqualTo(LocalDateTime.of(2026, 7, 25, 9, 0));
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT DATE_FORMAT(target_at, '%Y-%m-%d %H:%i:%s') FROM KEYWORD_FORECAST", String.class))
                    .isEqualTo("2026-07-25 09:00:00");
        }
    }

    @Nested
    @DisplayName("스키마 제약")
    class SchemaConstraints {

        @Test
        @DisplayName("같은 (keyword_id, forecasted_at, target_at) 를 두 번 넣으면 실패한다")
        void rejectsDuplicateTarget() {
            insertForecast(keywordId, LATEST_BATCH, 1, "0.9000");

            assertThatThrownBy(() -> insertForecast(keywordId, LATEST_BATCH, 1, "0.8000"))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        @Test
        @DisplayName("forecasted_at 이 다르면 같은 target_at 예측을 누적해서 넣을 수 있다")
        void keepsForecastsOfEachBatch() {
            insertForecast(keywordId, OLD_BATCH, 2, "0.9000");
            insertForecast(keywordId, LATEST_BATCH, 1, "0.8000");

            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM KEYWORD_FORECAST", Integer.class))
                    .isEqualTo(2);
        }
    }

    private List<KeywordForecast> findBatch(long keywordId, LocalDateTime forecastedAt) {
        return keywordForecastRepository.findByKeywordIdAndForecastedAtOrderByTargetAtAsc(keywordId, forecastedAt);
    }

    private long insertKeyword(String name) {
        jdbcTemplate.update("INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)",
                name, LocalDateTime.of(2026, 7, 1, 0, 0));
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    /** target_at = forecasted_at + horizon 일. */
    private void insertForecast(long keywordId, LocalDateTime forecastedAt, int horizon, String score) {
        jdbcTemplate.update("""
                        INSERT INTO KEYWORD_FORECAST (keyword_id, forecasted_at, target_at, horizon, predicted_score)
                        VALUES (?, ?, ?, ?, ?)""",
                keywordId, forecastedAt, forecastedAt.plusDays(horizon), horizon, new BigDecimal(score));
    }
}
