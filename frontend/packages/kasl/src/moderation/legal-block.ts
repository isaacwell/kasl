import { type ReportMessageKey, useReportT } from './messages/index.ts';

/**
 * 기관 요청으로 가린 글의 근거. 백엔드 `LegalRequestBasis` 가운데 글을 가리는 것이고, 기능은
 * `ReportLookup.legalBlockBasis`로 읽어 공개 응답에 담는다. 글 자리에 근거별 안내(이의신청·재개 요청 방법)를 고른다.
 * 모르는 값이면 `null`이라 기능이 일반 임시조치 문구를 쓴다
 */
export const LEGAL_BLOCK_BASES = [
  'ELECTION',
  'CANDIDATE',
  'KCC_ORDER',
  'KCSC_CORRECTION',
  'EXPOSED_DATA',
  'COPYRIGHT_ORDER',
  'COPYRIGHT_RECOMMENDATION',
  'COPYRIGHT_EMERGENCY',
  'COPYRIGHT_TAKEDOWN',
] as const;

export type LegalBlockBasis = (typeof LEGAL_BLOCK_BASES)[number];

export function legalBlockBasis(value: string | null | undefined): LegalBlockBasis | null {
  return LEGAL_BLOCK_BASES.find((basis) => basis === value) ?? null;
}

/**
 * 기관 요청으로 가린 게시물의 자리 문구(가린 근거와 이의·재개 방법). 근거를 모르면 `null`이라 기능의 일반 문구를 쓴다.
 * 사이트의 게시물 기능(회원 글 등)이 신고 조치로 가린 글을 보일 때 쓴다. 댓글은 댓글 모듈이 같은 근거로 고른다
 */
export function useLegalBlockText(basis: string | null | undefined): string | null {
  const t = useReportT();
  const known = legalBlockBasis(basis);
  if (known === null) return null;
  const key: ReportMessageKey = `kasl.report.placeholder.legal.${known}`;
  return t(key);
}
