package com.djk.domain.ranking.dto;

import com.djk.domain.ranking.entity.RankingSnapshot;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 최신 배치에서 한 랭킹 유형의 위에서부터 자른 row 들. 최신 배치에 그 유형이 없으면 snapshotAt 은 null 이고 entries 는 비어 있다.
 */
public record LatestRanking(LocalDateTime snapshotAt, List<RankingSnapshot> entries) {

    public static LatestRanking empty() {
        return new LatestRanking(null, List.of());
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
