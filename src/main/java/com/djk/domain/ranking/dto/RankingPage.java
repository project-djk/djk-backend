package com.djk.domain.ranking.dto;

import com.djk.domain.keyword.dto.RankEntry;
import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 기준 배치(최신 배치 또는 date 로 고른 배치) 기준 한 랭킹 유형의 한 페이지. TREND·POTENTIAL 은 순위 없는 키워드도 담는다.
 * 점수는 DB 스케일(0~1) 그대로다.
 *
 * @param snapshotAt 기준 배치 시각. 그 유형이 0건이어도 값이 있고, 기준 배치가 없으면 null
 * @param prevDate   기준 배치보다 이전 날짜 가운데 배치가 있는 가장 늦은 날짜. 없으면 null
 * @param nextDate   기준 배치보다 이후 날짜 가운데 배치가 있는 가장 이른 날짜. 없으면 null
 */
public record RankingPage(RankingType rankingType, LocalDateTime snapshotAt, LocalDate prevDate, LocalDate nextDate,
                          int page, int size, long totalElements, List<Hit> hits) {

    public static RankingPage of(RankingCondition condition, ReferenceBatch batch, long totalElements,
                                 List<Hit> hits) {
        return new RankingPage(condition.rankingType(), batch.snapshotAt(), batch.prevDate(), batch.nextDate(),
                condition.page(), condition.size(), totalElements, hits);
    }

    public static RankingPage empty(RankingCondition condition, ReferenceBatch batch) {
        return of(condition, batch, 0, List.of());
    }

    /**
     * @param entry      스냅샷 row 와 순위 변화. 순위 없는 키워드면 null
     * @param trendScore 순위 있으면 스냅샷 row 의 지수, 없으면 이력 기준 시각까지의 가장 최근 이력 지수. 이력도 없으면 null
     * @param badges     기준 배치의 TREND·POTENTIAL·RISING 스냅샷 row 에 붙은 뱃지 (중복 없음, enum 순서)
     * @param trendLine  기간 안의 트렌드 지수 이력 (측정 시각 순)
     */
    public record Hit(Keyword keyword, RankEntry entry, BigDecimal trendScore, List<BadgeType> badges,
                      List<TrendIndexHistory> trendLine) {
    }
}
