# ADR-0008: 트렌드·포텐셜 랭킹은 순위 없는 키워드를 뒤에 이어붙여 반환한다

- 상태: 폐기(ADR-0011). 랭킹 API를 없애면서 순위 없는 키워드 이어붙이기도 함께 없앴다
- 날짜: 2026-12-08
- 담당: 김송은
- 이슈: #27

## 배경

트렌드 랭킹(`GET /api/v1/rankings/trend`)과 포텐셜 트렌드(`GET /api/v1/rankings/potential`)는 최신 배치의 그 유형 `RANKING_SNAPSHOT` row가 있는 키워드만 반환했다. 지금은 수집된 키워드 수가 적고 스냅샷에 들지 않은 키워드가 많아서 응답이 10개도 되지 않는다. 순위 없는 키워드를 조회하는 엔드포인트도 없다.

`rank_position`은 NOT NULL이다. 그래서 "순위 없는 키워드"는 rank가 NULL인 row가 아니다. **`KEYWORD`에는 있지만 최신 배치의 그 유형 스냅샷에 row가 없는 키워드**를 말한다.

## 결정

1. **TREND·POTENTIAL은 순위 있는 키워드를 순위 순으로 먼저, 순위 없는 키워드를 그 뒤에 이어붙여 한 목록으로 반환한다.** 프론트가 두 API를 합치지 않도록 정렬·병합·페이지네이션을 백엔드에서 끝낸다. RISING과 추천 검색어는 바꾸지 않는다.
2. **정렬 순서**: `rank_position` 오름차순(순위 없는 키워드는 맨 뒤) → 순위 없는 키워드는 최신 트렌드 지수 내림차순(지수가 없으면 맨 뒤) → `keyword_id` 오름차순. 두 유형 모두 같은 보조 기준을 쓴다.
3. **순위 없는 키워드의 지수**는 `measured_at <= snapshotAt`인 가장 최근 `TREND_INDEX_HISTORY.trend_score`다. 이력이 없는 키워드도 결과에서 빼지 않는다. 지수가 `null`인 채로 맨 뒤에 둔다.
4. **쿼리**는 `KEYWORD` 기준 단일 쿼리 하나와, 같은 조건의 count 쿼리 하나다. 단일 쿼리는 최신 배치의 그 유형 스냅샷과, 키워드별 최신 이력(상관 서브쿼리 `max(measured_at)`)을 LEFT JOIN하고 위 순서로 `ORDER BY` + `LIMIT/OFFSET`한다. 키워드당 row가 최대 하나이고 순서가 전순서라서, 페이지 경계가 순위 있는/없는 구간에 걸쳐도 결과가 빠지거나 겹치지 않는다.
5. **최신 배치에 그 유형이 0건이면** 이전 배치로 돌아가지 않고 모든 키워드를 순위 없는 키워드로 반환한다. **스냅샷이 하나도 없으면** `snapshotAt=null`이고, 지수와 `trendLine`의 기준 시각은 전체 이력의 가장 최근 `measured_at`이다.
6. **응답**에는 필드를 추가하지 않는다. 순위 없는 키워드는 `rankPosition: null`, `rankChange: null`이다. 뱃지는 기존대로 최신 배치 세 유형 row에서 모으므로, 순위 없는 키워드에도 다른 유형의 뱃지가 붙을 수 있다. `totalElements`는 조건에 맞는 키워드 전체 수다.
7. `categoryId` 필터는 순위 없는 키워드에도 똑같이 적용한다.

## 검토한 대안

- 전체 키워드 조회 API를 따로 만들고 프론트에서 합치기: 페이지 경계 처리와 정렬 규칙이 프론트로 넘어가서 제외했다.
- 순위 있는 목록과 순위 없는 목록을 두 쿼리로 나눠 애플리케이션에서 이어붙이기: offset이 경계를 넘을 때마다 두 쿼리의 offset·limit를 다시 계산해야 한다. 단일 쿼리 하나로 충분하다.
- 순위 없는 키워드에 `isRanked` 플래그 추가: `rankPosition == null`과 같은 정보라서 넣지 않았다.
- POTENTIAL의 보조 기준을 증가량(`change_rate`)이나 등록일로 두기: `change_rate`는 NULL일 수 있고, 기준이 둘이 되면 명세가 복잡해진다. 데이터가 쌓이면 다시 검토한다.

## 결과

- 응답의 `rankPosition`이 nullable이 된다(TREND·POTENTIAL). 프론트는 `null`이면 순위 없음으로 표시한다.
- 응답의 `totalElements`가 스냅샷 row 수에서 키워드 수로 바뀐다. 키워드가 많아지면 응답 끝에 순위 없는 키워드가 길게 붙는다. 그때 제외 조건(예: 최근 N일 이력 없음)을 다시 검토한다.
- 실행 계획을 확인했다 (2026-12-08). 측정 환경은 MySQL 8.0, Hibernate가 생성한 SQL 그대로, `ANALYZE TABLE` 후다. 데이터는 키워드 2,000개, 키워드당 이력 30행(총 60,000행), TREND 스냅샷 100행씩 2개 배치다.
  - 최신 이력 서브쿼리 `max(measured_at)`는 `uk_trend_history_keyword_measured`로 covering index lookup을 한다. 이력 행 조인은 같은 인덱스로 `eq_ref`, 스냅샷 조인은 `uk_ranking_type_snapshot_keyword`로 `eq_ref`, 카테고리 필터는 `idx_keyword_category_category`를 쓴다.
  - `KEYWORD`는 전체 스캔 후 filesort한다. 정렬 키가 조인한 값(순위, 최신 지수)이라 피할 수 없다. 정렬은 offset+limit개만 남기는 방식이다.
  - 실측: 필터 없이 offset 100에서 104ms, 카테고리 필터(키워드 1,000개)에서 44ms, count는 2.7ms다.
  - 상관 서브쿼리는 MySQL이 ON 절에서 인덱스 키를 만들 때와 필터할 때 따로 평가해서 키워드당 3번 실행된다. 전체 시간의 대부분이 여기서 나오고, 키워드 수에 비례해 늘어난다(키워드 2만 개면 약 1초로 추정).
- **다시 볼 기준**: 키워드가 1만 개를 넘거나 랭킹 API 응답이 500ms를 넘으면 쿼리를 바꾼다. 최신 이력을 `LATERAL` 파생 테이블이나 `ORDER BY measured_at DESC LIMIT 1` 서브쿼리로 한 번만 읽도록 하고(JPQL로는 어려워 네이티브 쿼리), 그래도 부족하면 키워드별 최신 지수를 따로 저장하는 방안을 검토한다.
