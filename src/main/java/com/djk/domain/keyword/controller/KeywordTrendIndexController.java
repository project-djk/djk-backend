package com.djk.domain.keyword.controller;

import com.djk.domain.keyword.dto.KeywordTrendIndexResponse;
import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.keyword.service.KeywordTrendIndexService;
import com.djk.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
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
public class KeywordTrendIndexController {

    private final KeywordTrendIndexService keywordTrendIndexService;

    @Operation(
            summary = "키워드 트렌드 지수 그래프",
            description = """
                    키워드 상세 페이지의 트렌드 지수 그래프. 실측값(history)과 예측값(forecast)을 함께 내려준다.
                    history 는 키워드의 가장 최근 측정 시각(기준 시각)으로부터 최근 period 일(기준 시각 - N일 < measuredAt <= 기준 시각, 시작 시각 미포함)의 TREND_INDEX_HISTORY 다.
                    forecast 는 KEYWORD_FORECAST 에서 최신 배치(forecasted_at = 최신 snapshot_at)의 예측을 target_at 순으로 담고, measuredAt 에 target_at 을 넣는다.
                    최신 배치가 이 키워드를 예측하지 않았거나 forecast=false 면 forecast=[] 이다 (이전 배치의 예측은 쓰지 않는다). 점수는 0~100 으로 환산한다.""")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (데이터가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400", description = "keywordId 가 1 이상이 아니거나, period 가 7D/14D/30D/90D 가 아니거나, forecast 가 boolean 이 아님",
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
    @GetMapping("/{keywordId}/trend-index")
    public ApiResponse<KeywordTrendIndexResponse> getTrendIndex(
            @Parameter(description = "키워드 고유 ID (1 이상)", example = "40")
            @PathVariable @Min(1) long keywordId,
            @Parameter(description = "조회 기간: 7D / 14D / 30D / 90D", example = "14D")
            @RequestParam(defaultValue = "14D") @Pattern(regexp = TrendPeriod.GRAPH_CODE_PATTERN) String period,
            @Parameter(description = "예측치 포함 여부. false 면 forecast=[]")
            @RequestParam(defaultValue = "true") boolean forecast) {
        return ApiResponse.success("트렌드 지수 그래프 데이터를 조회하였습니다.",
                KeywordTrendIndexResponse.from(
                        keywordTrendIndexService.getTrendIndex(keywordId, TrendPeriod.fromCode(period), forecast)));
    }
}
