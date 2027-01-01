/**
 * 운영 주체가 법에 따라 신고하는 곳과 교육을 받는 곳의 주소. 바뀌었을 때 여기만 고치면 되도록 한곳에 모으고, 깊은 주소 대신 첫 화면을 적는다
 * (메뉴를 찾아가는 방법은 화면의 문구가 안내한다). 운영자 알림 메일의 주소는 서버의 `PrivacyIncidents`에 따로 있다.
 */
export const OFFICIAL_SITES = {
  /** 개인정보 포털: 개인정보 유출 신고(표준 개인정보 보호지침 제28조 ③), 개인정보 보호책임자 신고 */
  privacyPortal: 'https://www.privacy.go.kr',
  /** 한국인터넷진흥원 보호나라: 침해사고 신고(정보통신망법 제48조의3 ①) */
  boho: 'https://www.boho.or.kr',
  /** 과학기술정보통신부 전자민원센터: 정보보호 최고책임자 지정 신고(정보통신망법 제45조의3 ①), 부가통신사업 신고(전기통신사업법 제22조 ①) */
  msitCivilService: 'https://www.emsit.go.kr',
  /** 개인정보보호위원회 개인정보배움터: 개인정보취급자 온라인 교육(개인정보의 안전성 확보조치 기준 안내서) */
  privacyEducation: 'https://edu.privacy.go.kr',
} as const;
