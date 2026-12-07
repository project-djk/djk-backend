package com.djk.domain.keyword.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 키워드 트렌드 지수 예측의 한 점. AI 배치가 forecasted_at 별로 누적 저장하고, Spring 은 읽기만 한다 (ADR-0007).
 */
@Entity
@Table(name = "KEYWORD_FORECAST")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KeywordForecast {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "keyword_id", nullable = false)
    private Keyword keyword;

    /** 예측 기준 시점. 그 배치의 RANKING_SNAPSHOT.snapshot_at 과 같고, 한 번의 예측에 속한 row 는 모두 같은 값이다. */
    @Column(name = "forecasted_at", nullable = false)
    private LocalDateTime forecastedAt;

    /** 예측 대상 날짜. TREND_INDEX_HISTORY.measured_at 과 같은 기준 시각이다. */
    @Column(name = "target_at", nullable = false)
    private LocalDateTime targetAt;

    /** forecasted_at 으로부터 며칠 뒤 예측인지 (1~7). DB 컬럼이 TINYINT 라 타입을 명시한다. */
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "horizon", nullable = false)
    private Integer horizon;

    /** 0~1 정규화 값. 100점 환산은 응답 DTO 에서만 한다. */
    @Column(name = "predicted_score", nullable = false, precision = 6, scale = 4)
    private BigDecimal predictedScore;

    /** 예측 하한 (10% 분위). 0~1. 없을 수 있다. 응답에는 아직 쓰지 않는다. */
    @Column(name = "score_low", precision = 6, scale = 4)
    private BigDecimal scoreLow;

    /** 예측 상한 (90% 분위). 0~1. 없을 수 있다. 응답에는 아직 쓰지 않는다. */
    @Column(name = "score_high", precision = 6, scale = 4)
    private BigDecimal scoreHigh;
}
