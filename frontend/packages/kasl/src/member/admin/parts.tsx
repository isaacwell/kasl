import { type Ref } from 'react';
import { useMemberAdminT } from './messages/index.ts';
import type { ReactNode } from 'react';
import { describeAuthError } from '../../admin/auth/errors.ts';
import { ErrorState, PageHeader } from '../../admin/parts.tsx';
import { StatusBadge, type Tone } from '../../admin/StatusBadge.tsx';
import { isReauthRequired } from '../../api/errors.ts';
import type { MemberStatus } from '../types.ts';

const MEMBER_STATUS_TONE: Record<MemberStatus, Tone> = {
  APPROVAL_PENDING: 'warning',
  ACTIVE: 'success',
  SUSPENDED: 'danger',
  GUARDIAN_REQUIRED: 'danger',
};

/** 회원 상태. 색만이 아니라 글과 아이콘으로 알린다 (KWCAG 5.4.1) */
export function MemberStatusBadge({ status }: { status: MemberStatus }) {
  const t = useMemberAdminT();
  return (
    <StatusBadge tone={MEMBER_STATUS_TONE[status]}>
      {t(`kasl.members.status.${status}`)}
    </StatusBadge>
  );
}

/** 불러오지 못한 화면. 재인증을 취소한 것이면 그렇게 알리고 [다시 시도]로 재인증 창을 다시 띄운다 */
export function QueryFailed({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const t = useMemberAdminT();
  return (
    <>
      <PageHeader title={title} />
      <ErrorState
        description={
          isReauthRequired(error) ? t('kasl.manage.reauthNeeded') : describeAuthError(error, t)
        }
        onRetry={onRetry}
      />
    </>
  );
}

export function Section({
  title,
  rootRef,
  headingRef,
  children,
}: {
  title: string;
  rootRef?: Ref<HTMLElement>;
  /** 구역 안의 버튼이 사라졌을 때 초점을 받는다 */ headingRef?: Ref<HTMLHeadingElement>;
  children: ReactNode;
}) {
  return (
    <section
      ref={rootRef}
      aria-label={title}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8 last:mb-0 last:border-b-0 last:pb-0"
    >
      <h2 ref={headingRef} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

export function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-wrap gap-x-4">
      <dt className="text-text-muted w-40 shrink-0">{label}</dt>
      <dd className="flex min-w-0 flex-wrap items-center gap-2 wrap-anywhere">{children}</dd>
    </div>
  );
}
