package com.djk.domain.keyword.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.djk.domain.ranking.entity.RankingType;
import com.djk.support.MySqlTestContainer;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Import(MySqlTestContainer.class)
class KeywordSearchApiTest {

    private static final String URL = "/api/v1/keywords/search";
    private static final LocalDateTime LATEST = LocalDateTime.of(2026, 7, 24, 9, 0);
    private static final LocalDateTime PREVIOUS = LATEST.minusDays(1);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void cleanUp() {
        // KEYWORD 를 지우면 FK ON DELETE CASCADE 로 스냅샷·뱃지·연관어·이력·카테고리 매핑도 지워진다.
        jdbcTemplate.update("DELETE FROM KEYWORD");
        jdbcTemplate.update("DELETE FROM CATEGORY");
    }

    @Test
    @DisplayName("파라미터 없이 호출하면 최신 TREND·POTENTIAL·RISING 스냅샷의 키워드를 TREND 순위순으로, 순위가 없으면 맨 뒤로 내려준다")
    void searchesLatestSnapshotKeywordsSortedByTrendRank() throws Exception {
        long both = insertKeyword("트렌드와포텐셜");
        long trendOnly = insertKeyword("트렌드만");
        long potentialOnly = insertKeyword("포텐셜만");
        long risingOnly = insertKeyword("라이징만");
        long previousOnly = insertKeyword("어제만");
        insertKeyword("랭킹밖");
        insertSnapshot(RankingType.TREND, both, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, both, 2, "0.5000", LATEST);
        insertSnapshot(RankingType.TREND, trendOnly, 2, "0.8234", LATEST);
        insertSnapshot(RankingType.POTENTIAL, potentialOnly, 1, "0.7000", LATEST);
        insertSnapshot(RankingType.RISING, risingOnly, 1, "0.4000", LATEST);
        insertSnapshot(RankingType.TREND, previousOnly, 1, "0.9900", PREVIOUS);

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.message").value("검색 결과를 조회하였습니다."))
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.page").value(0))
                .andExpect(jsonPath("$.details.size").value(20))
                .andExpect(jsonPath("$.details.totalElements").value(4))
                .andExpect(jsonPath("$.details.totalPages").value(1))
                .andExpect(jsonPath("$.details.items.length()").value(4))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(both))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("트렌드와포텐셜"))
                .andExpect(jsonPath("$.details.items[0].trend.rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[0].trend.trendScore").value(90.0))
                .andExpect(jsonPath("$.details.items[0].potential.rankPosition").value(2))
                .andExpect(jsonPath("$.details.items[0].potential.score").value(50.0))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("트렌드만"))
                .andExpect(jsonPath("$.details.items[1].trend.trendScore").value(82.34))
                .andExpect(jsonPath("$.details.items[1].potential").value(nullValue()))
                .andExpect(jsonPath("$.details.items[2].keywordName").value("포텐셜만"))
                .andExpect(jsonPath("$.details.items[2].trend").value(nullValue()))
                .andExpect(jsonPath("$.details.items[3].keywordName").value("라이징만"));
    }

    @Test
    @DisplayName("스냅샷이 하나도 없으면 200 과 빈 목록, snapshotAt=null 을 내려준다")
    void returnsEmptyWhenNoSnapshot() throws Exception {
        insertKeyword("랭킹밖");

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.totalPages").value(0))
                .andExpect(jsonPath("$.details.items").isEmpty());
    }

    @Test
    @DisplayName("최신 배치에 TREND 가 0건이어도 다른 랭킹의 키워드는 내려주고, snapshotAt 은 최신 배치 시각이다")
    void searchesWithoutTrendSnapshot() throws Exception {
        long keywordId = insertKeyword("포텐셜만");
        insertSnapshot(RankingType.POTENTIAL, keywordId, 1, "0.7000", LATEST);

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].trend").value(nullValue()))
                .andExpect(jsonPath("$.details.items[0].potential.score").value(70.0));
    }

    @Test
    @DisplayName("이전 배치에만 든 키워드는 검색 대상이 아니다 (그 유형이 최신 배치에 0건이어도)")
    void excludesKeywordsOnlyInOlderBatch() throws Exception {
        insertSnapshot(RankingType.POTENTIAL, insertKeyword("어제 포텐셜"), 1, "0.7000", PREVIOUS);
        long today = insertKeyword("오늘 트렌드");
        insertSnapshot(RankingType.TREND, today, 1, "0.9000", LATEST);

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordId").value(today));
    }

    @Test
    @DisplayName("조건에 맞는 키워드가 없으면 200 과 빈 목록을 내려준다")
    void returnsEmptyWhenNothingMatches() throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", LATEST);

        mockMvc.perform(get(URL).param("q", "없는키워드"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.totalPages").value(0))
                .andExpect(jsonPath("$.details.items").isEmpty());
    }

    @Test
    @DisplayName("page 와 size 로 잘라서 내려주고 전체 개수와 페이지 수를 함께 준다")
    void paginates() throws Exception {
        for (int rank = 1; rank <= 5; rank++) {
            insertSnapshot(RankingType.TREND, insertKeyword("키워드" + rank), rank, "0.9" + rank + "00", LATEST);
        }

        // TREND 순위순: 키워드1(1위) > 키워드2 > ... > 키워드5(5위)
        mockMvc.perform(get(URL).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.page").value(1))
                .andExpect(jsonPath("$.details.size").value(2))
                .andExpect(jsonPath("$.details.totalElements").value(5))
                .andExpect(jsonPath("$.details.totalPages").value(3))
                .andExpect(jsonPath("$.details.items.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("키워드3"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("키워드4"));
    }

    @Test
    @DisplayName("q 는 앞뒤 공백을 무시하고, 이름에 q 가 들어간 키워드와 이름이 q 와 같은 키워드의 연관어를 찾는다")
    void searchesByNameAndRelatedKeywordsOfExactMatch() throws Exception {
        long malatang = insertKeyword("마라탕");
        long malaxiangguo = insertKeyword("마라샹궈");
        long hotpot = insertKeyword("훠궈");
        long delivery = insertKeyword("배달");
        long chicken = insertKeyword("치킨");
        insertSnapshot(RankingType.TREND, malatang, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, malaxiangguo, 2, "0.8000", LATEST);
        insertSnapshot(RankingType.TREND, hotpot, 3, "0.7000", LATEST);
        insertSnapshot(RankingType.TREND, chicken, 4, "0.6000", LATEST);
        insertRelation(malatang, hotpot, "0.9000");
        insertRelation(malatang, delivery, "0.8000"); // 배달은 검색 대상(최신 스냅샷)이 아니다

        mockMvc.perform(get(URL).param("q", "  마라탕 "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("마라탕"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("훠궈"));

        mockMvc.perform(get(URL).param("q", "마라"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("마라탕"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("마라샹궈"));
    }

    @Test
    @DisplayName("q 는 대소문자를 구분하지 않고, 공백만 있으면 조건을 걸지 않는다")
    void searchIgnoresCaseAndBlankQuery() throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("BTS"), 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, insertKeyword("뉴진스"), 2, "0.8000", LATEST);

        mockMvc.perform(get(URL).param("q", "bts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("BTS"));

        mockMvc.perform(get(URL).param("q", "   "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(2));
    }

    @Test
    @DisplayName("categoryId 를 주면 그 카테고리에 속한 키워드만 내려준다")
    void filtersByCategory() throws Exception {
        long food = insertCategory("음식");
        long fashion = insertCategory("패션");
        long malatang = insertKeyword("마라탕");
        long jacket = insertKeyword("바람막이");
        insertSnapshot(RankingType.TREND, malatang, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, jacket, 2, "0.8000", LATEST);
        insertKeywordCategory(malatang, food);
        insertKeywordCategory(jacket, fashion);

        mockMvc.perform(get(URL).param("categoryId", String.valueOf(food)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("마라탕"));
    }

    @Test
    @DisplayName("없는 categoryId 를 주면 404 를 내려준다")
    void returns404ForUnknownCategory() throws Exception {
        mockMvc.perform(get(URL).param("categoryId", "999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.message").value("해당 카테고리를 찾을 수 없습니다."))
                .andExpect(jsonPath("$.details").value(nullValue()));
    }

    @Test
    @DisplayName("badgeType 을 여러 개 주면 고른 뱃지만 가진 키워드와 고른 뱃지를 모두 가진 키워드를 내려주고, 뱃지 없는 키워드는 뺀다")
    void filtersKeywordsWithOnlyOrAllOfSelectedBadges() throws Exception {
        long trendNewOnly = insertKeyword("신규만");
        long risingOnly = insertKeyword("급상승만");
        long trendNewRising = insertKeyword("신규급상승");
        long trendNewSteady = insertKeyword("신규스테디");
        long risingPotentialNew = insertKeyword("급상승포텐셜신규");
        long trendNewRisingSteady = insertKeyword("신규급상승스테디");
        long risingSteadyPotentialNew = insertKeyword("급상승스테디포텐셜신규");
        long allFour = insertKeyword("넷다");
        long noBadge = insertKeyword("뱃지없음");
        long steadyOnly = insertKeyword("스테디만");
        long risingSteadySplit = insertKeyword("급상승스테디나뉨");

        insertBadge(insertSnapshot(RankingType.TREND, trendNewOnly, 1, "0.9900", LATEST), "TREND_NEW");
        insertBadge(insertSnapshot(RankingType.TREND, risingOnly, 2, "0.9800", LATEST), "RISING");
        // 뱃지가 TREND·RISING row 에 나뉘어 있어도 합쳐서 판정한다.
        insertBadge(insertSnapshot(RankingType.TREND, trendNewRising, 3, "0.9700", LATEST), "TREND_NEW");
        insertBadge(insertSnapshot(RankingType.RISING, trendNewRising, 1, "0.9700", LATEST), "RISING");
        long trendNewSteadyRow = insertSnapshot(RankingType.TREND, trendNewSteady, 4, "0.9600", LATEST);
        insertBadge(trendNewSteadyRow, "TREND_NEW");
        insertBadge(trendNewSteadyRow, "STEADY");
        insertBadge(insertSnapshot(RankingType.TREND, risingPotentialNew, 5, "0.9500", LATEST), "RISING");
        insertBadge(insertSnapshot(RankingType.POTENTIAL, risingPotentialNew, 1, "0.9500", LATEST), "POTENTIAL_NEW");
        long trendNewRisingSteadyRow = insertSnapshot(RankingType.TREND, trendNewRisingSteady, 6, "0.9400", LATEST);
        insertBadge(trendNewRisingSteadyRow, "TREND_NEW");
        insertBadge(trendNewRisingSteadyRow, "RISING");
        insertBadge(trendNewRisingSteadyRow, "STEADY");
        long risingSteadyRow = insertSnapshot(RankingType.TREND, risingSteadyPotentialNew, 7, "0.9300", LATEST);
        insertBadge(risingSteadyRow, "RISING");
        insertBadge(risingSteadyRow, "STEADY");
        insertBadge(insertSnapshot(RankingType.POTENTIAL, risingSteadyPotentialNew, 2, "0.9300", LATEST),
                "POTENTIAL_NEW");
        long allFourRow = insertSnapshot(RankingType.TREND, allFour, 8, "0.9200", LATEST);
        insertBadge(allFourRow, "TREND_NEW");
        insertBadge(allFourRow, "RISING");
        insertBadge(allFourRow, "STEADY");
        insertBadge(insertSnapshot(RankingType.POTENTIAL, allFour, 3, "0.9200", LATEST), "POTENTIAL_NEW");
        insertSnapshot(RankingType.TREND, noBadge, 9, "0.9100", LATEST);
        insertBadge(insertSnapshot(RankingType.TREND, steadyOnly, 10, "0.9000", LATEST), "STEADY");
        // 뱃지가 POTENTIAL·RISING row 에 나뉘어 있어도 합쳐서 판정한다. 트렌드 지수가 없어 맨 뒤다.
        insertBadge(insertSnapshot(RankingType.POTENTIAL, risingSteadySplit, 4, "0.8000", LATEST), "STEADY");
        insertBadge(insertSnapshot(RankingType.RISING, risingSteadySplit, 2, "0.8000", LATEST), "RISING");

        // 하나만 고르면 다른 뱃지를 더 가진 키워드도 나온다.
        mockMvc.perform(get(URL).param("badgeType", "TREND_NEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(5))
                .andExpect(jsonPath("$.details.items[*].keywordName").value(contains(
                        "신규만", "신규급상승", "신규스테디", "신규급상승스테디", "넷다")));

        mockMvc.perform(get(URL).param("badgeType", "TREND_NEW,RISING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(5))
                .andExpect(jsonPath("$.details.items[*].keywordName").value(contains(
                        "신규만", "급상승만", "신규급상승", "신규급상승스테디", "넷다")));

        mockMvc.perform(get(URL).param("badgeType", "TREND_NEW,RISING,STEADY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(8))
                .andExpect(jsonPath("$.details.items[*].keywordName").value(contains(
                        "신규만", "급상승만", "신규급상승", "신규스테디", "신규급상승스테디", "넷다",
                        "스테디만", "급상승스테디나뉨")));

        // 같은 뱃지를 여러 번 줘도 한 번으로 친다.
        mockMvc.perform(get(URL).param("badgeType", "TREND_NEW,TREND_NEW,RISING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(5));
    }

    @Test
    @DisplayName("badgeType 은 최신 TREND·POTENTIAL·RISING 스냅샷 row 의 뱃지로 거르고, 이전 스냅샷의 뱃지는 보지 않는다")
    void filtersByBadgesOfLatestSnapshotRowsOnly() throws Exception {
        long trendNew = insertKeyword("트렌드신규");
        long risingBadge = insertKeyword("급상승뱃지");
        long steady = insertKeyword("꾸준함");
        long oldBadge = insertKeyword("어제뱃지");
        insertBadge(insertSnapshot(RankingType.TREND, trendNew, 1, "0.9000", LATEST), "TREND_NEW");
        insertBadge(insertSnapshot(RankingType.POTENTIAL, risingBadge, 1, "0.8000", LATEST), "RISING");
        insertBadge(insertSnapshot(RankingType.RISING, steady, 1, "0.7000", LATEST), "STEADY");
        insertSnapshot(RankingType.TREND, oldBadge, 2, "0.6000", LATEST);
        insertBadge(insertSnapshot(RankingType.TREND, oldBadge, 1, "0.6000", PREVIOUS), "TREND_NEW");

        mockMvc.perform(get(URL).param("badgeType", "TREND_NEW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("트렌드신규"));

        mockMvc.perform(get(URL).param("badgeType", "RISING,STEADY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("급상승뱃지"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("꾸준함"));
    }

    @Test
    @DisplayName("알 수 없는 badgeType 은 400 을 내려준다")
    void rejectsUnknownBadgeType() throws Exception {
        mockMvc.perform(get(URL).param("badgeType", "TREND_NEW,NOPE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @Test
    @DisplayName("지수 범위는 양 끝값을 포함하고, 범위를 좁히면 그 지수가 없는 키워드는 뺀다")
    void filtersByScoreRanges() throws Exception {
        long both = insertKeyword("둘다");
        long trendOnly = insertKeyword("트렌드만");
        long potentialOnly = insertKeyword("포텐셜만");
        insertSnapshot(RankingType.TREND, both, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, both, 2, "0.3000", LATEST);
        insertSnapshot(RankingType.TREND, trendOnly, 2, "0.5000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, potentialOnly, 1, "0.7000", LATEST);

        mockMvc.perform(get(URL).param("trendMin", "50"))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("둘다"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("트렌드만"));

        mockMvc.perform(get(URL).param("trendMax", "50"))
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("트렌드만"));

        mockMvc.perform(get(URL).param("potentialMin", "30").param("potentialMax", "70"))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("둘다"))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("포텐셜만"));
    }

    @Test
    @DisplayName("trendMin 이 trendMax 보다 크면 400 과 보낸 값을 details 로 내려준다")
    void rejectsInvertedTrendRange() throws Exception {
        mockMvc.perform(get(URL).param("trendMin", "90").param("trendMax", "50"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.message").value("trendMin은 trendMax보다 클 수 없습니다."))
                .andExpect(jsonPath("$.details.trendMin").value(90))
                .andExpect(jsonPath("$.details.trendMax").value(50));
    }

    @Test
    @DisplayName("potentialMin 이 potentialMax 보다 크면 400 과 보낸 값을 details 로 내려준다")
    void rejectsInvertedPotentialRange() throws Exception {
        mockMvc.perform(get(URL).param("potentialMin", "80").param("potentialMax", "20"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("potentialMin은 potentialMax보다 클 수 없습니다."))
                .andExpect(jsonPath("$.details.potentialMin").value(80))
                .andExpect(jsonPath("$.details.potentialMax").value(20));
    }

    @ParameterizedTest
    @CsvSource({"trendMin,-1", "trendMax,101", "potentialMin,-1", "potentialMax,101", "trendMin,abc"})
    @DisplayName("지수 범위 값이 0~100 밖이거나 숫자가 아니면 공통 400 을 내려준다")
    void rejectsOutOfRangeScore(String name, String value) throws Exception {
        mockMvc.perform(get(URL).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @Test
    @DisplayName("risingOnly=true 이면 최신 RISING 스냅샷에 든 키워드만 내려준다 (RISING 뱃지와는 별개)")
    void filtersRisingSnapshotKeywords() throws Exception {
        long rising = insertKeyword("라이징랭킹");
        long badgeOnly = insertKeyword("급상승뱃지만");
        insertSnapshot(RankingType.RISING, rising, 1, "0.4000", LATEST);
        insertBadge(insertSnapshot(RankingType.TREND, badgeOnly, 1, "0.9000", LATEST), "RISING");

        mockMvc.perform(get(URL).param("risingOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("라이징랭킹"));
    }

    @Test
    @DisplayName("rankChange 는 직전 스냅샷 순위 - 현재 순위이고, 직전 스냅샷에 없었으면 null 이다")
    void computesRankChangeAgainstPreviousSnapshot() throws Exception {
        long climber = insertKeyword("상승하락");
        long newcomer = insertKeyword("신규");
        insertSnapshot(RankingType.TREND, climber, 7, "0.5000", PREVIOUS);
        insertSnapshot(RankingType.TREND, climber, 5, "0.6000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, climber, 1, "0.5000", PREVIOUS.minusDays(1)); // 직전이 아닌 더 이전
        insertSnapshot(RankingType.POTENTIAL, newcomer, 9, "0.5000", PREVIOUS);
        insertSnapshot(RankingType.POTENTIAL, climber, 1, "0.5000", PREVIOUS);
        insertSnapshot(RankingType.POTENTIAL, climber, 3, "0.4000", LATEST);
        insertSnapshot(RankingType.TREND, newcomer, 1, "0.9000", LATEST);

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].keywordName").value("신규"))
                .andExpect(jsonPath("$.details.items[0].trend.rankChange").value(nullValue()))
                .andExpect(jsonPath("$.details.items[1].keywordName").value("상승하락"))
                .andExpect(jsonPath("$.details.items[1].trend.rankChange").value(2))
                .andExpect(jsonPath("$.details.items[1].potential.rankChange").value(-2));
    }

    @Test
    @DisplayName("badges 는 최신 TREND·POTENTIAL·RISING 스냅샷 row 의 뱃지를 중복 없이 합친 것이다")
    void mergesBadgesOfLatestSnapshotRows() throws Exception {
        long badged = insertKeyword("뱃지많음");
        long plain = insertKeyword("뱃지없음");
        long trendRow = insertSnapshot(RankingType.TREND, badged, 1, "0.9000", LATEST);
        long potentialRow = insertSnapshot(RankingType.POTENTIAL, badged, 1, "0.9000", LATEST);
        long risingRow = insertSnapshot(RankingType.RISING, badged, 1, "0.9000", LATEST);
        insertBadge(trendRow, "TREND_NEW");
        insertBadge(potentialRow, "POTENTIAL_NEW");
        insertBadge(risingRow, "RISING");
        insertBadge(insertSnapshot(RankingType.TREND, badged, 1, "0.9000", PREVIOUS), "STEADY");
        insertSnapshot(RankingType.TREND, plain, 2, "0.8000", LATEST);

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].badges.length()").value(3))
                .andExpect(jsonPath("$.details.items[0].badges[0]").value("TREND_NEW"))
                .andExpect(jsonPath("$.details.items[0].badges[1]").value("POTENTIAL_NEW"))
                .andExpect(jsonPath("$.details.items[0].badges[2]").value("RISING"))
                .andExpect(jsonPath("$.details.items[1].badges").isEmpty());
    }

    @Test
    @DisplayName("categories 는 키워드가 속한 카테고리 이름, relatedKeywords 는 연관도순 최대 4개의 이름이다")
    void includesCategoriesAndTopRelatedKeywords() throws Exception {
        long food = insertCategory("음식");
        long dessert = insertCategory("디저트");
        long chocolate = insertKeyword("두바이 초콜릿");
        long plain = insertKeyword("역방향만");
        insertSnapshot(RankingType.TREND, chocolate, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, plain, 2, "0.8000", LATEST);
        insertKeywordCategory(chocolate, food);
        insertKeywordCategory(chocolate, dessert);
        insertRelation(chocolate, insertKeyword("피스타치오"), "0.9500");
        insertRelation(chocolate, insertKeyword("카다이프"), "0.9000");
        insertRelation(chocolate, insertKeyword("편의점"), "0.5000");
        insertRelation(chocolate, insertKeyword("디저트카페"), "0.7000");
        insertRelation(chocolate, insertKeyword("쿠키"), "0.3000");
        insertRelation(plain, chocolate, "0.9900"); // 관계는 방향이 있다. 이 관계는 "역방향만" 의 연관어다

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].categories.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].categories[0]").value("음식"))
                .andExpect(jsonPath("$.details.items[0].categories[1]").value("디저트"))
                .andExpect(jsonPath("$.details.items[0].relatedKeywords.length()").value(4))
                .andExpect(jsonPath("$.details.items[0].relatedKeywords[0]").value("피스타치오"))
                .andExpect(jsonPath("$.details.items[0].relatedKeywords[1]").value("카다이프"))
                .andExpect(jsonPath("$.details.items[0].relatedKeywords[2]").value("디저트카페"))
                .andExpect(jsonPath("$.details.items[0].relatedKeywords[3]").value("편의점"))
                .andExpect(jsonPath("$.details.items[1].categories").isEmpty())
                .andExpect(jsonPath("$.details.items[1].relatedKeywords.length()").value(1))
                .andExpect(jsonPath("$.details.items[1].relatedKeywords[0]").value("두바이 초콜릿"));
    }

    @Test
    @DisplayName("trendLine 은 snapshotAt - period < measured_at <= snapshotAt (시작 미포함) 의 트렌드 지수를 시간순으로 내려준다")
    void includesTrendLineWithinPeriod() throws Exception {
        long keywordId = insertKeyword("마라탕");
        long noHistory = insertKeyword("이력없음");
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, noHistory, 2, "0.8000", LATEST);
        insertHistory(keywordId, LATEST.minusDays(31), "0.1000");
        insertHistory(keywordId, LATEST.minusDays(8), "0.2000");
        insertHistory(keywordId, LATEST, "0.8234");
        insertHistory(keywordId, LATEST.minusDays(7), "0.3000"); // 7D 시작 시각: 미포함
        insertHistory(keywordId, LATEST.minusDays(6), "0.4000");
        insertHistory(keywordId, LATEST.plusHours(1), "0.9900"); // snapshotAt 이후 측정값은 넣지 않는다

        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].measuredAt").value("2026-07-18T09:00:00"))
                .andExpect(jsonPath("$.details.items[0].trendLine[0].trendScore").value(40.0))
                .andExpect(jsonPath("$.details.items[0].trendLine[1].measuredAt").value("2026-07-24T09:00:00"))
                .andExpect(jsonPath("$.details.items[0].trendLine[1].trendScore").value(82.34))
                .andExpect(jsonPath("$.details.items[1].trendLine").isEmpty());

        mockMvc.perform(get(URL).param("period", "30D"))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(4));

        mockMvc.perform(get(URL).param("period", "90D"))
                .andExpect(jsonPath("$.details.totalElements").value(2))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1D", "7d", "abc"})
    @DisplayName("period 가 7D / 30D / 90D 가 아니면 400 을 내려준다")
    void rejectsUnknownPeriod(String period) throws Exception {
        mockMvc.perform(get(URL).param("period", period))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @Test
    @DisplayName("sort=TREND 는 트렌드 지수가 아니라 TREND 순위순이고, 순위가 없으면 맨 뒤, 그 안에서는 keywordId 순이다")
    void sortsByTrendRankPosition() throws Exception {
        long first = insertKeyword("1위지만지수낮음");
        long second = insertKeyword("2위지만지수높음");
        long potentialOnly = insertKeyword("순위없음A");
        long risingOnly = insertKeyword("순위없음B");
        insertSnapshot(RankingType.TREND, first, 1, "0.3000", LATEST);
        insertSnapshot(RankingType.TREND, second, 2, "0.9000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, potentialOnly, 1, "0.9500", LATEST);
        insertSnapshot(RankingType.RISING, risingOnly, 1, "0.9900", LATEST);

        mockMvc.perform(get(URL).param("sort", "TREND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].keywordId").value(first))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(second))
                .andExpect(jsonPath("$.details.items[2].keywordId").value(potentialOnly))
                .andExpect(jsonPath("$.details.items[3].keywordId").value(risingOnly));
    }

    @Test
    @DisplayName("sort=POTENTIAL 은 Potential 점수가 아니라 POTENTIAL 순위순이고, 순위가 없으면 맨 뒤, 그 안에서는 keywordId 순이다")
    void sortsByPotentialRankPosition() throws Exception {
        long first = insertKeyword("1위지만점수낮음");
        long second = insertKeyword("2위지만점수높음");
        long trendOnly = insertKeyword("순위없음A");
        long risingOnly = insertKeyword("순위없음B");
        insertSnapshot(RankingType.POTENTIAL, first, 1, "0.3000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, second, 2, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, trendOnly, 1, "0.9500", LATEST);
        insertSnapshot(RankingType.RISING, risingOnly, 1, "0.9900", LATEST);

        mockMvc.perform(get(URL).param("sort", "POTENTIAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].keywordId").value(first))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(second))
                .andExpect(jsonPath("$.details.items[2].keywordId").value(trendOnly))
                .andExpect(jsonPath("$.details.items[3].keywordId").value(risingOnly));
    }

    @Test
    @DisplayName("sort=LATEST 는 최초 수집 일시가 최근인 순, 동점이면 keywordId 순이다")
    void sortsByFirstCollectedAt() throws Exception {
        long oldest = insertKeyword("가장오래됨", LocalDateTime.of(2026, 7, 1, 0, 0));
        long newest = insertKeyword("가장최근", LocalDateTime.of(2026, 7, 10, 0, 0));
        long middle = insertKeyword("중간", LocalDateTime.of(2026, 7, 5, 0, 0));
        long tie = insertKeyword("최근동점", LocalDateTime.of(2026, 7, 10, 0, 0));
        insertSnapshot(RankingType.TREND, oldest, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, newest, 2, "0.8000", LATEST);
        insertSnapshot(RankingType.TREND, middle, 3, "0.7000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, tie, 1, "0.6000", LATEST);

        mockMvc.perform(get(URL).param("sort", "LATEST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].keywordId").value(newest))
                .andExpect(jsonPath("$.details.items[1].keywordId").value(tie))
                .andExpect(jsonPath("$.details.items[2].keywordId").value(middle))
                .andExpect(jsonPath("$.details.items[3].keywordId").value(oldest));
    }

    @ParameterizedTest
    @CsvSource({"sort,NAME", "sort,trend", "page,-1", "size,0", "size,101", "size,abc"})
    @DisplayName("sort 가 TREND / POTENTIAL / LATEST 가 아니거나 page·size 가 범위 밖이면 400 을 내려준다")
    void rejectsInvalidSortAndPaging(String name, String value) throws Exception {
        mockMvc.perform(get(URL).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @Test
    @DisplayName("size 의 경계값 1 과 100 은 허용한다")
    void acceptsBoundarySize() throws Exception {
        mockMvc.perform(get(URL).param("size", "1")).andExpect(status().isOk());
        mockMvc.perform(get(URL).param("size", "100")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("date 가 있든 없든 결과 항목 수가 달라도 SQL 실행 수는 같다 (N+1 없음)")
    void issuesSameNumberOfQueriesRegardlessOfPageSize() throws Exception {
        long food = insertCategory("음식");
        for (int i = 1; i <= 6; i++) {
            long keywordId = insertKeyword("키워드" + i);
            insertSnapshot(RankingType.TREND, keywordId, i, "0.5000", PREVIOUS);
            insertBadge(insertSnapshot(RankingType.TREND, keywordId, i, "0.5000", LATEST), "STEADY");
            insertBadge(insertSnapshot(RankingType.POTENTIAL, keywordId, i, "0.5000", LATEST), "POTENTIAL_NEW");
            insertSnapshot(RankingType.POTENTIAL, keywordId, i, "0.5000", PREVIOUS);
            insertKeywordCategory(keywordId, food);
            insertHistory(keywordId, LATEST, "0.5000");
            insertRelation(keywordId, insertKeyword("연관어" + i), "0.5000");
        }

        long oneItem = countStatements(get(URL).param("size", "1"));
        long sixItems = countStatements(get(URL).param("size", "6"));
        long oneItemOnDate = countStatements(get(URL).param("date", "2026-07-23").param("size", "1"));
        long sixItemsOnDate = countStatements(get(URL).param("date", "2026-07-23").param("size", "6"));

        assertThat(sixItems).isEqualTo(oneItem);
        assertThat(sixItemsOnDate).isEqualTo(oneItemOnDate);
    }

    @ParameterizedTest(name = "date={0} 이면 snapshotAt={1}, prevDate={2}, nextDate={3}, 순위={4}")
    @CsvSource(nullValues = "NULL", value = {
            "2026-07-22, 2026-07-21T09:00:00, NULL, 2026-07-23, 3",
            "2026-07-23, 2026-07-23T09:00:00, 2026-07-21, 2026-07-24, 2",
            "2026-08-30, 2026-07-24T09:00:00, 2026-07-23, NULL, 1",
            "9999-12-31, 2026-07-24T09:00:00, 2026-07-23, NULL, 1",
            "NULL, 2026-07-24T09:00:00, 2026-07-23, NULL, 1"})
    @DisplayName("date 의 기준 배치는 그 날짜가 끝나기 전 가장 늦은 배치이고, prevDate·nextDate 는 그 앞뒤로 배치가 있는 날짜다")
    void searchesReferenceBatchOfDate(String date, String snapshotAt, String prevDate, String nextDate,
                                      int rankPosition) throws Exception {
        long keywordId = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, keywordId, 3, "0.3000", LocalDateTime.of(2026, 7, 21, 9, 0));
        insertSnapshot(RankingType.TREND, keywordId, 2, "0.5000", LocalDateTime.of(2026, 7, 23, 9, 0));
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LATEST);

        MockHttpServletRequestBuilder request = get(URL);
        if (date != null) {
            request.param("date", date);
        }
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(snapshotAt))
                .andExpect(jsonPath("$.details.prevDate").value(prevDate == null ? nullValue() : equalTo(prevDate)))
                .andExpect(jsonPath("$.details.nextDate").value(nextDate == null ? nullValue() : equalTo(nextDate)))
                .andExpect(jsonPath("$.details.items[0].trend.rankPosition").value(rankPosition));
    }

    @Test
    @DisplayName("하루에 배치가 여러 번이면 그날 가장 늦은 배치가 기준이고, prevDate·nextDate 는 같은 날짜의 다른 배치를 건너뛴다")
    void usesLastBatchOfDayAndSkipsSameDayBatches() throws Exception {
        long keywordId = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LocalDateTime.of(2026, 7, 22, 23, 0));
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LocalDateTime.of(2026, 7, 23, 0, 0));
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LocalDateTime.of(2026, 7, 23, 23, 0));
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LocalDateTime.of(2026, 7, 24, 0, 0));

        mockMvc.perform(get(URL).param("date", "2026-07-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T23:00:00"))
                .andExpect(jsonPath("$.details.prevDate").value("2026-07-22"))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-07-01", "0001-01-01"})
    @DisplayName("첫 배치보다 이전 날짜면 snapshotAt=null, 빈 목록, nextDate=첫 배치 날짜를 내려준다")
    void returnsEmptyBeforeFirstBatch(String date) throws Exception {
        insertSnapshot(RankingType.TREND, insertKeyword("마라탕"), 1, "0.9000", LATEST);

        mockMvc.perform(get(URL).param("date", date))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.totalElements").value(0))
                .andExpect(jsonPath("$.details.items").isEmpty())
                .andExpect(jsonPath("$.details.prevDate").value(nullValue()))
                .andExpect(jsonPath("$.details.nextDate").value("2026-07-24"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-07-23", "0001-01-01", "9999-12-31"})
    @DisplayName("배치가 하나도 없으면 date 를 줘도 snapshotAt·prevDate·nextDate 가 모두 null 이다")
    void returnsNoDatesWithoutBatches(String date) throws Exception {
        mockMvc.perform(get(URL).param("date", date))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value(nullValue()))
                .andExpect(jsonPath("$.details.prevDate").value(nullValue()))
                .andExpect(jsonPath("$.details.nextDate").value(nullValue()))
                .andExpect(jsonPath("$.details.items").isEmpty());
    }

    @Test
    @DisplayName("date 를 주면 검색 대상·필터·뱃지·risingOnly 가 모두 기준 배치를 따른다")
    void filtersByReferenceBatch() throws Exception {
        long yesterdayOnly = insertKeyword("어제만");
        long todayOnly = insertKeyword("오늘만");
        long rising = insertSnapshot(RankingType.RISING, yesterdayOnly, 1, "0.4000", PREVIOUS);
        insertBadge(rising, "RISING");
        insertSnapshot(RankingType.TREND, yesterdayOnly, 1, "0.8000", PREVIOUS);
        insertSnapshot(RankingType.TREND, todayOnly, 1, "0.9000", LATEST);

        mockMvc.perform(get(URL).param("date", "2026-07-23")
                        .param("risingOnly", "true").param("badgeType", "RISING").param("trendMin", "80"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.totalElements").value(1))
                .andExpect(jsonPath("$.details.items[0].keywordName").value("어제만"))
                .andExpect(jsonPath("$.details.items[0].badges", contains("RISING")))
                .andExpect(jsonPath("$.details.items[0].trend.trendScore").value(80.0));
    }

    @Test
    @DisplayName("date 를 주면 rankChange 는 기준 배치 직전 스냅샷과, trendLine 은 기준 배치 시각까지로 계산한다")
    void comparesAndDrawsTrendLineFromReferenceBatch() throws Exception {
        long keywordId = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, keywordId, 5, "0.5000", PREVIOUS.minusDays(1));
        insertSnapshot(RankingType.TREND, keywordId, 2, "0.8000", PREVIOUS);
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LATEST);
        insertHistory(keywordId, PREVIOUS.minusDays(7), "0.1000");
        insertHistory(keywordId, PREVIOUS.minusDays(1), "0.5000");
        insertHistory(keywordId, PREVIOUS, "0.8000");
        insertHistory(keywordId, LATEST, "0.9000");

        mockMvc.perform(get(URL).param("date", "2026-07-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[0].trend.rankPosition").value(2))
                .andExpect(jsonPath("$.details.items[0].trend.rankChange").value(3))
                .andExpect(jsonPath("$.details.items[0].trendLine.length()").value(2))
                .andExpect(jsonPath("$.details.items[0].trendLine[1].measuredAt").value("2026-07-23T09:00:00"));
    }

    @Test
    @DisplayName("date 를 주면 POTENTIAL 순위·rankChange·점수 범위·sort=POTENTIAL 순서가 기준 배치를 따른다")
    void sortsAndFiltersPotentialByReferenceBatch() throws Exception {
        long first = insertKeyword("어제1위");
        long second = insertKeyword("어제2위");
        insertSnapshot(RankingType.POTENTIAL, first, 3, "0.5000", PREVIOUS.minusDays(1));
        insertSnapshot(RankingType.POTENTIAL, first, 1, "0.8000", PREVIOUS);
        insertSnapshot(RankingType.POTENTIAL, second, 2, "0.6000", PREVIOUS);
        insertSnapshot(RankingType.POTENTIAL, second, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.POTENTIAL, first, 2, "0.7000", LATEST);

        mockMvc.perform(get(URL).param("date", "2026-07-23").param("sort", "POTENTIAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[*].keywordName", contains("어제1위", "어제2위")))
                .andExpect(jsonPath("$.details.items[0].potential.rankPosition").value(1))
                .andExpect(jsonPath("$.details.items[0].potential.rankChange").value(2))
                .andExpect(jsonPath("$.details.items[0].potential.score").value(80.0));
        mockMvc.perform(get(URL).param("date", "2026-07-23").param("potentialMin", "70"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[*].keywordName", contains("어제1위")));
    }

    @Test
    @DisplayName("date 를 주면 TREND 순서가 기준 배치 순위를 따른다")
    void sortsByTrendRankOfReferenceBatch() throws Exception {
        long first = insertKeyword("어제1위");
        long second = insertKeyword("어제2위");
        insertSnapshot(RankingType.TREND, first, 1, "0.8000", PREVIOUS);
        insertSnapshot(RankingType.TREND, second, 2, "0.6000", PREVIOUS);
        insertSnapshot(RankingType.TREND, second, 1, "0.9000", LATEST);
        insertSnapshot(RankingType.TREND, first, 2, "0.7000", LATEST);

        mockMvc.perform(get(URL).param("date", "2026-07-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.items[*].keywordName", contains("어제1위", "어제2위")));
    }

    @Test
    @DisplayName("기준 배치에 그 유형이 0건이면 이전 배치로 돌아가지 않는다")
    void doesNotFallBackWhenTypeIsEmptyInReferenceBatch() throws Exception {
        long keywordId = insertKeyword("마라탕");
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", PREVIOUS.minusDays(1));
        insertSnapshot(RankingType.POTENTIAL, keywordId, 1, "0.7000", PREVIOUS);
        insertSnapshot(RankingType.TREND, keywordId, 1, "0.9000", LATEST);

        mockMvc.perform(get(URL).param("date", "2026-07-23"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.details.snapshotAt").value("2026-07-23T09:00:00"))
                .andExpect(jsonPath("$.details.items[0].trend").value(nullValue()))
                .andExpect(jsonPath("$.details.items[0].potential.rankPosition").value(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13-01", "20260723", "yesterday"})
    @DisplayName("date 가 yyyy-MM-dd 날짜가 아니면 400 을 내려준다")
    void rejectsInvalidDate(String date) throws Exception {
        mockMvc.perform(get(URL).param("date", date))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    private long countStatements(MockHttpServletRequestBuilder request) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(request).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    private long insertKeyword(String name) {
        return insertKeyword(name, LocalDateTime.of(2026, 7, 1, 0, 0));
    }

    private long insertKeyword(String name, LocalDateTime firstCollectedAt) {
        jdbcTemplate.update(
                "INSERT INTO KEYWORD (keyword_name, first_collected_at) VALUES (?, ?)", name, firstCollectedAt);
        return jdbcTemplate.queryForObject("SELECT id FROM KEYWORD WHERE keyword_name = ?", Long.class, name);
    }

    private long insertSnapshot(RankingType rankingType, long keywordId, int rank, String score,
                                LocalDateTime snapshotAt) {
        jdbcTemplate.update(
                "INSERT INTO RANKING_SNAPSHOT (ranking_type, keyword_id, rank_position, trend_score, snapshot_at)"
                        + " VALUES (?, ?, ?, ?, ?)",
                rankingType.name(), keywordId, rank, new BigDecimal(score), snapshotAt);
        return jdbcTemplate.queryForObject(
                "SELECT id FROM RANKING_SNAPSHOT WHERE ranking_type = ? AND keyword_id = ? AND snapshot_at = ?",
                Long.class, rankingType.name(), keywordId, snapshotAt);
    }

    private void insertRelation(long keywordId, long relatedKeywordId, String relevance) {
        jdbcTemplate.update(
                "INSERT INTO KEYWORD_RELATION (keyword_id, related_keyword_id, relevance_score) VALUES (?, ?, ?)",
                keywordId, relatedKeywordId, new BigDecimal(relevance));
    }

    private long insertCategory(String name) {
        jdbcTemplate.update("INSERT INTO CATEGORY (name) VALUES (?)", name);
        return jdbcTemplate.queryForObject("SELECT id FROM CATEGORY WHERE name = ?", Long.class, name);
    }

    private void insertKeywordCategory(long keywordId, long categoryId) {
        jdbcTemplate.update("INSERT INTO KEYWORD_CATEGORY (keyword_id, category_id) VALUES (?, ?)", keywordId, categoryId);
    }

    private void insertBadge(long rankingSnapshotId, String badgeType) {
        jdbcTemplate.update(
                "INSERT INTO RANKING_SNAPSHOT_BADGE (ranking_snapshot_id, badge_type) VALUES (?, ?)",
                rankingSnapshotId, badgeType);
    }

    private void insertHistory(long keywordId, LocalDateTime measuredAt, String score) {
        jdbcTemplate.update(
                "INSERT INTO TREND_INDEX_HISTORY (keyword_id, measured_at, trend_score) VALUES (?, ?, ?)",
                keywordId, measuredAt, new BigDecimal(score));
    }
}
