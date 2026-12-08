package com.djk.domain.ranking.service;

import com.djk.domain.ranking.dto.LatestRanking;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 랭킹 조회. "최신"은 항상 snapshot_at 기준이다 (created_at 은 쓰지 않는다).
 * 랭킹 목록 화면은 상세 검색(sort=TREND / POTENTIAL)이 맡는다 (ADR-0011).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingQueryService {

    private final RankingSnapshotRepository rankingSnapshotRepository;

    /** 최신 배치에서 그 유형의 위에서부터 limit 개. 최신 배치에 그 유형이 0건이면 비어 있다. */
    public LatestRanking getLatestTop(RankingType rankingType, int limit) {
        LocalDateTime snapshotAt = rankingSnapshotRepository.findLatestSnapshotTimes().of(rankingType);
        if (snapshotAt == null) {
            return LatestRanking.empty();
        }
        List<RankingSnapshot> rows = rankingSnapshotRepository.findTopRows(rankingType, snapshotAt, limit);
        return rows.isEmpty() ? LatestRanking.empty() : new LatestRanking(snapshotAt, rows);
    }
}
