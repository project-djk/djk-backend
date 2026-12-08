package com.djk.domain.ranking.dto;

import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.ranking.entity.RankingSnapshot;
import java.math.BigDecimal;

/**
 * 랭킹 목록의 키워드 하나. 순위 없는 키워드(기준 배치의 그 유형 스냅샷에 row 가 없는 키워드)도 담는다.
 *
 * @param snapshot          기준 배치의 그 유형 스냅샷 row. 순위 없는 키워드면 null
 * @param latestTrendScore  snapshot_at 이전 가장 최근 TREND_INDEX_HISTORY 의 지수 (0~1). 이력이 없으면 null.
 *                          순위 있는 키워드는 쓰지 않으므로 null 일 수 있다
 */
public record RankingRow(Keyword keyword, RankingSnapshot snapshot, BigDecimal latestTrendScore) {

    public static RankingRow ranked(RankingSnapshot snapshot) {
        return new RankingRow(snapshot.getKeyword(), snapshot, null);
    }

    public boolean isRanked() {
        return snapshot != null;
    }

    /** 순위 있는 키워드는 스냅샷 row 의 지수, 순위 없는 키워드는 기준 시각까지의 최신 이력 지수. 0~1, 없으면 null. */
    public BigDecimal trendScore() {
        return isRanked() ? snapshot.getTrendScore() : latestTrendScore;
    }
}
