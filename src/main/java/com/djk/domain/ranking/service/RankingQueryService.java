package com.djk.domain.ranking.service;

import com.djk.domain.ranking.dto.LatestRanking;
import com.djk.domain.ranking.dto.ReferenceBatch;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 랭킹 조회. "최신"과 "기준 배치"는 항상 snapshot_at 기준이다 (created_at 은 쓰지 않는다).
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

    /**
     * date 의 기준 배치와 그 앞뒤로 배치가 있는 날짜 (ADR-0011).
     * 기준 배치는 date 가 끝나기 전(snapshot_at < date+1일 00:00) 가장 늦은 배치이고, date 가 없으면 최신 배치다.
     * prevDate·nextDate 는 기준 배치의 날짜를 기준으로 구하므로 같은 날짜의 다른 배치는 건너뛴다.
     * 기준 배치가 없으면(첫 배치보다 이전 날짜) date 를 기준으로 구한다. 배치가 하나도 없으면 모두 null 이다.
     */
    public ReferenceBatch findReferenceBatch(LocalDate date) {
        LocalDateTime latest = rankingSnapshotRepository.findLatestBatchTime();
        if (latest == null) {
            return ReferenceBatch.none();
        }
        // 최신 배치 날짜 이후는 모두 최신 배치다. 먼저 걸러서 9999-12-31 같은 날짜의 다음 날을 DB 에 넘기지 않는다.
        LocalDateTime snapshotAt = date == null || !date.isBefore(latest.toLocalDate())
                ? latest
                : rankingSnapshotRepository.findLatestBatchTimeBefore(startOfNextDay(date));
        LocalDate anchor = snapshotAt != null ? snapshotAt.toLocalDate() : date;
        return new ReferenceBatch(
                snapshotAt,
                dateOf(rankingSnapshotRepository.findLatestBatchTimeBefore(anchor.atStartOfDay())),
                dateOf(rankingSnapshotRepository.findEarliestBatchTimeFrom(startOfNextDay(anchor))));
    }

    private static LocalDate dateOf(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.toLocalDate();
    }

    private static LocalDateTime startOfNextDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay();
    }
}
