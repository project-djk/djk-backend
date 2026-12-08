package com.djk.domain.keyword.dto;

import com.djk.domain.keyword.entity.Keyword;
import com.djk.domain.keyword.entity.KeywordRelation;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

public record RelationGraphResponse(
        @Schema(description = "기준 키워드(root=true, depth=0)가 맨 앞, 이어서 depth 오름차순. 같은 단계 안에서는 발견 순서(부모 순서, 연관도 높은 순)")
        List<Node> nodes,
        @Schema(description = "탐색 순서의 연관 관계. 대상이 이미 있는 노드(기준 키워드 포함)여도 넣는다. 연관어가 없으면 빈 배열")
        List<Edge> edges) {

    @Schema(name = "RelationGraphNode")
    public record Node(
            @Schema(example = "40") Long keywordId,
            @Schema(example = "두바이 초콜릿") String keywordName,
            @Schema(description = "기준 키워드면 true", example = "true") boolean root,
            @Schema(description = "처음 발견된 단계. 기준 키워드 0, 연관어 1~3", example = "0") int depth) {

        static Node from(RelationGraph.Node node) {
            Keyword keyword = node.keyword();
            return new Node(keyword.getId(), keyword.getKeywordName(), node.depth() == 0, node.depth());
        }
    }

    @Schema(name = "RelationGraphEdge")
    public record Edge(
            @Schema(description = "관계의 기준 키워드 id", example = "40") Long source,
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

    public static RelationGraphResponse from(RelationGraph graph) {
        return new RelationGraphResponse(
                graph.nodes().stream().map(Node::from).toList(),
                graph.edges().stream().map(Edge::from).toList());
    }
}
