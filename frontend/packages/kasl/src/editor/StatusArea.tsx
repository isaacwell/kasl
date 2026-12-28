import type { ReactNode } from 'react';
import { ErrorIcon, InfoIcon, SuccessIcon, WarningIcon } from '../ui/icons.tsx';

/**
 * 편집기 맨 아래의 상태 영역: 짧은 도움말, 마지막 붙여넣기 결과, 저장 전 검사(자동 검사 결과와 직접 확인할 내용).
 *
 * 편집기 틀(`kasl-editor-frame`)의 아래 테두리에 이어 붙여 도구 모음·본문과 한 상자로 보이게 한다. 틀의 안이 아니라 바로 뒤의
 * 형제다: 본문의 초점 선은 틀만 두른다. 접힌 상태에서는 편집기와 함께 한 화면에 담기고, 목록이 길어지면 본문의 높이를 빼앗지 않고
 * 아래로만 늘어난다: 길어지는 부분에는 `data-kasl-status-grows`를 붙인다(`height.ts`).
 * 에디터를 불러오는 동안의 자리(`RichTextEditor`)도 같은 것을 그리므로 Tiptap을 가져오지 않는다.
 */
export function StatusArea({ children }: { children: ReactNode }) {
  return (
    <div
      className="border-line-input bg-surface-raised rounded-b-card border border-t-0"
      data-kasl-editor-status=""
    >
      {children}
    </div>
  );
}

/** 상태 영역의 첫 줄(짧은 도움말). 위의 선은 편집기 틀의 아래 테두리다 */
export const STATUS_HELP = 'text-text-muted px-3 py-2';

/** 그 아래 구역 하나. 위에 옅은 선을 둔다 */
export const STATUS_SECTION = 'border-line border-t px-3 py-2';

/** 구역 안의 글과 목록. 영역은 편집기와 같은 폭이지만 문장은 읽기 좋은 폭까지만 쓴다 */
export const STATUS_TEXT = 'max-w-3xl';

export type IssuesTone = 'none' | 'empty' | 'error' | 'warning' | 'advice';

const TONES = {
  none: { Icon: SuccessIcon, color: 'text-success' },
  empty: { Icon: InfoIcon, color: 'text-text-muted' },
  error: { Icon: ErrorIcon, color: 'text-danger' },
  warning: { Icon: WarningIcon, color: 'text-warning' },
  advice: { Icon: InfoIcon, color: 'text-info' },
} as const;

/** "저장 전 검사: …" 제목의 내용. 결과를 아이콘과 글자로 함께 알린다 */
export function IssuesTitle({ tone, children }: { tone: IssuesTone; children: ReactNode }) {
  const { Icon, color } = TONES[tone];
  return (
    <span className="flex items-start gap-1.5">
      <Icon className={`${color} mt-0.5 size-5 shrink-0`} />
      <span>{children}</span>
    </span>
  );
}
