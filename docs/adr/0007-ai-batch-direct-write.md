# ADR-0007: AI 배치가 서비스 DB에 직접 저장하고, Spring은 조회만 한다

- 상태: 확정 (일부 미확정 항목은 아래 "미확정"에 둔다)
- 날짜: 2026-12-04
- 담당: 김송은
- 대체: ADR-0003, ADR-0001 결정 9

## 배경

AI 파트의 Batch Worker(ECS 태스크를 EventBridge가 주기적으로 실행, BERTrend + 예측 모델)가 배치 결과를 DB에 직접 기록하는 구조로 확정됐다. 화면에 필요한 데이터는 모두 Spring API가 제공한다.

ADR-0003은 "AI 서버는 DB에 쓰지 않고 Spring 수집 API로 결과를 넘긴다"로 정했고, ADR-0001 결정 9는 트렌드 지수 예측치를 DB에 두지 않고 FastAPI에서 실시간으로 받기로 했다. 둘 다 이 구조와 맞지 않는다.

## 결정

1. **AI Batch Worker가 서비스 MySQL에 결과를 직접 저장한다.** 대상은 `docs/schema.sql`의 `KEYWORD`, `KEYWORD_CATEGORY`, `CATEGORY`, `TREND_INDEX_HISTORY`, `TREND_INDEX_FORECAST`, `RANKING_SNAPSHOT`, `RANKING_SNAPSHOT_BADGE`, `KEYWORD_RELATION` 이다.
2. **Spring은 이 테이블들을 조회만 한다.** AI 결과를 받는 수집 API는 만들지 않는다.
3. **트렌드 지수 예측값은 `TREND_INDEX_FORECAST`에 누적 저장하고 Spring이 읽는다.**
   - 덮어쓰지 않고 `forecasted_at`(예측을 만든 배치의 집계 시점)별로 쌓는다. `UNIQUE (keyword_id, forecasted_at, target_at)`.
   - 그래프(`/keywords/{id}/trend-index`)의 `forecast`는 키워드의 가장 최근 `forecasted_at` 예측을 `target_at` 순으로 읽고, 응답의 `measuredAt`에 `target_at`을 담는다. 예측이 없으면 빈 배열이다.
   - `target_at`은 `TREND_INDEX_HISTORY.measured_at`과 같은 기준 시각으로 저장한다. 나중에 둘을 조인해 예측 오차·적중률을 계산한다.
   - FastAPI 실시간 예측 조회는 하지 않는다.
4. **스키마의 주인은 백엔드다.** 변경은 노션 「DB 스키마 최종본」과 `docs/schema.sql`을 함께 고치고 AI 파트에 공지한다.
5. **AI 배치는 1일 1회 돈다** (2026-12-04 확정). 한 배치가 랭킹 스냅샷(`snapshot_at`)과 예측(`forecasted_at`)을 하루 한 번 만든다. 따라서 "직전 스냅샷 대비" 순위 변화는 전날 대비이고, RISING 뱃지의 "한 iteration"도 하루다.
6. **Spring의 `spring.jpa.hibernate.ddl-auto`는 `validate`(또는 `none`)로 둔다.** Spring이 공유 테이블을 바꾸지 않는다.

## 검토한 대안

- (a) **Spring 수집 API로 결과를 받기** (ADR-0003 방향): Spring이 트랜잭션 경계를 쥐어 스냅샷 일관성을 보장할 수 있다. 하지만 AI 배치 쪽에 API 클라이언트·재시도·인증이 생기고, 대량 row를 HTTP로 넘겨야 하며, 수집 API 스펙을 두 파트가 따로 맞춰야 한다. AI 파트가 이미 직접 저장 구조로 확정해 채택하지 않았다.
- (b) **AI 배치가 DB에 직접 저장** (채택): 경로가 가장 단순하고, 화면 API는 지금처럼 DB만 읽으면 된다. 대가는 아래 "결과·위험"이다.
- (c) **예측값을 FastAPI에 실시간으로 묻기** (기존 명세): 요청마다 AI 서버를 호출해 지연과 장애가 그래프 API로 번지고, 과거 예측이 남지 않아 오차를 평가할 수 없다. 배치 구조에서는 상시 떠 있는 추론 서버도 없다.

## 결과·위험

- **스냅샷 일관성 책임이 AI 배치로 넘어간다.** 조회 API는 "최신 스냅샷 = `ranking_type`별 `MAX(snapshot_at)`", "최신 예측 = 키워드별 `MAX(forecasted_at)`"으로 읽으므로, 한 집계·예측이 나뉘어 커밋되면 일부만 들어간 결과가 최신으로 보인다. "한 스냅샷(한 `ranking_type` + 한 `snapshot_at`)과 그 뱃지, 한 키워드의 한 예측은 한 트랜잭션으로 저장"을 AI 파트와 합의해야 한다 (미확정).
- **스키마를 바꾸면 양쪽이 깨질 수 있다.** Spring은 `ddl-auto=validate`라 엔티티와 테이블이 어긋나면 기동하지 않는다. 운영 DB(RDS)는 `schema.sql`이 자동 적용되지 않으므로, 새 테이블·컬럼은 배포 전에 수동으로 반영한다.
- 수집 API와 내부 API Key 인증(ADR-0003 결과의 별도 이슈)은 만들지 않는다.

## 미확정 (결정 시 이 ADR 또는 새 ADR에 반영)

- **AI 배치가 스냅샷 하나를 한 트랜잭션으로 저장해 주는지.** 안 된다면 완료 표시(별도 테이블이나 `is_complete` 컬럼)가 필요해지고, 조회 쿼리의 "최신" 정의도 바뀐다.
- **`POTENTIAL` 랭킹 선정 기준** (예측 인기도 상승폭 등). AI 파트가 정한다.
