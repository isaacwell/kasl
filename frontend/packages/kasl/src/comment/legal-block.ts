/**
 * 기관 요청으로 가린 댓글의 근거. 신고 모듈의 공용 정의를 그대로 쓴다: 댓글 자리와 내 댓글의 상태에 근거별
 * 안내 문구를 고른다. 모르는 값이면 `null`이라 일반 임시조치 문구를 쓴다
 */
export {
  LEGAL_BLOCK_BASES,
  type LegalBlockBasis,
  legalBlockBasis,
} from '../moderation/legal-block.ts';
