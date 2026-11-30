package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.KeywordRelation;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public record RelationGraphResponse(
        @Schema(description = "기준 키워드(root=true)가 맨 앞, 이어서 연관도 높은 순 연관어") List<Node> nodes,
        @Schema(description = "기준 키워드 → 각 연관어. 연관어끼리의 관계는 넣지 않는다. 연관어가 없으면 빈 배열") List<Edge> edges) {

    @Schema(name = "RelationGraphNode")
    public record Node(
            @Schema(example = "40") Long keywordId,
            @Schema(example = "두바이 초콜릿") String keywordName,
            @Schema(description = "기준 키워드면 true", example = "true") boolean root) {

        static Node of(Keyword keyword, boolean root) {
            return new Node(keyword.getId(), keyword.getKeywordName(), root);
        }
    }

    @Schema(name = "RelationGraphEdge")
    public record Edge(
            @Schema(description = "기준 키워드 id", example = "40") Long source,
            @Schema(description = "연관 키워드 id", example = "77") Long target,
            @Schema(description = "연관도 (0~100, 반올림하지 않음)", example = "98.0") BigDecimal relevanceScore) {

        static Edge from(KeywordRelation relation) {
            return new Edge(
                    relation.getKeyword().getId(),
                    relation.getRelatedKeyword().getId(),
                    // 0~1 → 0~100. 이 API 의 점수 환산은 여기 한 곳에서만 한다.
                    relation.getRelevanceScore().movePointRight(2));
        }
    }

    public static RelationGraphResponse from(KeywordRelations result) {
        List<Node> nodes = new ArrayList<>();
        nodes.add(Node.of(result.keyword(), true));
        result.relations().forEach(relation -> nodes.add(Node.of(relation.getRelatedKeyword(), false)));
        return new RelationGraphResponse(nodes, result.relations().stream().map(Edge::from).toList());
    }
}
