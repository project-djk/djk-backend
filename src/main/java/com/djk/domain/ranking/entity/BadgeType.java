package com.djk.domain.ranking.entity;

/**
 * 랭킹 스냅샷 row 에 붙는 뱃지. DB 의 RANKING_SNAPSHOT_BADGE.badge_type ENUM 과 값이 같아야 한다.
 */
public enum BadgeType {
    TREND_NEW("신규 진입"),
    POTENTIAL_NEW("신규 진입"),
    TREND_REENTER("재진입"),
    POTENTIAL_REENTER("재진입"),
    RISING("급상승"),
    STEADY("스테디");

    /** 화면에 보이는 뱃지 이름. 급상승·신규 진입 외에는 임시 값이다 (팀 확정 필요). */
    private final String displayName;

    BadgeType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
