import { useKaslAdminT } from '../messages/index.ts';
import { InfoIcon } from '../icons.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import type { AiAssistKind } from './translation-api.ts';

export interface AiAssistBadgeProps {
  /** 글의 AI 도움 기록(목록·상세 응답의 `aiAssist`). 없으면 아무것도 그리지 않는다 */
  value: AiAssistKind | null | undefined;
}

/**
 * 관리자 목록과 편집 화면의 AI 도움 표시: "AI 번역", "AI 작성 보조".
 * 색이 아니라 글자로 알린다. `kasl-ai`를 넣지 않은 사이트의 글은 값이 늘 null이라 그려지지 않는다.
 */
export function AiAssistBadge({ value }: AiAssistBadgeProps) {
  const t = useKaslAdminT();
  if (value !== 'WRITING' && value !== 'TRANSLATION') return null;
  return (
    <StatusBadge tone="info" icon={InfoIcon}>
      {t(`kasl.aiAssist.${value}`)}
    </StatusBadge>
  );
}
