import { Button } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { AiAssistBadge } from './AiAssistBadge.tsx';
import type { AiAssistKind } from './translation-api.ts';

/** 저장 요청의 `aiAssist`에 실을 값. null이면 보내지 않는다(서버가 기록을 그대로 둔다) */
export type AiAssistChange = 'WRITING' | 'NONE' | null;

export interface AiAssistMarkProps {
  /** 저장된 글의 AI 도움 기록(상세 응답의 `aiAssist`). 새 글이면 null */
  saved: AiAssistKind | null | undefined;
  /** 저장할 때 바꿀 값. AI 제안을 적용하면 편집 화면이 `WRITING`으로 둔다 */
  change: AiAssistChange;
  /** [AI 표시 제거]나 [AI 표시 유지]를 눌렀다 */
  onChange: (change: AiAssistChange) => void;
  /** 글을 저장할 수 있는지. 저장할 수 없으면 표시만 보인다 */
  canSave: boolean;
}

/**
 * 편집 화면의 AI 도움 표시와 [AI 표시 제거]. AI 제안을 버리고 사람이 글을 전부 다시 썼을 때 표시를 지운다. 저장해야 반영된다.
 * "AI 번역" 표시는 지울 수 없다(번역한 글이라는 사실은 고쳐 써도 남는다).
 * 누른 버튼은 사라지지 않고 이름만 바뀐다: 초점이 갈 곳을 잃지 않게 한다.
 */
export function AiAssistMark({ saved, change, onChange, canSave }: AiAssistMarkProps) {
  const t = useKaslAdminT();
  const shown = saved ?? (change === null ? null : 'WRITING');
  if (shown === null) return null;
  if (shown !== 'WRITING' || !canSave) return <AiAssistBadge value={shown} />;
  const clearing = change === 'NONE';
  return (
    <div className="flex flex-wrap items-center gap-2" data-kasl-ai-mark={clearing ? 'clear' : ''}>
      {clearing ? <span>{t('kasl.aiAssist.clearing')}</span> : <AiAssistBadge value={shown} />}
      <Button
        size="sm"
        onClick={() => {
          onChange(clearing ? 'WRITING' : 'NONE');
        }}
      >
        {t(clearing ? 'kasl.aiAssist.keep' : 'kasl.aiAssist.clear')}
      </Button>
    </div>
  );
}
