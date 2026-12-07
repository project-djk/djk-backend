package com.djk.domain.ranking.service;

import com.djk.domain.category.repository.CategoryRepository;
import com.djk.domain.keyword.dto.RankEntry;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.ranking.dto.LatestRanking;
import com.djk.domain.ranking.dto.RankingCondition;
import com.djk.domain.ranking.dto.RankingPage;
import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 랭킹 조회. "최신"과 "직전"은 항상 snapshot_at 기준이다 (created_at 은 쓰지 않는다).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingQueryService {

    private final RankingSnapshotRepository rankingSnapshotRepository;
    private final KeywordRepository keywordRepository;
    private final CategoryRepository categoryRepository;

    /** 최신 배치에서 그 유형의 위에서부터 limit 개. 최신 배치에 그 유형이 0건이면 비어 있다. */
    public LatestRanking getLatestTop(RankingType rankingType, int limit) {
        LocalDateTime snapshotAt = rankingSnapshotRepository.findLatestSnapshotTimes().of(rankingType);
        if (snapshotAt == null) {
            return LatestRanking.empty();
        }
        List<RankingSnapshot> rows = rankingSnapshotRepository.findSnapshotPage(rankingType, snapshotAt, null, 0, limit);
        return rows.isEmpty() ? LatestRanking.empty() : new LatestRanking(snapshotAt, rows);
    }

    /**
     * 최신 배치에서 그 유형의 스냅샷 한 페이지. 페이지에 든 키워드의 상세 정보는 묶어서 따로 조회한다 (N+1 없음).
     */
    public RankingPage getRanking(RankingCondition condition) {
        if (condition.categoryId() != null && !categoryRepository.existsById(condition.categoryId())) {
            throw new ResourceNotFoundException("해당 카테고리를 찾을 수 없습니다.");
        }
        RankingType rankingType = condition.rankingType();
        SnapshotTimes latest = rankingSnapshotRepository.findLatestSnapshotTimes();
        LocalDateTime snapshotAt = latest.of(rankingType);
        if (snapshotAt == null) {
            return RankingPage.empty(condition);
        }
        List<RankingSnapshot> rows = rankingSnapshotRepository.findSnapshotPage(
                rankingType, snapshotAt, condition.categoryId(), condition.offset(), condition.size());
        long total = rankingSnapshotRepository.countSnapshotRows(rankingType, snapshotAt, condition.categoryId());
        return new RankingPage(rankingType, snapshotAt, condition.page(), condition.size(), total,
                toHits(rows, latest, condition));
    }

    private List<RankingPage.Hit> toHits(List<RankingSnapshot> rows, SnapshotTimes latest,
                                         RankingCondition condition) {
        if (rows.isEmpty()) {
            return List.of();
        }
        RankingType rankingType = condition.rankingType();
        LocalDateTime snapshotAt = latest.of(rankingType);
        List<Long> keywordIds = rows.stream().map(row -> row.getKeyword().getId()).toList();
        Map<Long, Integer> previousRanks = previousRanks(rankingType, snapshotAt, keywordIds);
        Map<Long, Set<BadgeType>> badges = rankingSnapshotRepository.findBadgeTypesInSnapshots(keywordIds, latest);
        Map<Long, List<TrendIndexHistory>> trendLines = keywordRepository.findTrendHistories(
                keywordIds, snapshotAt.minusDays(condition.period().days()), snapshotAt);

        return rows.stream()
                .map(row -> {
                    Long keywordId = row.getKeyword().getId();
                    return new RankingPage.Hit(
                            RankEntry.of(row, previousRanks),
                            List.copyOf(badges.getOrDefault(keywordId, Set.of())),
                            trendLines.getOrDefault(keywordId, List.of()));
                })
                .toList();
    }

    /** 같은 유형의 바로 이전 스냅샷에서의 키워드별 순위. 이전 스냅샷이 없으면 비어 있다. */
    private Map<Long, Integer> previousRanks(RankingType rankingType, LocalDateTime snapshotAt, List<Long> keywordIds) {
        LocalDateTime previousAt = rankingSnapshotRepository.findPreviousSnapshotTime(rankingType, snapshotAt);
        if (previousAt == null) {
            return Map.of();
        }
        return rankingSnapshotRepository.findRankPositions(rankingType, previousAt, keywordIds);
    }
}
