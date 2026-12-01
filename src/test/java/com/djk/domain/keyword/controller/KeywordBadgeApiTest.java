package com.djk.domain.keyword.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.support.MySqlTestContainer;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
class KeywordBadgeApiTest {

    private static final String URL = "/api/v1/keywords/{keywordId}/badges";
    private static final LocalDateTime LATEST = LocalDateTime.of(2026, 7, 24, 9, 0);
    private static final LocalDateTime PREVIOUS = LocalDateTime.of(2026, 7, 23, 9, 0);
    private static final LocalDateTime AWARDED = LocalDateTime.of(2026, 7, 24, 9, 5);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM RANKING_SNAPSHOT_BADGE");
        jdbcTemplate.update("DELETE FROM RANKING_SNAPSHOT");
        jdbcTemplate.update("DELETE FROM KEYWORD");
    }

    @Test
    @DisplayName("유형별 최신 스냅샷 row 에 붙은 뱃지를 랭킹 유형·뱃지 순서로, 순위와 부여 시각과 함께 내려준다")
    void returnsBadgesOfLatestSnapshots() throws Exception {
        long keywordId = insertKeyword("두바이 초콜릿");
        long trend = insertSnapshot(RankingType.TREND, keywordId, 23, LATEST);
        insertBadge(trend, BadgeType.RISING);
        insertBadge(trend, BadgeType.TREND_NEW);
        long potential = insertSnapshot(RankingType.POTENTIAL, keywordId, 5, LATEST);
        insertBadge(potential, BadgeType.POTENTIAL_REENTER);

        mockMvc.perform(get(URL, keywordId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.message").value("뱃지를 조회하였습니다."))
                .andExpect(jsonPath("$.details.keywordId").value(keywordId))
                .andExpect(jsonPath("$.details.badges.length()").value(3))
                .andExpect(jsonPath("$.details.badges[0].badgeType").value("TREND_NEW"))
                .andExpect(jsonPath("$.details.badges[0].badgeName").value("신규 진입"))
                .andExpect(jsonPath("$.details.badges[0].rankingType").value("TREND"))
                .andExpect(jsonPath("$.details.badges[0].rankPosition").value(23))
                .andExpect(jsonPath("$.details.badges[0].awardedAt").value("2026-07-24T09:05:00"))
                .andExpect(jsonPath("$.details.badges[1].badgeType").value("RISING"))
                .andExpect(jsonPath("$.details.badges[1].badgeName").value("급상승"))
                .andExpect(jsonPath("$.details.badges[2].badgeType").value("POTENTIAL_REENTER"))
                .andExpect(jsonPath("$.details.badges[2].rankingType").value("POTENTIAL"))
                .andExpect(jsonPath("$.details.badges[2].rankPosition").value(5));
    }

    @Test
    @DisplayName("랭킹 유형마다 최신 시각이 달라도 각 유형의 최신 스냅샷 뱃지를 모두 내려준다")
    void returnsBadgesWhenLatestTimeDiffersByType() throws Exception {
        long keywordId = insertKeyword("두바이 초콜릿");
        // 전체 최댓값(LATEST) 하나로 고르면 RISING·POTENTIAL 뱃지가 빠진다.
        insertBadge(insertSnapshot(RankingType.TREND, keywordId, 1, LATEST), BadgeType.TREND_NEW);
        insertBadge(insertSnapshot(RankingType.RISING, keywordId, 2, LATEST.minusHours(1)), BadgeType.RISING);
        insertBadge(insertSnapshot(RankingType.POTENTIAL, keywordId, 3, PREVIOUS), BadgeType.POTENTIAL_NEW);

        mockMvc.perform(get(URL, keywordId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.badges.length()").value(3))
                .andExpect(jsonPath("$.details.badges[0].rankingType").value("TREND"))
                .andExpect(jsonPath("$.details.badges[1].rankingType").value("RISING"))
                .andExpect(jsonPath("$.details.badges[1].badgeType").value("RISING"))
                .andExpect(jsonPath("$.details.badges[2].rankingType").value("POTENTIAL"))
                .andExpect(jsonPath("$.details.badges[2].badgeType").value("POTENTIAL_NEW"));
    }

    @Test
    @DisplayName("직전 스냅샷에만 붙은 뱃지는 내려주지 않는다")
    void ignoresBadgesOfPreviousSnapshot() throws Exception {
        long keywordId = insertKeyword("마라탕");
        insertBadge(insertSnapshot(RankingType.TREND, keywordId, 3, PREVIOUS), BadgeType.TREND_NEW);
        insertSnapshot(RankingType.TREND, keywordId, 2, LATEST);

        mockMvc.perform(get(URL, keywordId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.badges.length()").value(0));
    }

    @Test
    @DisplayName("다른 키워드의 뱃지는 섞이지 않는다")
    void returnsOnlyBadgesOfTheKeyword() throws Exception {
        long keywordId = insertKeyword("마라탕");
        long other = insertKeyword("탕후루");
        insertSnapshot(RankingType.TREND, keywordId, 1, LATEST);
        insertBadge(insertSnapshot(RankingType.TREND, other, 2, LATEST), BadgeType.STEADY);

        mockMvc.perform(get(URL, keywordId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.badges.length()").value(0));
    }

    @Test
    @DisplayName("어느 랭킹에도 없는 키워드는 200 과 빈 배열을 내려준다")
    void returnsEmptyWhenNotRanked() throws Exception {
        long keywordId = insertKeyword("마라탕");

        mockMvc.perform(get(URL, keywordId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.keywordId").value(keywordId))
                .andExpect(jsonPath("$.details.badges.length()").value(0));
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
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("keywordId 가 1 이상의 숫자가 아니면 400 을 내려준다")
    void rejectsInvalidKeywordId(String keywordId) throws Exception {
        mockMvc.perform(get(URL, keywordId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    private long insertKeyword(String name) {
        jdbcTemplate.update("INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)",
                name, LocalDateTime.of(2026, 7, 1, 0, 0));
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    private long insertSnapshot(RankingType rankingType, long keywordId, int rank, LocalDateTime snapshotAt) {
        jdbcTemplate.update(
                "INSERT INTO RANKING_SNAPSHOT (ranking_type, keyword_id, rank_position, trend_score, snapshot_at)"
                        + " VALUES (?, ?, ?, ?, ?)",
                rankingType.name(), keywordId, rank, new BigDecimal("0.5000"), snapshotAt);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM RANKING_SNAPSHOT WHERE ranking_type = ? AND keyword_id = ? AND snapshot_at = ?",
                Long.class, rankingType.name(), keywordId, snapshotAt);
    }

    private void insertBadge(long snapshotId, BadgeType badgeType) {
        jdbcTemplate.update(
                "INSERT INTO RANKING_SNAPSHOT_BADGE (ranking_snapshot_id, badge_type, awarded_at) VALUES (?, ?, ?)",
                snapshotId, badgeType.name(), AWARDED);
    }
}
