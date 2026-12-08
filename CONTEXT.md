# CONTEXT — 도메인 용어집

코드, 이슈, 대화에서 같은 말을 같은 뜻으로 쓰기 위한 문서다. 새 용어가 생기면 여기에 추가한다.

## 핵심 개념

| 용어 | 뜻 | 코드/DB |
| --- | --- | --- |
| 키워드 | 서비스가 수집·추적하는 트렌드 후보 단어 | `KEYWORD` |
| 트렌드 지수 | 키워드의 트렌드 강도. DB는 0~1, API는 0~100 | `trend_score` |
| 집계(iteration) | 랭킹을 한 번 계산하는 AI 배치. 배치는 1시간마다 돌고, 스냅샷 단위(1시간/1일)는 확인 중이다. 현재 데이터는 1일 1회(00:00) (ADR-0007) | `snapshot_at` |
| 스냅샷 | 한 번의 집계 결과로 저장된 랭킹 row 묶음. 엔티티 `RankingSnapshot` 은 스냅샷 전체가 아니라 스냅샷의 row 하나다 | `RANKING_SNAPSHOT` |
| 최신 배치 | `snapshot_at`이 가장 늦은 배치. 한 배치는 TREND·RISING·POTENTIAL과 뱃지를 같은 `snapshot_at`으로 한 트랜잭션에 저장하므로 항상 완결된 결과다 (ADR-0007) | `snapshot_at` |
| 최신 스냅샷 | 최신 배치에서 한 랭킹 유형의 row 묶음. 그 유형이 최신 배치에 0건이면 이전 배치로 돌아가지 않고 비어 있다 | `snapshot_at` |
| 기준 날짜 | 상세 검색의 `date` 파라미터(`YYYY-MM-DD`, KST). 그 날짜의 결과를 보고 싶을 때 준다. 없으면 최신 배치 기준이다 (ADR-0011) | `date` |
| 기준 배치 | 상세 검색이 실제로 쓰는 배치. 기준 날짜가 없으면 최신 배치, 있으면 그 날짜가 끝나기 전(다음 날 00:00 미만)의 가장 늦은 배치다. 그날 배치가 없으면 이전 가장 가까운 배치가 된다. 검색 대상·순위·순위 변화·뱃지·추이가 모두 이 배치 기준이고, 연관어만 최신 값이다 (ADR-0011) | `snapshotAt` |
| 이전·다음 배치 날짜 | 기준 배치보다 이전·이후 날짜 가운데 배치가 있는 가장 가까운 날짜. 같은 날짜의 다른 배치는 건너뛴다. 날짜 이동(‹ ›)용이고 없으면 null이다 (ADR-0011) | `prevDate` / `nextDate` |
| 추천 검색어 | 메인 화면에 노출되는 키워드 목록. `TREND` 최신 스냅샷의 1위부터 순서대로 N개(기본 10)이며, 걸러내는 규칙은 없다 | `/keywords/recommended` |
| 트렌드 지수 예측 | AI 배치가 만든 키워드별 미래 트렌드 지수(0~1). 덮어쓰지 않고 예측 기준 시점별로 쌓는다. 그래프는 가장 최근 예측만 쓴다. CASCADE·CHECK 가 없다 (ADR-0007) | `KEYWORD_FORECAST` |
| 예측 기준 시점 | 예측을 만든 배치의 집계 시점. 그 배치의 `RANKING_SNAPSHOT.snapshot_at`과 같고, 한 번의 예측에 속한 row 는 모두 같은 값이다. "최신 예측" = `forecasted_at`이 최신 배치 시각인 예측. 최신 배치에 없는 키워드는 예측이 없다 | `forecasted_at` |
| 예측 대상 날짜 | 그 예측이 가리키는 미래 시각. `TREND_INDEX_HISTORY.measured_at`과 같은 기준이라, 둘을 조인해 예측 오차를 잰다. API 응답에서는 `forecast[].measuredAt` | `target_at` |
| 예측 거리 | 예측 기준 시점으로부터 며칠 뒤를 예측했는지 (1~7). `target_at` = `forecasted_at` + `horizon`일 | `horizon` |
| 예측 구간 | 예측의 하한(10% 분위)·상한(90% 분위). 비어 있을 수 있고, API 응답에는 아직 쓰지 않는다. 예측값이 이 구간 밖이어도 정상 데이터다 | `score_low` / `score_high` |
| 연관도 | 두 키워드가 얼마나 관련 있는지 (0~1) | `relevance_score` |
| 연관어 그래프 단계 | 연관어 그래프에서 기준 키워드로부터 떨어진 거리. 기준 키워드 0, 연관어 1~3. 같은 키워드는 처음 발견된 가장 얕은 단계 하나만 갖는다 (ADR-0009) | `depth` |
| Potential 점수 | `POTENTIAL` 스냅샷 row에 기록된 트렌드 지수. 스케일은 트렌드 지수와 같다 | `potential.score` |
| 순위 변화 | 같은 랭킹 유형의 직전 스냅샷 순위 − 현재 순위. 양수가 상승이다. 직전 스냅샷에 없었으면 값이 없다 | `rankChange` |
| 검색 지수 | 키워드 상세 조회의 `searchScore`. 최신 `TREND` 스냅샷 row의 트렌드 지수이며, TREND 랭킹 밖이면 값이 없다. 변화량(`searchScoreChange`)은 직전 `TREND` 스냅샷 대비 지수 차이다 | `/keywords/{keywordId}` |
| 뱃지 필터 | 상세 검색의 `badgeType`. 키워드의 뱃지(기준 배치 TREND·POTENTIAL·RISING 스냅샷 row 의 뱃지를 합친 것)가 고른 뱃지만으로 이뤄졌거나, 고른 뱃지를 모두 포함하면 남긴다. 뱃지 없는 키워드는 빠진다. OR 이 아니다 (ADR-0010) | `/keywords/search?badgeType=` |
| 검색 대상 키워드 | 기준 배치의 `TREND`·`POTENTIAL`·`RISING` 스냅샷 중 하나 이상에 든 키워드. 상세 검색은 이 안에서만 찾는다. 기준 배치에 없는 키워드는 내려주지 않는다 (ADR-0011) | `/keywords/search` |

## 랭킹 유형 (`ranking_type`)

| 값 | 화면 | 설명 |
| --- | --- | --- |
| `TREND` | 2 트렌드 랭킹 | 트렌드 지수 기준 TOP100. 화면은 상세 검색 `sort=TREND`로 그린다. 메인 추천 검색어(TOP10)도 이 값의 최신 스냅샷에서 가져온다 |
| `RISING` | 3 Rising Trend | 변화량이 큰 키워드. 순위순 목록은 제공하지 않고, 상세 검색의 `risingOnly`와 급상승 뱃지 칩으로만 쓴다. 급상승 뱃지와의 구분은 팀 확정 필요 |
| `POTENTIAL` | 4 Potential Trend | 잠재 트렌드. 화면은 상세 검색 `sort=POTENTIAL`로 그린다 |

## 뱃지 (`badge_type`)

랭킹 스냅샷 row에 붙는다. 한 row가 여러 뱃지를 동시에 가질 수 있다.

| 값 | 조건 |
| --- | --- |
| `TREND_NEW` | 트렌드 랭킹 TOP100에 신규 진입 |
| `POTENTIAL_NEW` | 포텐셜 랭킹 TOP100에 신규 진입 |
| `TREND_REENTER` | 트렌드 랭킹 TOP100에 재진입 |
| `POTENTIAL_REENTER` | 포텐셜 랭킹 TOP100에 재진입 |
| `RISING` | 한 iteration 변화량이 10 이상 (임시 기준) |
| `STEADY` | 트렌드 랭킹 TOP100에 일주일 이상 유지 (임시 기준) |

## 헷갈리기 쉬운 것

- **신규 진입 vs 재진입**: 직전 스냅샷에 없었더라도 과거에 순위권에 든 적이 있으면 재진입이다. 순위권 이탈 일자는 `KEYWORD.trend_last_ranked_out_at` / `potential_last_ranked_out_at` 에 기록한다.
- **`snapshot_at` vs `created_at`**: `snapshot_at`은 "어느 집계의 결과인지"(한 집계의 모든 row가 같은 값), `created_at`은 "DB에 실제로 들어간 시각"이다. 조회와 비교는 `snapshot_at` 기준이다.
- **점수 스케일**: DB 0~1, API 0~100. 변환 위치는 응답 DTO 생성부 한 곳이다. 예측값(`predicted_score`)도 같다.
- **`forecasted_at` vs `target_at`**: `forecasted_at`은 "언제 만든 예측인지", `target_at`은 "언제를 예측한 것인지"다. 최신 예측은 `forecasted_at` = 최신 배치 시각으로 고르고, 그래프의 x축은 `target_at`이다.
- **쓰는 쪽과 읽는 쪽**: 서비스 테이블은 AI 배치가 쓰고 Spring은 읽기만 한다. 수집 API는 없다 (ADR-0007).
