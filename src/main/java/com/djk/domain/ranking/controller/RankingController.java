package com.djk.domain.ranking.controller;

import com.djk.domain.keyword.dto.TrendPeriod;
import com.djk.domain.ranking.dto.RankingCondition;
import com.djk.domain.ranking.dto.RankingPage;
import com.djk.domain.ranking.dto.RankingResponse;
import com.djk.domain.ranking.dto.RisingRankingResponse;
import com.djk.domain.ranking.entity.RankingType;
import com.djk.domain.ranking.service.RankingQueryService;
import com.djk.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "랭킹", description = "트렌드·Rising·Potential 랭킹 조회 API. 기준 날짜(date)로 과거 배치도 조회한다")
@RestController
@RequestMapping("/api/v1/rankings")
@RequiredArgsConstructor
public class RankingController {

    private static final String COMMON_DESCRIPTION = """
            기준 배치 기준으로 페이지 단위로 내려준다. 기준 배치는 date 가 없으면 최신 배치(snapshot_at 이 가장 늦은 배치)이고,
            date 가 있으면 그 날짜가 끝나기 전(다음 날 00:00 미만)의 가장 늦은 배치다. 그날 배치가 없으면 이전 가장 가까운 배치를 쓰고,
            미래 날짜면 최신 배치다. snapshotAt 은 실제로 쓴 기준 배치 시각이다.
            각 항목은 순위 변화(같은 유형의 직전 스냅샷 대비), 기준 배치의 뱃지, period 동안의 트렌드 지수 추이를 담는다.
            prevDate·nextDate 는 기준 배치보다 이전·이후 날짜 가운데 배치가 있는 가장 가까운 날짜다(없으면 null).
            첫 배치보다 이전 date 는 스냅샷이 없는 경우와 같고(snapshotAt=null), 지수·추이의 기준 시각은 date 가 끝나기 전의 가장 최근
            측정 시각, nextDate 는 첫 배치 날짜다. categoryId 로 거르면 그 카테고리 키워드만 남기고 순위는 그대로 둔다.""";

    private static final String APPENDS_UNRANKED_DESCRIPTION = """
             기준 배치의 그 유형 스냅샷에 든 키워드를 순위 순으로 먼저, 들지 않은 키워드(순위 없음)를 그 뒤에 이어붙인다.
            순위 없는 키워드는 rankPosition·rankChange 가 null 이고, trendScore 는 snapshotAt 이전(포함) 가장 최근 측정값이며
            그 순으로 정렬한다(측정값이 없으면 null, 맨 뒤). 동점은 keywordId 순이다. totalElements 는 조건에 맞는 키워드 전체 수다.
            기준 배치에 그 유형이 0건이면 이전 배치로 돌아가지 않고 모든 키워드를 순위 없이 내려준다.
            기준 배치가 없으면(스냅샷이 하나도 없거나 첫 배치보다 이전 date) snapshotAt=null 이고, 키워드는 전체 이력(date 가 있으면
            그 날짜까지)의 가장 최근 측정값 순이다.""";

    private final RankingQueryService rankingQueryService;

    @Operation(summary = "트렌드 랭킹 조회", description = "TREND. " + COMMON_DESCRIPTION + APPENDS_UNRANKED_DESCRIPTION)
    @CommonErrorResponses
    @GetMapping("/trend")
    public ApiResponse<RankingResponse> getTrend(
            @Parameter(description = "카테고리 ID (하나만)") @RequestParam(required = false) Long categoryId,
            @Parameter(description = "기준 날짜 (YYYY-MM-DD, KST). 없으면 최신 배치", example = "2026-07-23")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "trendLine 기간: 7D / 30D / 90D")
            @RequestParam(defaultValue = "30D") @Pattern(regexp = TrendPeriod.CODE_PATTERN) String period,
            @Parameter(description = "페이지 번호 (0부터)") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "페이지 크기 (1~100)")
            @RequestParam(defaultValue = "100") @Min(1) @Max(100) int size) {
        RankingPage result = getRanking(RankingType.TREND, categoryId, date, period, page, size);
        return ApiResponse.success("트렌드 랭킹을 조회하였습니다.", RankingResponse.from(result));
    }

    @Operation(summary = "급상승(Rising) 트렌드 조회",
            description = "RISING. 항목에 changeAmount(지수/순위 변화량)가 더 있다. " + COMMON_DESCRIPTION + """
                     기준 배치의 RISING 스냅샷에 든 키워드만 순위 순으로 내려준다. 기준 배치에 RISING 이 0건이면
                    이전 배치를 보여주지 않고 items=[] 이며, snapshotAt 은 기준 배치 시각이다. 기준 배치가 없으면 snapshotAt=null, items=[] 이다.""")
    @CommonErrorResponses
    @GetMapping("/rising")
    public ApiResponse<RisingRankingResponse> getRising(
            @Parameter(description = "카테고리 ID (하나만)") @RequestParam(required = false) Long categoryId,
            @Parameter(description = "기준 날짜 (YYYY-MM-DD, KST). 없으면 최신 배치", example = "2026-07-23")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "trendLine 기간: 7D / 30D / 90D")
            @RequestParam(defaultValue = "30D") @Pattern(regexp = TrendPeriod.CODE_PATTERN) String period,
            @Parameter(description = "페이지 번호 (0부터)") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "페이지 크기 (1~100)")
            @RequestParam(defaultValue = "100") @Min(1) @Max(100) int size) {
        RankingPage result = getRanking(RankingType.RISING, categoryId, date, period, page, size);
        return ApiResponse.success("Rising 트렌드를 조회하였습니다.", RisingRankingResponse.from(result));
    }

    @Operation(summary = "포텐셜 트렌드 조회", description = "POTENTIAL. 순위 있는 키워드의 trendScore 는 Potential 점수다. " + COMMON_DESCRIPTION
                    + APPENDS_UNRANKED_DESCRIPTION)
    @CommonErrorResponses
    @GetMapping("/potential")
    public ApiResponse<RankingResponse> getPotential(
            @Parameter(description = "카테고리 ID (하나만)") @RequestParam(required = false) Long categoryId,
            @Parameter(description = "기준 날짜 (YYYY-MM-DD, KST). 없으면 최신 배치", example = "2026-07-23")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Parameter(description = "trendLine 기간: 7D / 30D / 90D")
            @RequestParam(defaultValue = "30D") @Pattern(regexp = TrendPeriod.CODE_PATTERN) String period,
            @Parameter(description = "페이지 번호 (0부터)") @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "페이지 크기 (1~100)")
            @RequestParam(defaultValue = "100") @Min(1) @Max(100) int size) {
        RankingPage result = getRanking(RankingType.POTENTIAL, categoryId, date, period, page, size);
        return ApiResponse.success("Potential 트렌드를 조회하였습니다.", RankingResponse.from(result));
    }

    private RankingPage getRanking(RankingType rankingType, Long categoryId, LocalDate date, String period, int page,
                                   int size) {
        return rankingQueryService.getRanking(
                new RankingCondition(rankingType, categoryId, date, TrendPeriod.fromCode(period), page, size));
    }

    /** 세 랭킹 API 가 공유하는 Swagger 응답 문서. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (결과가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400", description = "period·page·size·categoryId·date 가 범위·형식에 맞지 않음",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"isSuccess": false, "message": "잘못된 요청 파라미터입니다.", "details": null}
                            """)))
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "404", description = "categoryId 에 해당하는 카테고리가 없음",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = ApiResponse.class),
                    examples = @ExampleObject(value = """
                            {"isSuccess": false, "message": "해당 카테고리를 찾을 수 없습니다.", "details": null}
                            """)))
    @interface CommonErrorResponses {
    }
}
