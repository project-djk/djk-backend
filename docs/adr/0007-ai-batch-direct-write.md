# ADR-0007: AI 배치가 서비스 DB에 직접 저장하고, Spring은 조회만 한다

- 상태: 확정 (일부 미확정 항목은 아래 "미확정"에 둔다)
- 날짜: 2026-12-04 (2026-12-07 예측 테이블을 RDS의 `KEYWORD_FORECAST` 기준으로 수정, AI 파트 확인 사항 반영)
- 담당: 김송은
- 대체: ADR-0003, ADR-0001 결정 9

## 배경

AI 파트의 Batch Worker(ECS 태스크를 EventBridge가 주기적으로 실행, BERTrend + 예측 모델)가 배치 결과를 RDS MySQL(`djk`)에 직접 기록하는 구조로 확정됐다. 화면에 필요한 데이터는 모두 Spring API가 제공한다.

ADR-0003은 "AI 서버는 DB에 쓰지 않고 Spring 수집 API로 결과를 넘긴다"로 정했다. ADR-0001 결정 9는 트렌드 지수 예측치를 DB에 두지 않고 FastAPI에서 실시간으로 받기로 했다. 둘 다 이 구조와 맞지 않는다.

예측 테이블은 AI 파트가 먼저 RDS에 `KEYWORD_FORECAST`로 만들어 데이터를 쌓고 있다(2026-12-07 기준 1천 건 이상). 2026-12-07에 RDS 스키마를 mysqldump로 확인했고, 기존 7개 테이블은 노션 「DB 스키마 최종본」·`docs/schema.sql`과 일치한다.

## 결정

1. **AI Batch Worker가 서비스 DB(RDS MySQL)에 결과를 직접 저장한다.** 대상은 `KEYWORD`, `KEYWORD_CATEGORY`, `CATEGORY`, `TREND_INDEX_HISTORY`, `RANKING_SNAPSHOT`, `RANKING_SNAPSHOT_BADGE`, `KEYWORD_RELATION`, `KEYWORD_FORECAST` 이다.
2. **Spring은 이 테이블들을 조회만 한다.** AI 결과를 받는 수집 API는 만들지 않는다.
3. **트렌드 지수 예측값은 AI가 만든 `KEYWORD_FORECAST`에 누적 저장되고 Spring이 읽는다.**
   - 이미 운영 중이므로 테이블 이름과 구조는 **RDS에 있는 것을 기준**으로 한다. `docs/schema.sql`은 RDS 정의를 그대로 옮긴다. 이전 초안(`TREND_INDEX_FORECAST`, `model_name`)은 폐기한다.
   - 덮어쓰지 않고 `forecasted_at`(예측 기준 시점 = 그 배치의 `RANKING_SNAPSHOT.snapshot_at`)별로 쌓는다. `UNIQUE (keyword_id, forecasted_at, target_at)`.
   - 그래프(`/keywords/{id}/trend-index`)의 `forecast`는 **최신 배치**의 예측, 즉 `forecasted_at` = 최신 배치 시각(결정 4)인 row를 `target_at` 순으로 읽고, 응답의 `measuredAt`에 `target_at`을 담는다. 최신 배치가 그 키워드를 예측하지 않았으면 이전 배치로 돌아가지 않고 빈 배열이다. (키워드별 `MAX(forecasted_at)`을 쓰면 오래된 예측이 그대로 보여서 쓰지 않는다. 테이블 전체의 `MAX(forecasted_at)`은 이 컬럼으로 시작하는 인덱스가 없어 쓰지 않는다.) `score_low`/`score_high`(예측 구간)는 엔티티에만 매핑하고 응답에는 아직 넣지 않는다.
   - `target_at`은 `TREND_INDEX_HISTORY.measured_at`과 같은 기준 시각이다. 나중에 둘을 조인해 예측 오차·적중률을 계산한다.
   - `(keyword_id, forecasted_at)` 조회는 UNIQUE 키의 앞부분으로 처리하므로 별도 인덱스를 두지 않는다.
   - FastAPI 실시간 예측 조회는 하지 않는다.
4. **AI 배치는 스냅샷 하나를 한 트랜잭션으로 저장한다** (2026-12-07 AI 파트 확인). TREND·RISING·POTENTIAL 랭킹과 뱃지를 모두 넣고 마지막에 한 번 commit한다. 커밋 전 row는 조회에 보이지 않으므로 최신 스냅샷은 항상 완결된 결과다. 따라서 **완료 표시 컬럼·테이블은 만들지 않고**, Spring은 지금처럼 최신 `snapshot_at` 기준으로 읽는다.
   - **`KEYWORD_FORECAST` 예측의 commit 범위는 확인 대기다.** 데이터상으로는 예측이 같은 배치의 랭킹과 같은 초에 저장되어 있고, 예측의 `forecasted_at`은 그 배치의 `snapshot_at`과 같다. 하지만 예측이 랭킹·뱃지와 같은 트랜잭션에서 commit되는지는 AI 파트 확인 전이다 (미확정 참고).
   - RDS 데이터로도 확인했다: 스냅샷 40개(10/27~12/05)가 빠진 날 없이 들어가 있고, 일부만 들어간 흔적이 없다.
   - **"최신"은 유형별이 아니라 최신 배치 하나다** (2026-12-07 결정). 최신 배치 시각 = 세 유형의 `MAX(snapshot_at)` 중 가장 늦은 값이고, 모든 조회(랭킹, 추천 검색어, 키워드 상세·검색·뱃지)가 이 시각의 row만 본다. POTENTIAL·RISING이 0건인 배치는 정상이므로, 그 유형은 이전 배치로 돌아가지 않고 **빈 목록**이다. 랭킹 API의 `snapshotAt`은 이때도 최신 배치 시각이고, 스냅샷이 하나도 없을 때만 null이다. (2026-12-08 갱신: 랭킹 API는 없어졌고, 상세 검색은 `date`를 주면 최신 배치 대신 기준 배치를 본다. 같은 시각을 세 유형에 쓰고 0건인 유형이 이전 배치로 돌아가지 않는 규칙은 기준 배치에도 그대로 적용한다. ADR-0011)
   - 순위 변화의 "직전 스냅샷"은 지금처럼 같은 유형에서 `snapshot_at < 최신 배치 시각` 중 최댓값이다. 그 유형이 몇 배치 비어 있었다면 그보다 앞선 배치와 비교한다.
5. **AI 배치는 1시간마다 돈다** (2026-12-07 AI 파트 확인). 다만 스냅샷(`snapshot_at`)이 1시간 단위로 쌓이는지, 하루 단위 스냅샷을 갱신하는지는 확인 전이다 (미확정). 지금 데이터의 `snapshot_at`은 매일 00:00이다.
   - Spring은 스냅샷 간격을 가정하지 않는다. "직전 스냅샷"은 날짜 계산이 아니라 같은 유형에서 `snapshot_at < 현재 snapshot_at` 중 최댓값이다. 코드에 있는 `minusDays`는 모두 `period`(7D·14D·30D·90D) 조회 기간 계산이고 스냅샷 간격과 무관하다.
6. **`KEYWORD_FORECAST`에 CHECK와 `model_name`은 추가하지 않는다** (2026-12-07 확정). 점수 0~1, `horizon` 1~7, `score_low ≤ predicted_score ≤ score_high` 모두 제약으로 강제하지 않는다. 예측값이 하한~상한 밖인 row(확인 시점 1057행 중 122행)도 정상 데이터이므로, 코드에서도 이 순서를 검증하거나 예외를 던지지 않는다. `schema.sql`은 RDS 정의와 완전히 같게 유지한다.
7. **스키마 변경은 노션 「DB 스키마 최종본」과 `docs/schema.sql`을 함께 고치고 상대 파트에 공지한다.**
8. **Spring의 `spring.jpa.hibernate.ddl-auto`는 `validate`(또는 `none`)로 둔다.** Spring이 공유 테이블을 바꾸지 않는다.

## 검토한 대안

- (a) **Spring 수집 API로 결과를 받기** (ADR-0003 방향): Spring이 트랜잭션 경계를 쥐어 스냅샷 일관성을 보장할 수 있다. 하지만 AI 배치 쪽에 API 클라이언트·재시도·인증이 생기고, 대량 row를 HTTP로 넘겨야 하며, 수집 API 스펙을 두 파트가 따로 맞춰야 한다. AI 파트가 이미 직접 저장 구조로 확정해 채택하지 않았다.
- (b) **AI 배치가 DB에 직접 저장** (채택): 경로가 가장 단순하고, 화면 API는 지금처럼 DB만 읽으면 된다. 대가는 아래 "결과·위험"이다.
- (c) **예측값을 FastAPI에 실시간으로 묻기** (기존 명세): 요청마다 AI 서버를 호출해 지연과 장애가 그래프 API로 번지고, 과거 예측이 남지 않아 오차를 평가할 수 없다. 배치 구조에서는 상시 떠 있는 추론 서버도 없다.

## 결과·위험

- **스냅샷 일관성은 AI 배치의 트랜잭션에 기댄다.** 조회 API는 "최신 스냅샷 = 세 유형 전체에서 가장 늦은 배치 시각(최신 배치)에 속하는 row", "최신 예측 = `forecasted_at` = 최신 배치 시각"으로 읽는다. 최신 배치에 없는 유형은 이전 배치 row를 돌려주지 않고 빈 결과다 (결정 4). AI 배치가 나눠 커밋하도록 바뀌면 일부만 들어간 결과가 최신으로 보이므로, 그때는 이 ADR을 다시 열고 완료 표시를 검토한다.
- **예측이 랭킹과 따로 commit되면 잠깐 예측이 비어 보일 수 있다.** 그래프는 `forecasted_at` = 최신 배치 시각인 예측만 읽으므로, 랭킹이 먼저 commit되고 예측이 아직이면 그 사이에는 `forecast`가 빈 배열이다. 이전 배치의 예측이 섞여 보이지는 않는다. commit 범위가 확인되면 이 항목을 정리한다.
- **어떤 유형이 0건인 배치가 정상적으로 있다.** 데이터가 아직 적어 POTENTIAL은 40일 중 6일만 있고, RISING도 0건인 날이 있다. 그런 날 해당 화면은 빈 목록이다(결정 4).
- **한 배치의 세 유형이 같은 `snapshot_at`을 쓴다는 전제에 기댄다.** 유형마다 다른 시각으로 저장되면 가장 늦은 시각의 유형만 보이고 나머지는 빈 목록이 된다. AI 배치의 저장 방식이 바뀌면 이 ADR을 다시 연다.
- **스키마를 바꾸면 양쪽이 깨질 수 있다.** Spring은 `ddl-auto=validate`라 엔티티와 테이블이 어긋나면 기동하지 않는다. `validate`는 테이블·컬럼 존재와 타입만 보고 NULL 허용 여부는 보지 않으므로, nullable은 엔티티를 RDS 정의와 손으로 맞춰 둔다. 운영 DB(RDS)는 `schema.sql`이 자동 적용되지 않는다.
- **`KEYWORD_FORECAST`만 다른 테이블과 무결성 규칙이 다르다.** 다른 테이블은 FK가 `ON DELETE CASCADE`이고 점수에 0~1 CHECK가 있지만, `KEYWORD_FORECAST`는 둘 다 없다. 범위를 벗어난 값은 DB가 막지 않으므로 값의 정확성은 AI 배치가 책임진다. CASCADE가 없어 예측이 있는 키워드는 예측을 먼저 지워야 삭제된다.
- 수집 API와 내부 API Key 인증(ADR-0003 결과의 별도 이슈)은 만들지 않는다.

## 미확정 (결정 시 이 ADR 또는 새 ADR에 반영)

- **`KEYWORD_FORECAST` 예측의 commit 범위.** 데이터상 랭킹과 같은 초에 저장되어 있지만, 랭킹·뱃지와 같은 트랜잭션인지는 AI 파트 확인 대기다 (결정 4).

- **`POTENTIAL` 랭킹 선정 기준** (예측 인기도 상승폭 등). AI 파트가 정한다. 지금 POTENTIAL이 드문 것은 기준 문제가 아니라 수집 데이터가 아직 적어서다.
- **스냅샷 단위 (1시간 vs 1일).** 배치는 1시간마다 도는 것으로 확정됐지만, 스냅샷이 1시간마다 새로 쌓이는지 하루 단위 스냅샷을 갱신하는지는 확인이 필요하다. 확정되면 `RANKING_SNAPSHOT.snapshot_at` 설명의 "현재 1일 1회"와 `CONTEXT.md`의 집계 설명을 고친다. 1시간 단위가 되면 "직전 스냅샷 대비" 순위 변화는 1시간 전 대비가 되고, RISING 뱃지의 "한 iteration 변화량" 기준도 다시 봐야 한다.
