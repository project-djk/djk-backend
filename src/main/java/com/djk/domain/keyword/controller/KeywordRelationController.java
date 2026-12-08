package com.djk.domain.keyword.controller;

import com.djk.domain.keyword.dto.KeywordRelationsResponse;
import com.djk.domain.keyword.dto.RelationGraphResponse;
import com.djk.domain.keyword.dto.RelationSort;
import com.djk.domain.keyword.service.KeywordRelationService;
import com.djk.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "키워드", description = "키워드 조회 API")
@RestController
@RequestMapping("/api/v1/keywords")
@RequiredArgsConstructor
public class KeywordRelationController {

    private final KeywordRelationService keywordRelationService;

    @Operation(
            summary = "키워드 연관어 랭킹",
            description = """
                    이 키워드가 기준인 연관어를 연관도 순으로 정렬해 순위와 함께 내려준다.
                    연관도가 같으면 연관 키워드 id 가 작은 쪽이 앞이다. 이 키워드를 연관어로 가진 관계는 보지 않는다.
                    연관어가 없으면 relations=[] 이다.""")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (연관어가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400", description = "keywordId 가 1 이상이 아니거나, limit 이 1~100 밖이거나, sort 가 DESC/ASC 가 아님",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"isSuccess": false, "message": "잘못된 요청 파라미터입니다.", "details": null}
                            """)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404", description = "keywordId 에 해당하는 키워드가 없음",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"isSuccess": false, "message": "해당 키워드를 찾을 수 없습니다.", "details": null}
                            """)))
    @GetMapping("/{keywordId}/relations")
    public ApiResponse<KeywordRelationsResponse> getRelations(
            @Parameter(description = "기준 키워드 ID (1 이상)", example = "40")
            @PathVariable @Min(1) long keywordId,
            @Parameter(description = "연관도 정렬: DESC(높은 순) / ASC(낮은 순)")
            @RequestParam(defaultValue = "DESC") RelationSort sort,
            @Parameter(description = "반환 개수 (1~100)")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return ApiResponse.success("연관어 랭킹을 조회하였습니다.",
                KeywordRelationsResponse.from(keywordRelationService.getRelations(keywordId, sort, limit)));
    }

    @Operation(
            summary = "키워드 연관어 그래프",
            description = """
                    기준 키워드에서 연관어를 depth 단계(최대 3)까지 펼쳐 노드/엣지로 내려준다.
                    1단계는 기준 키워드의 연관어를 연관도 높은 순으로 limit 개, 2·3단계는 앞 단계에서 새로 추가된 노드마다 childLimit 개를 고른다.
                    연관도가 같으면 연관 키워드 id 가 작은 쪽이 앞이다. 각 노드가 기준인 관계만 본다.
                    같은 키워드는 처음 발견된 가장 얕은 단계에 노드 하나로 두고, 펼치다 만난 관계는 대상이 이미 있는 노드(기준 키워드 포함)여도 엣지로 넣는다.
                    nodes 는 기준 키워드(root=true, depth=0)가 맨 앞이고 depth 오름차순이다. edges 는 탐색 순서다.
                    연관어가 없으면 nodes 에 기준 키워드 하나, edges=[] 이다.""")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (연관어가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400", description = "keywordId 가 1 이상이 아니거나, depth 가 1~3 밖이거나, limit 이 1~100 밖이거나, childLimit 이 1~10 밖임",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"isSuccess": false, "message": "잘못된 요청 파라미터입니다.", "details": null}
                            """)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404", description = "keywordId 에 해당하는 키워드가 없음",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"isSuccess": false, "message": "해당 키워드를 찾을 수 없습니다.", "details": null}
                            """)))
    @GetMapping("/{keywordId}/relation-graph")
    public ApiResponse<RelationGraphResponse> getRelationGraph(
            @Parameter(description = "기준 키워드 ID (1 이상)", example = "40")
            @PathVariable @Min(1) long keywordId,
            @Parameter(description = "펼칠 단계 수 (1~3). 1이면 기준 키워드의 연관어만")
            @RequestParam(defaultValue = "3") @Min(1) @Max(3) int depth,
            @Parameter(description = "1단계(기준 키워드의 연관어) 노드 수 (1~100)")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
            @Parameter(description = "2·3단계에서 노드마다 펼칠 연관어 수 (1~10)")
            @RequestParam(defaultValue = "5") @Min(1) @Max(10) int childLimit) {
        return ApiResponse.success("연관어 그래프 데이터를 조회하였습니다.",
                RelationGraphResponse.from(
                        keywordRelationService.getRelationGraph(keywordId, depth, limit, childLimit)));
    }
}
