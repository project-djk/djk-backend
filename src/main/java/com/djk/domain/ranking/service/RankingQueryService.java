package com.djk.domain.ranking.service;

import com.djk.domain.category.repository.CategoryRepository;
import com.djk.domain.keyword.dto.RankEntry;
import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.keyword.repository.TrendIndexHistoryRepository;
import com.djk.domain.ranking.dto.LatestRanking;
import com.djk.domain.ranking.dto.RankingCondition;
import com.djk.domain.ranking.dto.RankingPage;
import com.djk.domain.ranking.dto.RankingRow;
import com.djk.domain.ranking.dto.ReferenceBatch;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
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

    /** 순위 있는 키워드 뒤에 순위 없는 키워드를 이어붙이는 유형. */
    private static final Set<RankingType> APPENDS_UNRANKED = EnumSet.of(RankingType.TREND, RankingType.POTENTIAL);

    private final RankingSnapshotRepository rankingSnapshotRepository;
    private final KeywordRepository keywordRepository;
    private final TrendIndexHistoryRepository trendIndexHistoryRepository;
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
     * 기준 배치(date 가 없으면 최신 배치) 기준 랭킹 한 페이지. 앞뒤로 배치가 있는 날짜(prevDate·nextDate)를 함께 담는다.
     * 페이지에 든 키워드의 상세 정보는 묶어서 따로 조회한다 (N+1 없음).
     * TREND·POTENTIAL 은 순위 있는 키워드 뒤에 순위 없는 키워드를 이어붙인다. RISING 은 순위 있는 키워드만 내려준다.
     */
    public RankingPage getRanking(RankingCondition condition) {
        if (condition.categoryId() != null && !categoryRepository.existsById(condition.categoryId())) {
            throw new ResourceNotFoundException("해당 카테고리를 찾을 수 없습니다.");
        }
        ReferenceBatch batch = findReferenceBatch(condition.date());
        return APPENDS_UNRANKED.contains(condition.rankingType())
                ? getRankingWithUnranked(condition, batch)
                : getRankedOnly(condition, batch);
    }

    /**
     * 기준 배치와 앞뒤로 배치가 있는 날짜. 기준 배치는 date 가 없으면 최신 배치, 있으면 그 날짜가 끝나기 전의 가장 늦은 배치다.
     * 앞뒤 날짜는 기준 배치의 날짜(기준 배치가 없으면 date)를 기준으로 찾는다. 같은 날짜의 다른 배치는 건너뛴다.
     */
    private ReferenceBatch findReferenceBatch(LocalDate date) {
        LocalDateTime snapshotAt = date == null
                ? rankingSnapshotRepository.findLatestBatchTime()
                : rankingSnapshotRepository.findLatestBatchTimeBefore(startOfNextDay(date));
        LocalDate anchor = snapshotAt != null ? snapshotAt.toLocalDate() : date;
        if (anchor == null) {
            return ReferenceBatch.none();
        }
        return new ReferenceBatch(
                snapshotAt,
                dateOf(rankingSnapshotRepository.findLatestBatchTimeBefore(anchor.atStartOfDay())),
                dateOf(rankingSnapshotRepository.findEarliestBatchTimeFrom(startOfNextDay(anchor))));
    }

    private static LocalDate dateOf(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.toLocalDate();
    }

    /** 그 날짜 다음 날 00:00. 그 날짜에 속하는 시각은 모두 이보다 이르다. */
    private static LocalDateTime startOfNextDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay();
    }

    /** 키워드 전체를 순위 있는 것 먼저, 순위 없는 것 뒤로 (순서는 findRankingRowsWithUnranked). 기준 배치가 없어도 키워드를 내려준다. */
    private RankingPage getRankingWithUnranked(RankingCondition condition, ReferenceBatch batch) {
        LocalDateTime historyUntil = historyUntil(batch.snapshotAt(), condition.date());
        List<RankingRow> rows = rankingSnapshotRepository.findRankingRowsWithUnranked(condition.rankingType(),
                batch.snapshotAt(), historyUntil, condition.categoryId(), condition.offset(), condition.size());
        long total = rankingSnapshotRepository.countKeywords(condition.categoryId());
        return RankingPage.of(condition, batch, total, toHits(rows, batch, historyUntil, condition));
    }

    /**
     * 이력 기준 시각: 순위 없는 키워드의 지수와 trendLine 은 이 시각까지(포함)의 이력만 쓴다. 기준 배치가 있으면 그 시각이다.
     * 없으면 date 가 끝나기 전(date 가 없으면 전체)의 가장 최근 측정 시각이고, 그런 측정이 없으면 null 이다.
     */
    private LocalDateTime historyUntil(LocalDateTime snapshotAt, LocalDate date) {
        if (snapshotAt != null) {
            return snapshotAt;
        }
        return (date == null
                ? trendIndexHistoryRepository.findLatestMeasuredAtOfAll()
                : trendIndexHistoryRepository.findLatestMeasuredAtBefore(startOfNextDay(date)))
                .orElse(null);
    }

    /** 기준 배치의 그 유형 스냅샷 row 만. 기준 배치에 그 유형이 0건이거나 기준 배치가 없으면 비어 있다. */
    private RankingPage getRankedOnly(RankingCondition condition, ReferenceBatch batch) {
        LocalDateTime snapshotAt = batch.snapshotAt();
        if (snapshotAt == null) {
            return RankingPage.empty(condition, batch);
        }
        RankingType rankingType = condition.rankingType();
        List<RankingRow> rows = rankingSnapshotRepository.findSnapshotPage(
                        rankingType, snapshotAt, condition.categoryId(), condition.offset(), condition.size())
                .stream()
                .map(RankingRow::ranked)
                .toList();
        long total = rankingSnapshotRepository.countSnapshotRows(rankingType, snapshotAt, condition.categoryId());
        return RankingPage.of(condition, batch, total, toHits(rows, batch, snapshotAt, condition));
    }

    /** historyUntil 은 trendLine 의 이력 기준 시각 ({@link #historyUntil}). */
    private List<RankingPage.Hit> toHits(List<RankingRow> rows, ReferenceBatch batch, LocalDateTime historyUntil,
                                         RankingCondition condition) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> keywordIds = rows.stream().map(row -> row.keyword().getId()).toList();
        List<Long> rankedKeywordIds = rows.stream()
                .filter(RankingRow::isRanked)
                .map(row -> row.keyword().getId())
                .toList();
        Map<Long, Integer> previousRanks = rankedKeywordIds.isEmpty()
                ? Map.of()
                : previousRanks(condition.rankingType(), batch.snapshotAt(), rankedKeywordIds);
        Map<Long, Set<BadgeType>> badges =
                rankingSnapshotRepository.findBadgeTypesInSnapshots(keywordIds, batch.snapshotTimes());
        Map<Long, List<TrendIndexHistory>> trendLines = trendLines(keywordIds, historyUntil, condition.period());

        return rows.stream()
                .map(row -> {
                    Long keywordId = row.keyword().getId();
                    return new RankingPage.Hit(
                            row.keyword(),
                            RankEntry.of(row.snapshot(), previousRanks),
                            row.trendScore(),
                            List.copyOf(badges.getOrDefault(keywordId, Set.of())),
                            trendLines.getOrDefault(keywordId, List.of()));
                })
                .toList();
    }

    /** historyUntil - period < measured_at <= historyUntil 의 이력. historyUntil 이 null 이면 비어 있다. */
    private Map<Long, List<TrendIndexHistory>> trendLines(List<Long> keywordIds, LocalDateTime historyUntil,
                                                          TrendPeriod period) {
        if (historyUntil == null) {
            return Map.of();
        }
        return keywordRepository.findTrendHistories(
                keywordIds, historyUntil.minusDays(period.days()), historyUntil);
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
