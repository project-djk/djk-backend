package com.djk.domain.ranking.dto;

import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** TREND·POTENTIAL 랭킹 응답. RISING 은 changeAmount 가 더 있는 {@link RisingRankingResponse} 를 쓴다. */
public record RankingResponse(
        @Schema(example = "TREND") RankingType rankingType,
        @Schema(description = "어느 집계의 결과인지. 최신 배치 시각이며 그 유형이 0건이어도 값이 있다 (KST, 오프셋 없음). 스냅샷이 하나도 없으면 null",
                example = "2026-07-24T09:00:00", nullable = true)
        LocalDateTime snapshotAt,
        @Schema(description = "페이지 번호 (0부터)", example = "0") int page,
        @Schema(description = "페이지 크기", example = "100") int size,
        @Schema(description = "조건에 맞는 전체 항목 수", example = "100") long totalElements,
        @Schema(description = "순위 순. 없으면 빈 배열") List<Item> items) {

    @Schema(name = "RankingItem")
    public record Item(
            @Schema(description = "전체 랭킹에서의 순위. categoryId 로 걸러도 그대로다", example = "5") int rankPosition,
            @Schema(description = "직전 스냅샷 순위 - 현재 순위. 양수가 상승. 직전 스냅샷에 없었으면 null",
                    example = "-2", nullable = true)
            Integer rankChange,
            @Schema(example = "12") Long keywordId,
            @Schema(example = "마라탕") String keywordName,
            @Schema(description = "트렌드 지수 (0~100, 반올림하지 않음)", example = "82.0") BigDecimal trendScore,
            @Schema(description = "최신 TREND·POTENTIAL·RISING 스냅샷 row 에 붙은 뱃지 (중복 없음)", example = "[\"TREND_NEW\"]")
            List<BadgeType> badges,
            @Schema(description = "snapshotAt - period < measuredAt <= snapshotAt (시작 시각 미포함) 의 트렌드 지수. 하루 단위 데이터면 7D 에 7개 (측정 시각 순, 스파크라인용)")
            List<TrendPoint> trendLine) {

        static Item from(RankingPage.Hit hit) {
            RankingSnapshot snapshot = hit.entry().snapshot();
            return new Item(
                    snapshot.getRankPosition(),
                    hit.entry().rankChange(),
                    snapshot.getKeyword().getId(),
                    snapshot.getKeyword().getKeywordName(),
                    toScore100(snapshot.getTrendScore()),
                    hit.badges(),
                    TrendPoint.listOf(hit.trendLine()));
        }
    }

    @Schema(name = "RankingTrendPoint")
    public record TrendPoint(
            @Schema(description = "측정 시각 (KST, 오프셋 없음)", example = "2026-07-24T09:00:00") LocalDateTime measuredAt,
            @Schema(description = "트렌드 지수 (0~100, 반올림하지 않음)", example = "82.0") BigDecimal trendScore) {

        static List<TrendPoint> listOf(List<TrendIndexHistory> histories) {
            return histories.stream()
                    .map(history -> new TrendPoint(history.getMeasuredAt(), toScore100(history.getTrendScore())))
                    .toList();
        }
    }

    public static RankingResponse from(RankingPage page) {
        return new RankingResponse(
                page.rankingType(),
                page.snapshotAt(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.hits().stream().map(Item::from).toList());
    }

    /** 0~1 → 0~100. 랭킹 API 의 점수 환산은 여기 한 곳에서만 한다. */
    static BigDecimal toScore100(BigDecimal score) {
        return score.movePointRight(2);
    }
}
