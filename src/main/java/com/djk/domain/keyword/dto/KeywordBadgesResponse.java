package com.djk.domain.keyword.dto;

import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshotBadge;
import com.djk.domain.ranking.entity.RankingType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

public record KeywordBadgesResponse(
        @Schema(example = "40") long keywordId,
        @Schema(description = "최신 배치의 랭킹 유형별 스냅샷에서 받은 뱃지. 랭킹 유형(TREND, RISING, POTENTIAL) → 뱃지 순. 없으면 빈 배열")
        List<Badge> badges) {

    @Schema(name = "KeywordBadge")
    public record Badge(
            @Schema(example = "RISING") BadgeType badgeType,
            @Schema(description = "화면에 보이는 뱃지 이름", example = "급상승") String badgeName,
            @Schema(description = "뱃지가 붙은 스냅샷의 랭킹 유형", example = "TREND") RankingType rankingType,
            @Schema(description = "그 스냅샷에서의 순위", example = "23") int rankPosition,
            @Schema(description = "뱃지 부여 시각 (KST, 오프셋 없음)", example = "2026-07-24T09:00:00")
            LocalDateTime awardedAt) {

        static Badge from(RankingSnapshotBadge badge) {
            return new Badge(
                    badge.getBadgeType(),
                    badge.getBadgeType().displayName(),
                    badge.getRankingSnapshot().getRankingType(),
                    badge.getRankingSnapshot().getRankPosition(),
                    badge.getAwardedAt());
        }
    }

    public static KeywordBadgesResponse of(long keywordId, List<RankingSnapshotBadge> badges) {
        return new KeywordBadgesResponse(keywordId, badges.stream().map(Badge::from).toList());
    }
}
