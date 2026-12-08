package com.djk.domain.keyword.service;

import com.djk.domain.category.repository.CategoryRepository;
import com.djk.domain.keyword.dto.KeywordSearchCondition;
import com.djk.domain.keyword.dto.KeywordSearchHit;
import com.djk.domain.keyword.dto.KeywordSearchResult;
import com.djk.domain.keyword.dto.KeywordSearchRow;
import com.djk.domain.keyword.dto.RankEntry;
import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.keyword.entity.TrendIndexHistory;
import com.djk.domain.keyword.repository.KeywordRepository;
import com.djk.domain.ranking.dto.ReferenceBatch;
import com.djk.domain.ranking.dto.SnapshotTimes;
import com.djk.domain.ranking.entity.BadgeType;
import com.djk.domain.ranking.entity.RankingSnapshot;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.repository.RankingSnapshotRepository;
import com.djk.global.exception.ResourceNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 키워드 상세 검색. 검색 대상은 기준 배치의 TREND·POTENTIAL·RISING 스냅샷에 든 키워드다 (CONTEXT.md "검색 대상 키워드").
 * 조건에 맞는 키워드 한 페이지를 먼저 뽑고, 그 키워드들의 상세 정보는 묶어서 따로 조회한다 (N+1 없음).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KeywordSearchService {

    private final KeywordRepository keywordRepository;
    private final RankingSnapshotRepository rankingSnapshotRepository;
    private final CategoryRepository categoryRepository;

    /** 항목마다 보여주는 연관어 개수. */
    private static final int RELATED_KEYWORD_LIMIT = 4;

    public KeywordSearchResult search(KeywordSearchCondition condition) {
        if (condition.categoryId() != null && !categoryRepository.existsById(condition.categoryId())) {
            throw new ResourceNotFoundException("해당 카테고리를 찾을 수 없습니다.");
        }
        ReferenceBatch batch = findReferenceBatch(condition.date());
        SnapshotTimes snapshotTimes = batch.snapshotTimes();
        if (snapshotTimes.isEmpty()) {
            return KeywordSearchResult.empty(batch, condition);
        }
        List<KeywordSearchRow> rows = keywordRepository.search(condition, snapshotTimes);
        long total = keywordRepository.countSearch(condition, snapshotTimes);
        return new KeywordSearchResult(batch.snapshotAt(), batch.prevDate(), batch.nextDate(),
                condition.page(), condition.size(), total,
                toHits(rows, snapshotTimes, batch.snapshotAt(), condition.period()));
    }

    /**
     * date 의 기준 배치와 그 앞뒤로 배치가 있는 날짜 (ADR-0011).
     * 기준 배치는 date 가 끝나기 전(snapshot_at < date+1일 00:00) 가장 늦은 배치이고, date 가 없으면 최신 배치다.
     * prevDate·nextDate 는 기준 배치의 날짜를 기준으로 구하므로 같은 날짜의 다른 배치는 건너뛴다.
     * 기준 배치가 없으면(첫 배치보다 이전 날짜) date 를 기준으로 구한다.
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

    private static LocalDateTime startOfNextDay(LocalDate date) {
        return date.plusDays(1).atStartOfDay();
    }

    private List<KeywordSearchHit> toHits(List<KeywordSearchRow> rows, SnapshotTimes batch,
                                          LocalDateTime snapshotAt, TrendPeriod period) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> keywordIds = rows.stream().map(row -> row.keyword().getId()).toList();
        List<Long> snapshotIds = rows.stream().flatMap(KeywordSearchRow::snapshots).map(RankingSnapshot::getId).toList();
        Map<Long, Set<BadgeType>> badges = rankingSnapshotRepository.findBadgeTypesBySnapshotIds(snapshotIds);
        Map<Long, Integer> previousTrendRanks = previousRanks(RankingType.TREND, batch, keywordIds);
        Map<Long, Integer> previousPotentialRanks = previousRanks(RankingType.POTENTIAL, batch, keywordIds);
        Map<Long, List<String>> categories = keywordRepository.findCategoryNames(keywordIds);
        Map<Long, List<String>> relatedKeywords =
                keywordRepository.findTopRelatedKeywordNames(keywordIds, RELATED_KEYWORD_LIMIT);
        // trendLine 은 기준 배치 시각까지의 과거 period 다.
        Map<Long, List<TrendIndexHistory>> trendLines = keywordRepository.findTrendHistories(
                keywordIds, snapshotAt.minusDays(period.days()), snapshotAt);

        return rows.stream()
                .map(row -> {
                    Long keywordId = row.keyword().getId();
                    return new KeywordSearchHit(
                            row.keyword(),
                            categories.getOrDefault(keywordId, List.of()),
                            relatedKeywords.getOrDefault(keywordId, List.of()),
                            List.copyOf(badges.getOrDefault(keywordId, Set.of())),
                            RankEntry.of(row.trend(), previousTrendRanks),
                            RankEntry.of(row.potential(), previousPotentialRanks),
                            trendLines.getOrDefault(keywordId, List.of()));
                })
                .toList();
    }

    /** 기준 배치 바로 이전 그 유형 스냅샷에서의 키워드별 순위. 이전 스냅샷이 없으면 비어 있다. */
    private Map<Long, Integer> previousRanks(RankingType rankingType, SnapshotTimes batch, List<Long> keywordIds) {
        LocalDateTime previousAt = rankingSnapshotRepository.findPreviousSnapshotTime(rankingType, batch.of(rankingType));
        if (previousAt == null) {
            return Map.of();
        }
        return rankingSnapshotRepository.findRankPositions(rankingType, previousAt, keywordIds);
    }
}
