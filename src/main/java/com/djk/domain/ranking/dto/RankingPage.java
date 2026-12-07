package com.djk.domain.ranking.dto;

import com.djk.domain.keyword.dto.RankEntry;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingType;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 최신 배치에서 한 랭킹 유형의 스냅샷 한 페이지. 점수는 DB 스케일(0~1) 그대로다.
 *
 * @param snapshotAt 최신 배치 시각. 그 유형이 0건이어도 값이 있고, 스냅샷이 하나도 없으면 null
 */
public record RankingPage(RankingType rankingType, LocalDateTime snapshotAt, int page, int size, long totalElements,
                          List<Hit> hits) {

    public static RankingPage empty(RankingCondition condition) {
        return new RankingPage(condition.rankingType(), null, condition.page(), condition.size(), 0, List.of());
    }

    /**
     * @param entry     스냅샷 row 와 순위 변화
     * @param badges    최신 TREND·POTENTIAL·RISING 스냅샷 row 에 붙은 뱃지 (중복 없음, enum 순서)
     * @param trendLine 기간 안의 트렌드 지수 이력 (측정 시각 순)
     */
    public record Hit(RankEntry entry, List<BadgeType> badges, List<TrendIndexHistory> trendLine) {
    }
}
