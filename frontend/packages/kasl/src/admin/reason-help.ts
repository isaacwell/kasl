import { useCallback } from 'react';
import { useKaslAdminT } from './messages/index.ts';

/**
 * 입력한 사유가 표시되는 범위.
 *
 * - `recipient`: 처리의 상대방(회원, 신청자 등)에게 그대로 표시한다
 * - `internal`: 내부 기록에만 남기고 상대방에게 표시하지 않는다
 */
export type ReasonVisibility = 'recipient' | 'internal';

/**
 * 사유 칸의 도움말: 모든 사유 칸이 함께 쓰는 글(무엇을 입력하는지, 감사 로그에 남는다는 것, 개인정보 주의) 뒤에 그 화면의 예를 붙인다.
 * 공용 글만으로는 무엇을 입력할지 알기 어려워 예를 꼭 받는다. 사유가 상대방에게 표시되는지를 주면 그에 맞는 공용 글을 쓴다: 표시되는
 * 줄 모르고 내부 사정이나 다른 사람의 개인정보를 적지 않게 한다. 주지 않으면 감사 로그에 남는다고만 알린다.
 *
 * @returns 예("예: …")와 사유가 표시되는 범위를 받아 도움말을 만드는 함수
 */
export function useReasonHelp(): (example: string, visibility?: ReasonVisibility) => string {
  const t = useKaslAdminT();
  return useCallback(
    (example: string, visibility?: ReasonVisibility) => {
      const common =
        visibility === undefined ? t('kasl.reason.help') : t(`kasl.reason.help.${visibility}`);
      return `${common} ${example}`;
    },
    [t],
  );
}
