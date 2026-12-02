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
                    이 키워드가 기준인 연관어를 연관도 높은 순으로 최대 limit 개 골라 노드/엣지로 내려준다.
                    nodes 는 기준 키워드(root=true)가 맨 앞이고, edges 는 기준 키워드 → 각 연관어만 담는다.
                    연관어가 없으면 nodes 에 기준 키워드 하나, edges=[] 이다.""")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (연관어가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400", description = "keywordId 가 1 이상이 아니거나, limit 이 1~100 밖임",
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
            @Parameter(description = "최대 연관어 노드 수 (1~100)")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return ApiResponse.success("연관어 그래프 데이터를 조회하였습니다.",
                RelationGraphResponse.from(keywordRelationService.getTopRelations(keywordId, limit)));
    }
}
