import type { ReactNode, Ref } from 'react';
import { isReauthRequired } from '../../api/errors.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph, type LegalBasisInfo } from '../../ui/form.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, PageHeader } from '../parts.tsx';
import type { Tone } from '../StatusBadge.tsx';

/* 유출 사고와 침해사고 기록의 상세 화면이 함께 사용하는 조각: 구역, 이름과 값의 줄, 조회 실패, 기한 카드 */

export function Section({
  title,
  children,
  ref,
  headingRef,
}: {
  title: string;
  children: ReactNode;
  ref?: Ref<HTMLElement>;
  /** 구역 안의 버튼이 사라졌을 때 초점을 받는다 */
  headingRef?: Ref<HTMLHeadingElement>;
}) {
  return (
    <section
      ref={ref}
      aria-label={title}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8"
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
      <dt className="text-text-muted w-48 shrink-0">{label}</dt>
      <dd className="flex min-w-0 flex-wrap items-center gap-2 wrap-anywhere whitespace-pre-wrap">
        {children}
      </dd>
    </div>
  );
}

export function QueryFailed({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const t = useKaslAdminT();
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

export type ClockState = 'done' | 'late' | 'pending' | 'overdue' | 'recorded';

const CLOCK_TONE: Record<ClockState, Tone> = {
  done: 'success',
  late: 'warning',
  pending: 'warning',
  overdue: 'danger',
  recorded: 'neutral',
};

export function Clock({
  id,
  title,
  basis,
  deadline,
  state,
  status,
  extra,
  place,
}: {
  id: string;
  title: string;
  /** 기한의 법 근거: 늘 보이는 문장, 관련 법령 버튼, (?) 보조 설명 */
  basis: { text: string; info: LegalBasisInfo; more?: string };
  /** 없으면 아직 세지 않는 기한이다 */
  deadline: number | null;
  state: ClockState;
  status: string;
  extra?: string;
  /** 아직 신고하지 않았을 때 신고할 사이트의 링크 */
  place?: ReactNode;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const tone = CLOCK_TONE[state];
  return (
    <li
      className="border-line rounded-card flex min-w-0 flex-col gap-2 border p-4"
      data-kasl-incident-clock={id}
      data-state={state}
    >
      <h3 className="text-lg font-bold">{title}</h3>
      <HelpParagraph
        className="text-text-muted"
        subject={title}
        basis={basis.info}
        moreHelp={basis.more}
      >
        {basis.text}
      </HelpParagraph>
      {deadline !== null && (
        <p>
          {t('kasl.privacyIncidents.clock.deadline', {
            deadline: formatDateTime(deadline, locale),
          })}
        </p>
      )}
      {/* 상태는 문장이라 줄이 바뀌어야 한다(배지는 줄을 바꾸지 않아 좁은 화면에서 넘친다) */}
      {tone === 'neutral' ? (
        <p className="font-bold">{status}</p>
      ) : (
        <Notice tone={tone}>{status}</Notice>
      )}
      {place !== undefined && <p>{place}</p>}
      {extra !== undefined && <p>{extra}</p>}
    </li>
  );
}
