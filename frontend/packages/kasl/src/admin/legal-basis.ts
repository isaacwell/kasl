import type { LegalBasisInfo } from '../ui/form.tsx';
import type { KaslAdminMessageKey } from './messages/index.ts';
import { useKaslAdminT } from './messages/index.ts';

/**
 * 칸과 도움말 문단의 법 근거("관련 법령" 버튼)가 가리키는 법령. 화면에 보일 이름(메시지 키)과 국가법령정보센터 원문 주소를 한 곳에 둔다.
 * 조항(`article`)과 요약(`summary`)은 칸마다 메시지 키(`<도움말 키>.basis.article`·`.basis.summary`)로 둔다.
 * 조항 표기는 아래 주소의 법령 원문과 대조한다: 항은 ①, 호는 "제N호", 단서·후단은 그대로.
 */
const LAWS = {
  pipa: { name: 'kasl.law.pipa', href: 'https://www.law.go.kr/법령/개인정보보호법' },
  pipaDecree: {
    name: 'kasl.law.pipaDecree',
    href: 'https://www.law.go.kr/법령/개인정보보호법시행령',
  },
  networkAct: {
    name: 'kasl.law.networkAct',
    href: 'https://www.law.go.kr/법령/정보통신망이용촉진및정보보호등에관한법률',
  },
  networkActDecree: {
    name: 'kasl.law.networkActDecree',
    href: 'https://www.law.go.kr/법령/정보통신망이용촉진및정보보호등에관한법률시행령',
  },
  termsAct: {
    name: 'kasl.law.termsAct',
    href: 'https://www.law.go.kr/법령/약관의규제에관한법률',
  },
  copyrightAct: { name: 'kasl.law.copyrightAct', href: 'https://www.law.go.kr/법령/저작권법' },
  copyrightDecree: {
    name: 'kasl.law.copyrightDecree',
    href: 'https://www.law.go.kr/법령/저작권법시행령',
  },
  copyrightRule: {
    name: 'kasl.law.copyrightRule',
    href: 'https://www.law.go.kr/법령/저작권법시행규칙',
  },
  digitalInclusionDecree: {
    name: 'kasl.law.digitalInclusionDecree',
    href: 'https://www.law.go.kr/법령/디지털포용법시행령',
  },
  telecomBusinessDecree: {
    name: 'kasl.law.telecomBusinessDecree',
    href: 'https://www.law.go.kr/법령/전기통신사업법시행령',
  },
  telecomBusinessAct: {
    name: 'kasl.law.telecomBusinessAct',
    href: 'https://www.law.go.kr/법령/전기통신사업법',
  },
  digitalInclusionAct: {
    name: 'kasl.law.digitalInclusionAct',
    href: 'https://www.law.go.kr/법령/디지털포용법',
  },
  ecommerceAct: {
    name: 'kasl.law.ecommerceAct',
    href: 'https://www.law.go.kr/법령/전자상거래등에서의소비자보호에관한법률',
  },
  electronicFinanceAct: {
    name: 'kasl.law.electronicFinanceAct',
    href: 'https://www.law.go.kr/법령/전자금융거래법',
  },
  electionAct: { name: 'kasl.law.electionAct', href: 'https://www.law.go.kr/법령/공직선거법' },
  civilAct: { name: 'kasl.law.civilAct', href: 'https://www.law.go.kr/법령/민법' },
  criminalProcedureAct: {
    name: 'kasl.law.criminalProcedureAct',
    href: 'https://www.law.go.kr/법령/형사소송법',
  },
  youthSexProtectionAct: {
    name: 'kasl.law.youthSexProtectionAct',
    href: 'https://www.law.go.kr/법령/아동ㆍ청소년의성보호에관한법률',
  },
  sexualCrimesAct: {
    name: 'kasl.law.sexualCrimesAct',
    href: 'https://www.law.go.kr/법령/성폭력범죄의처벌등에관한특례법',
  },
  broadcastCommissionDecree: {
    name: 'kasl.law.broadcastCommissionDecree',
    href: 'https://www.law.go.kr/법령/방송미디어통신위원회의설치및운영에관한법률시행령',
  },
  publicHolidays: {
    name: 'kasl.law.publicHolidays',
    href: 'https://www.law.go.kr/법령/관공서의공휴일에관한규정',
  },
  // 고시(행정규칙)는 국가법령정보센터의 행정규칙 주소다
  safetyStandard: {
    name: 'kasl.law.safetyStandard',
    href: 'https://www.law.go.kr/행정규칙/개인정보의안전성확보조치기준',
  },
  privacyGuideline: {
    name: 'kasl.law.privacyGuideline',
    href: 'https://www.law.go.kr/행정규칙/표준개인정보보호지침',
  },
  communicationsReviewRule: {
    name: 'kasl.law.communicationsReviewRule',
    href: 'https://www.law.go.kr/행정규칙/정보통신에관한심의규정',
  },
  illegalFilmStandard: {
    name: 'kasl.law.illegalFilmStandard',
    href: 'https://www.law.go.kr/행정규칙/불법촬영물등유통방지를위한기술적·관리적조치기준',
  },
} as const satisfies Record<string, { name: KaslAdminMessageKey; href: string }>;

/** 근거로 가리킬 수 있는 법령 */
export type LawId = keyof typeof LAWS;

/**
 * 칸의 `basis` 값을 만드는 함수를 돌려준다. 법령 이름과 원문 주소는 이 파일의 목록에서, 조항과 요약은 부르는 쪽의 `t()`에서 온다.
 *
 * ```tsx
 * const lawBasis = useLawBasis();
 * <TextField help={t('…help')} basis={lawBasis('pipaDecree', t('…help.basis.article'), t('…help.basis.summary'))} />
 * ```
 */
export function useLawBasis(): (law: LawId, article: string, summary: string) => LegalBasisInfo {
  const t = useKaslAdminT();
  return (law, article, summary) => ({
    law: t(LAWS[law].name),
    article,
    summary,
    href: LAWS[law].href,
  });
}
