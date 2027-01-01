package dev.isaacwell.kasl.sales.internal;

/** 판매의 기한을 계산할 때 토요일을 영업일로 보는지에 대한 운영 주체의 선택. 이름이 설정 저장소에 저장되고 설정 화면의 메시지 키에 쓰인다. */
public enum SaturdayChoice {

    /** 아직 선택하지 않음. */
    UNDECIDED,

    /** 영업일로 계산한다. */
    BUSINESS_DAY,

    /** 영업일로 계산하지 않는다. */
    DAY_OFF
}
