import { type KaslAdminMessageKey, useKaslAdminT } from './messages/index.ts';
import type { ComponentType } from 'react';
import { StatusBadge } from '../ui/StatusBadge.tsx';
import type { Tone } from '../ui/tone.ts';
import {
  ClockIcon,
  EyeOffIcon,
  GlobeIcon,
  type IconProps,
  LockIcon,
  PencilIcon,
  QuestionIcon,
  ShieldIcon,
  TrashIcon,
} from './icons.tsx';

// 색조와 그 모양은 기본 UI의 알림 상자와 함께 쓴다
export { type Tone, TONE_CLASS, TONE_ICON } from '../ui/tone.ts';
// 상태 표시의 모양은 편집기(회원 글쓰기와 함께 쓴다)도 쓰므로 기본 UI에 있다
export { type StatusBadgeProps, StatusBadge } from '../ui/StatusBadge.tsx';

/** 코어가 아는 상태: 공개 상태(`Publishable`), 휴지통, 이미지 설명 요청, 격리, 계정 잠금 */
export type KnownStatus =
  | 'draft'
  | 'scheduled'
  | 'published'
  | 'hidden'
  | 'trashed'
  | 'altRequested'
  | 'quarantined'
  | 'locked';

const KNOWN: Record<
  KnownStatus,
  { tone: Tone; icon: ComponentType<IconProps>; label: KaslAdminMessageKey }
> = {
  draft: { tone: 'neutral', icon: PencilIcon, label: 'kasl.status.draft' },
  scheduled: { tone: 'info', icon: ClockIcon, label: 'kasl.status.scheduled' },
  published: { tone: 'success', icon: GlobeIcon, label: 'kasl.status.published' },
  hidden: { tone: 'neutral', icon: EyeOffIcon, label: 'kasl.status.hidden' },
  trashed: { tone: 'neutral', icon: TrashIcon, label: 'kasl.status.trashed' },
  altRequested: { tone: 'warning', icon: QuestionIcon, label: 'kasl.status.altRequested' },
  quarantined: { tone: 'danger', icon: ShieldIcon, label: 'kasl.status.quarantined' },
  locked: { tone: 'warning', icon: LockIcon, label: 'kasl.status.locked' },
};

/** 코어가 아는 상태의 표시. 모든 화면에서 같은 이름·아이콘·색조로 보인다. */
export function Status({ status }: { status: KnownStatus }) {
  const t = useKaslAdminT();
  const { tone, icon, label } = KNOWN[status];
  return (
    <StatusBadge tone={tone} icon={icon}>
      {t(label as 'kasl.status.draft')}
    </StatusBadge>
  );
}
