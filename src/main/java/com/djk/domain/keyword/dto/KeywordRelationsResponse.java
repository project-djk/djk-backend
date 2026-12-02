package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.KeywordRelation;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

public record KeywordRelationsResponse(
        @Schema(example = "40") Long keywordId,
        @Schema(example = "두바이 초콜릿") String keywordName,
        @Schema(description = "sort 방향으로 정렬된 연관어. 없으면 빈 배열") List<Relation> relations) {

    @Schema(name = "KeywordRelationRank")
    public record Relation(
            @Schema(description = "응답 목록에서의 위치 (1부터). sort=ASC 면 연관도가 가장 낮은 연관어가 1", example = "1") int rank,
            @Schema(example = "77") Long relatedKeywordId,
            @Schema(example = "피스타치오") String relatedKeywordName,
            @Schema(description = "연관도 (0~100, 반올림하지 않음)", example = "98.0") BigDecimal relevanceScore) {
    }

    public static KeywordRelationsResponse from(KeywordRelations result) {
        List<KeywordRelation> relations = result.relations();
        return new KeywordRelationsResponse(
                result.keyword().getId(),
                result.keyword().getKeywordName(),
                IntStream.range(0, relations.size())
                        .mapToObj(index -> toRelation(index + 1, relations.get(index)))
                        .toList());
    }

    private static Relation toRelation(int rank, KeywordRelation relation) {
        return new Relation(
                rank,
                relation.getRelatedKeyword().getId(),
                relation.getRelatedKeyword().getKeywordName(),
                // 0~1 → 0~100. 이 API 의 점수 환산은 여기 한 곳에서만 한다.
                relation.getRelevanceScore().movePointRight(2));
    }
}
