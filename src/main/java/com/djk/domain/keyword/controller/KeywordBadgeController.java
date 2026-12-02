package com.djk.domain.keyword.controller;

import com.djk.domain.keyword.dto.KeywordBadgesResponse;
import com.djk.domain.keyword.service.KeywordBadgeService;
import com.djk.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "키워드", description = "키워드 조회 API")
@RestController
@RequestMapping("/api/v1/keywords")
@RequiredArgsConstructor
public class KeywordBadgeController {

    private final KeywordBadgeService keywordBadgeService;

    @Operation(
            summary = "키워드 뱃지 조회",
            description = """
                    랭킹 유형별(TREND·RISING·POTENTIAL) 최신 스냅샷에서 이 키워드 row 에 붙은 뱃지를,
                    랭킹 유형과 그 스냅샷에서의 순위, 부여 시각과 함께 내려준다. 과거 스냅샷의 뱃지는 보지 않는다.
                    뱃지가 없으면 badges=[] 이다.""")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200", description = "조회 성공 (뱃지가 없어도 200). 응답 스키마와 예시는 반환 타입에서 생성된다")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "400", description = "keywordId 가 1 이상의 숫자가 아님",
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
    @GetMapping("/{keywordId}/badges")
    public ApiResponse<KeywordBadgesResponse> getBadges(
            @Parameter(description = "키워드 고유 ID (1 이상)", example = "40")
            @PathVariable @Min(1) long keywordId) {
        return ApiResponse.success("뱃지를 조회하였습니다.",
                KeywordBadgesResponse.of(keywordId, keywordBadgeService.getBadges(keywordId)));
    }
}
