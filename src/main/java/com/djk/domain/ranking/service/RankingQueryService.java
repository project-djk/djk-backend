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
import com.djk.domain.ranking.dto.SnapshotTimes;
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
     * 기준 배치가 없고 date 도 없으면(스냅샷이 하나도 없음) 둘 다 null 이다. 페이지에 든 키워드의 상세 정보는 묶어서 따로 조회한다 (N+1 없음).
     * TREND·POTENTIAL 은 순위 있는 키워드 뒤에 순위 없는 키워드를 이어붙인다. RISING 은 순위 있는 키워드만 내려준다.
     */
    public RankingPage getRanking(RankingCondition condition) {
        if (condition.categoryId() != null && !categoryRepository.existsById(condition.categoryId())) {
            throw new ResourceNotFoundException("해당 카테고리를 찾을 수 없습니다.");
        }
        LocalDateTime batchAt = findBatchTime(condition.date());
        SnapshotTimes batch = SnapshotTimes.ofBatch(batchAt);
        RankingPage page = APPENDS_UNRANKED.contains(condition.rankingType())
                ? getRankingWithUnranked(condition, batch)
                : getRankedOnly(condition, batch);
        LocalDate anchor = batchAt != null ? batchAt.toLocalDate() : condition.date();
        return page.withAdjacentDates(previousBatchDate(anchor), nextBatchDate(anchor));
    }

    /** anchor 보다 이전 날짜 가운데 배치가 있는 가장 늦은 날짜. 없으면 null. */
    private LocalDate previousBatchDate(LocalDate anchor) {
        if (anchor == null) {
            return null;
        }
        LocalDateTime previousAt = rankingSnapshotRepository.findLatestBatchTimeBefore(anchor.atStartOfDay());
        return previousAt == null ? null : previousAt.toLocalDate();
    }

    /** anchor 보다 이후 날짜 가운데 배치가 있는 가장 이른 날짜. 없으면 null. */
    private LocalDate nextBatchDate(LocalDate anchor) {
        if (anchor == null) {
            return null;
        }
        LocalDateTime nextAt = rankingSnapshotRepository.findEarliestBatchTimeFrom(endOf(anchor));
        return nextAt == null ? null : nextAt.toLocalDate();
    }

    /** 기준 배치 시각. date 가 없으면 최신 배치, 있으면 그 날짜가 끝나기 전의 가장 늦은 배치다. 없으면 null. */
    private LocalDateTime findBatchTime(LocalDate date) {
        return rankingSnapshotRepository.findLatestBatchTimeBefore(date == null ? null : endOf(date));
    }

    /** 그 날짜 다음 날 00:00. 그 날짜에 속하는 시각은 모두 이보다 이르다. */
    private static LocalDateTime endOf(LocalDate date) {
        return date.plusDays(1).atStartOfDay();
    }

    /** 키워드 전체를 순위 있는 것 먼저, 순위 없는 것 뒤로 (순서는 findRankingRowsWithUnranked). 스냅샷이 없어도 키워드를 내려준다. */
    private RankingPage getRankingWithUnranked(RankingCondition condition, SnapshotTimes latest) {
        RankingType rankingType = condition.rankingType();
        LocalDateTime snapshotAt = latest.of(rankingType);
        LocalDateTime asOf = historyAsOf(snapshotAt, condition.date());
        List<RankingRow> rows = rankingSnapshotRepository.findRankingRowsWithUnranked(
                rankingType, snapshotAt, asOf, condition.categoryId(), condition.offset(), condition.size());
        long total = rankingSnapshotRepository.countKeywords(condition.categoryId());
        return new RankingPage(rankingType, snapshotAt, condition.page(), condition.size(), total,
                toHits(rows, latest, asOf, condition));
    }

    /**
     * 순위 없는 키워드의 지수와 trendLine 의 기준 시각. 기준 배치가 있으면 그 시각이다.
     * 없으면 date 가 끝나기 전(date 가 없으면 전체)의 가장 최근 측정 시각이고, 그런 측정이 없으면 null 이다.
     */
    private LocalDateTime historyAsOf(LocalDateTime snapshotAt, LocalDate date) {
        if (snapshotAt != null) {
            return snapshotAt;
        }
        return (date == null
                ? trendIndexHistoryRepository.findLatestMeasuredAtOfAll()
                : trendIndexHistoryRepository.findLatestMeasuredAtBefore(endOf(date)))
                .orElse(null);
    }

    /** 기준 배치의 그 유형 스냅샷 row 만. 기준 배치에 그 유형이 0건이거나 기준 배치가 없으면 비어 있다. */
    private RankingPage getRankedOnly(RankingCondition condition, SnapshotTimes latest) {
        RankingType rankingType = condition.rankingType();
        LocalDateTime snapshotAt = latest.of(rankingType);
        if (snapshotAt == null) {
            return RankingPage.empty(condition);
        }
        List<RankingRow> rows = rankingSnapshotRepository.findSnapshotPage(
                        rankingType, snapshotAt, condition.categoryId(), condition.offset(), condition.size())
                .stream()
                .map(RankingRow::ranked)
                .toList();
        long total = rankingSnapshotRepository.countSnapshotRows(rankingType, snapshotAt, condition.categoryId());
        return new RankingPage(rankingType, snapshotAt, condition.page(), condition.size(), total,
                toHits(rows, latest, snapshotAt, condition));
    }

    /** asOf 는 trendLine 의 기준 시각 (historyAsOf). */
    private List<RankingPage.Hit> toHits(List<RankingRow> rows, SnapshotTimes latest, LocalDateTime asOf,
                                         RankingCondition condition) {
        if (rows.isEmpty()) {
            return List.of();
        }
        RankingType rankingType = condition.rankingType();
        LocalDateTime snapshotAt = latest.of(rankingType);
        List<Long> keywordIds = rows.stream().map(row -> row.keyword().getId()).toList();
        List<Long> rankedKeywordIds = rows.stream()
                .filter(RankingRow::isRanked)
                .map(row -> row.keyword().getId())
                .toList();
        Map<Long, Integer> previousRanks = rankedKeywordIds.isEmpty()
                ? Map.of()
                : previousRanks(rankingType, snapshotAt, rankedKeywordIds);
        Map<Long, Set<BadgeType>> badges = rankingSnapshotRepository.findBadgeTypesInSnapshots(keywordIds, latest);
        Map<Long, List<TrendIndexHistory>> trendLines = trendLines(keywordIds, asOf, condition.period());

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

    /** until - period < measured_at <= until 의 이력. until 이 null 이면(기준 시각까지 측정이 없음) 비어 있다. */
    private Map<Long, List<TrendIndexHistory>> trendLines(List<Long> keywordIds, LocalDateTime until,
                                                          TrendPeriod period) {
        if (until == null) {
            return Map.of();
        }
        return keywordRepository.findTrendHistories(keywordIds, until.minusDays(period.days()), until);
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
