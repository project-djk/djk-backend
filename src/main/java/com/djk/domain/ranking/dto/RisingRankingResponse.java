package com.djk.domain.ranking.dto;

import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** RISING 랭킹 응답. {@link RankingResponse} 와 같고 항목에 changeAmount 가 더 있다. */
public record RisingRankingResponse(
        @Schema(example = "RISING") RankingType rankingType,
        @Schema(description = "어느 집계의 결과인지 (KST, 오프셋 없음). 스냅샷이 없으면 null",
                example = "2026-07-24T09:00:00", nullable = true)
        LocalDateTime snapshotAt,
        @Schema(description = "페이지 번호 (0부터)", example = "0") int page,
        @Schema(description = "페이지 크기", example = "100") int size,
        @Schema(description = "조건에 맞는 전체 항목 수", example = "42") long totalElements,
        @Schema(description = "순위 순. 없으면 빈 배열") List<Item> items) {

    @Schema(name = "RisingRankingItem")
    public record Item(
            @Schema(description = "전체 랭킹에서의 순위. categoryId 로 걸러도 그대로다", example = "1") int rankPosition,
            @Schema(description = "직전 스냅샷 순위 - 현재 순위. 양수가 상승. 직전 스냅샷에 없었으면 null",
                    example = "17", nullable = true)
            Integer rankChange,
            @Schema(description = "지수/순위 변화량 (RANKING_SNAPSHOT.change_amount, 환산하지 않음). 값이 없으면 null",
                    example = "76.0", nullable = true)
            BigDecimal changeAmount,
            @Schema(example = "40") Long keywordId,
            @Schema(example = "두바이 초콜릿") String keywordName,
            @Schema(description = "트렌드 지수 (0~100, 반올림하지 않음)", example = "96.0") BigDecimal trendScore,
            @Schema(description = "최신 TREND·POTENTIAL·RISING 스냅샷 row 에 붙은 뱃지 (중복 없음)",
                    example = "[\"TREND_NEW\", \"RISING\"]")
            List<BadgeType> badges,
            @Schema(description = "snapshotAt - period < measuredAt <= snapshotAt (시작 시각 미포함) 의 트렌드 지수. 하루 단위 데이터면 7D 에 7개 (측정 시각 순, 스파크라인용)")
            List<RankingResponse.TrendPoint> trendLine) {

        static Item from(RankingPage.Hit hit) {
            RankingSnapshot snapshot = hit.entry().snapshot();
            return new Item(
                    snapshot.getRankPosition(),
                    hit.entry().rankChange(),
                    snapshot.getChangeAmount(),
                    snapshot.getKeyword().getId(),
                    snapshot.getKeyword().getKeywordName(),
                    RankingResponse.toScore100(snapshot.getTrendScore()),
                    hit.badges(),
                    RankingResponse.TrendPoint.listOf(hit.trendLine()));
        }
    }

    public static RisingRankingResponse from(RankingPage page) {
        return new RisingRankingResponse(
                page.rankingType(),
                page.snapshotAt(),
                page.page(),
                page.size(),
                page.totalElements(),
                page.hits().stream().map(Item::from).toList());
    }
}
