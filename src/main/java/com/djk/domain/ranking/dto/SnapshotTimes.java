package com.djk.domain.ranking.dto;

import com.djk.domain.ranking.entity.RankingType;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;

/**
 * 랭킹 유형별 스냅샷 하나의 snapshot_at. 값이 없는 유형은 보지 않는다.
 * 한 배치(최신 배치 또는 기준 배치)는 {@link #ofBatch} 로 만든다: 세 유형 모두 그 배치 시각 하나를 가리킨다 (ADR-0007).
 */
public record SnapshotTimes(Map<RankingType, LocalDateTime> byType) {

    public SnapshotTimes {
        byType = Map.copyOf(byType);
    }

    /**
     * 모든 유형이 같은 배치 시각을 가리킨다. 그 배치에 0건인 유형은 그 시각에 row 가 없으므로 빈 결과가 된다.
     * 배치가 하나도 없으면(batchAt 이 null) 비어 있다.
     */
    public static SnapshotTimes ofBatch(LocalDateTime batchAt) {
        if (batchAt == null) {
            return new SnapshotTimes(Map.of());
        }
        Map<RankingType, LocalDateTime> byType = new EnumMap<>(RankingType.class);
        for (RankingType rankingType : RankingType.values()) {
            byType.put(rankingType, batchAt);
        }
        return new SnapshotTimes(byType);
    }

    /** 값이 없으면(배치가 하나도 없으면) null. */
    public LocalDateTime of(RankingType rankingType) {
        return byType.get(rankingType);
    }

    public boolean isEmpty() {
        return byType.isEmpty();
    }
}
