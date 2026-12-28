import { useCallback } from 'react';
import { useKaslAdminT } from './messages/index.ts';

/**
 * 사유 칸의 도움말: 모든 사유 칸이 함께 쓰는 글(무엇을 입력하는지, 감사 로그에 남는다는 것, 개인정보 주의) 뒤에 그 화면의 예를 붙인다.
 * 공용 글만으로는 무엇을 입력할지 알기 어려워 예를 꼭 받는다.
 *
 * @returns 예("예: …")를 받아 도움말을 만드는 함수
 */
export function useReasonHelp(): (example: string) => string {
  const t = useKaslAdminT();
  return useCallback((example: string) => `${t('kasl.reason.help')} ${example}`, [t]);
}
