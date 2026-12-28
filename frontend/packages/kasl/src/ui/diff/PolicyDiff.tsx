import { type ReactNode, useMemo, useState } from 'react';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { CheckboxField } from '../form.tsx';
import { type Tone, TONE_CLASS, TONE_ICON } from '../tone.ts';
import { useDiffT } from './messages/index.ts';
import {
  type PolicyBlock,
  type PolicyChange,
  type PolicyDiffRow,
  type TextPart,
  diffPolicy,
  diffText,
  policyBlocks,
} from './policy-diff.ts';

/*
 * 변경 전후 비교표. 관리자의 버전 비교, 초안 작성 도우미의 대화상자, 공개 비교 화면이 이 부품 하나를 쓴다.
 * 공개 화면에서는 비교 화면을 열 때만 불러온다(`site/PolicyComparison.tsx`를 `lazy`로). `ui/index.ts`가 내보내지 않는 것도 그래서다.
 */

/** 줄의 구분. 색만이 아니라 글자와 아이콘으로 알린다 (KWCAG 5.4.1) */
const CHANGE = {
  same: { tone: 'neutral', label: 'kasl.diff.same' },
  renumbered: { tone: 'info', label: 'kasl.diff.renumbered' },
  changed: { tone: 'warning', label: 'kasl.diff.changed' },
  added: { tone: 'success', label: 'kasl.diff.added' },
  removed: { tone: 'danger', label: 'kasl.diff.removed' },
} as const satisfies Record<PolicyChange, { tone: Tone; label: string }>;

/** 아직 바꾸기 전에 확인을 받는 표의 구분: 이미 한 일로 읽히지 않게 앞으로 할 일로 적는다 */
const PENDING_LABEL = {
  same: 'kasl.diff.same',
  renumbered: 'kasl.diff.pending.renumbered',
  changed: 'kasl.diff.pending.changed',
  added: 'kasl.diff.pending.added',
  removed: 'kasl.diff.pending.removed',
} as const satisfies Record<PolicyChange, string>;

function ChangeBadge({ change, pending }: { change: PolicyChange; pending: boolean }) {
  const t = useDiffT();
  const { tone, label } = CHANGE[change];
  const Icon = TONE_ICON[tone];
  const color = tone === 'neutral' ? 'kasl-badge-neutral text-text' : TONE_CLASS[tone];
  return (
    <span
      className={`inline-flex max-w-full items-center gap-1 rounded-full px-2.5 py-0.75 font-medium break-keep ${color}`}
    >
      <Icon className="size-4 shrink-0" />
      {t(pending ? PENDING_LABEL[change] : label)}
    </span>
  );
}

/** 바뀐 토막은 색에 더해 취소선(변경 전)과 밑줄(변경 후)로 표시하고, 화면 낭독기에는 `del`·`ins`로 알린다 */
function Parts({ parts, side }: { parts: readonly TextPart[]; side: 'before' | 'after' }) {
  return parts.map((part, index) =>
    !part.changed ? (
      part.text
    ) : side === 'before' ? (
      <del key={index} className="bg-danger-surface text-text line-through decoration-2">
        {part.text}
      </del>
    ) : (
      <ins
        key={index}
        className="bg-success-surface text-text underline decoration-2 underline-offset-4"
      >
        {part.text}
      </ins>
    ),
  );
}

/*
 * 표의 폭이 36rem보다 좁으면 "변경 전"과 "변경 후"를 위아래로 쌓는다(화면이 아니라 표가 놓인 자리의 폭으로 정한다: 대화상자).
 * 쌓은 모양에서는 열 제목을 숨기고 칸마다 이름표를 보인다. 어느 모양이든 칸이 어느 쪽 글인지 한 번만 읽힌다.
 * `display`를 바꾸면 표의 의미를 잃는 브라우저가 있어 `role`을 직접 적는다.
 */
const CELL = 'block break-words px-1 @xl:table-cell @xl:border-b @xl:border-line @xl:p-2';
const HEAD_CELL = '@xl:border-line p-2 align-top @xl:border-b';

function SideCell({
  label,
  lang,
  children,
}: {
  label: string;
  lang: string | undefined;
  children: ReactNode;
}) {
  return (
    // eslint-disable-next-line jsx-a11y/no-interactive-element-to-noninteractive-role -- 쌓은 모양(display: block)에서도 표의 칸으로 남긴다
    <td role="cell" className={`${CELL} align-top`}>
      <span className="text-text-muted block text-sm font-bold @xl:hidden" data-kasl-diff-label="">
        {label}
      </span>
      <div lang={lang}>{children}</div>
    </td>
  );
}

function Row({
  row,
  beforeLabel,
  afterLabel,
  pending = false,
  contentLang,
}: { row: PolicyDiffRow } & Pick<
  PolicyDiffTableProps,
  'beforeLabel' | 'afterLabel' | 'pending' | 'contentLang'
>) {
  const t = useDiffT();
  const { change, before, after } = row;
  const marked = useMemo(
    () =>
      before !== null && after !== null && change !== 'same'
        ? diffText(before.text, after.text)
        : null,
    [before, after, change],
  );
  const content = (block: PolicyBlock | null, side: 'before' | 'after') => {
    if (block === null) return <span className="text-text-muted">{t('kasl.diff.absent')}</span>;
    // 통째로 더하거나 뺀 줄도 안내한 대로 밑줄·취소선을 긋는다. 번호만 바뀐 줄은 앞뒤가 다 있어 아래 토막 비교를 따른다
    const whole = change === 'added' || change === 'removed';
    const parts = marked?.[side] ?? (whole ? [{ text: block.text, changed: true }] : null);
    const text = parts === null ? block.text : <Parts parts={parts} side={side} />;
    return block.heading ? <strong>{text}</strong> : text;
  };
  // "없음"은 문서의 글이 아니라 화면의 문구다
  const langOf = (block: PolicyBlock | null) => (block === null ? undefined : contentLang);
  return (
    <tr
      role="row"
      className="border-line flex flex-col gap-2 border-b py-3 @xl:table-row"
      data-kasl-change={change}
    >
      {/* eslint-disable-next-line jsx-a11y/no-interactive-element-to-noninteractive-role -- 위와 같다 */}
      <td role="cell" className={`${CELL} align-top`}>
        <ChangeBadge change={change} pending={pending} />
      </td>
      <SideCell label={beforeLabel} lang={langOf(before)}>
        {content(before, 'before')}
      </SideCell>
      <SideCell label={afterLabel} lang={langOf(after)}>
        {content(after, 'after')}
      </SideCell>
    </tr>
  );
}

export interface PolicyDiffTableProps {
  rows: readonly PolicyDiffRow[];
  caption: string;
  captionId?: string;
  /** 앞 열과 뒤 열의 이름 */
  beforeLabel: string;
  afterLabel: string;
  /** 아직 바꾸기 전에 확인을 받는 표인지. 참이면 구분을 "바뀜"이 아니라 "변경할 내용"처럼 앞으로 할 일로 적는다 */
  pending?: boolean;
  /** 비교하는 글의 언어. 화면의 언어와 다를 때만 준다 (WCAG 3.1.2) */
  contentLang?: string | undefined;
}

/** 비교표. 줄은 받은 것을 모두 그린다(같은 줄을 뺄지는 부르는 쪽이 정한다) */
export function PolicyDiffTable({ rows, caption, captionId, ...labels }: PolicyDiffTableProps) {
  const t = useDiffT();
  return (
    <div className="@container" data-kasl-diff="">
      <table role="table" className="block w-full text-left @xl:table @xl:table-fixed">
        <caption id={captionId} className="mb-2 block text-left font-medium @xl:table-caption">
          {caption}
        </caption>
        <thead className="hidden @xl:table-header-group">
          <tr>
            <th scope="col" className={`${HEAD_CELL} w-40`}>
              {t('kasl.diff.column.change')}
            </th>
            <th scope="col" className={HEAD_CELL}>
              {labels.beforeLabel}
            </th>
            <th scope="col" className={HEAD_CELL}>
              {labels.afterLabel}
            </th>
          </tr>
        </thead>
        {/* eslint-disable-next-line jsx-a11y/no-redundant-roles -- 쌓은 모양(display: block)에서 브라우저가 정하는 역할이 없어진다 */}
        <tbody role="rowgroup" className="block @xl:table-row-group">
          {rows.map((row, index) => (
            // 줄의 순서가 곧 정체다(같은 글이 여러 번 나올 수 있다)
            <Row key={index} row={row} {...labels} />
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** 비교할 버전 하나 */
export interface PolicyDiffVersion {
  version: number;
  /** 시행 시각이나 시행 예정 시각. 초안이면 null */
  effectiveFrom: string | null;
  /** 시행을 기다리는 버전인지 */
  scheduled: boolean;
  /** 본문의 출력본 */
  html: string;
}

/**
 * 두 버전의 비교: 달라진 곳의 수, "달라지지 않은 부분도 보기", 비교표. 기본은 달라진 줄만 보인다.
 * 무엇이 "중대한 변경"인지는 화면이 판정하지 않는다.
 */
export function PolicyVersionDiff({
  before,
  after,
  versionName,
  contentLang,
}: {
  before: PolicyDiffVersion;
  after: PolicyDiffVersion;
  /** 버전을 부르는 말. 주지 않으면 "버전 N"이다(공개 처리방침은 "제N판") */
  versionName?: (version: number) => string;
  contentLang?: string | undefined;
}) {
  const t = useDiffT();
  const locale = useLocale();
  const [showSame, setShowSame] = useState(false);
  const rows = useMemo(
    () => diffPolicy(policyBlocks(before.html), policyBlocks(after.html)),
    [before.html, after.html],
  );
  const differing = rows.filter((row) => row.change !== 'same');
  const renumbered = differing.filter((row) => row.change === 'renumbered').length;
  const changed = differing.length - renumbered;
  const shown = showSame ? rows : differing;
  const name = versionName ?? ((version: number) => t('kasl.diff.version', { version }));
  const date = ({ effectiveFrom, scheduled }: PolicyDiffVersion) =>
    effectiveFrom === null
      ? t('kasl.diff.date.draft')
      : t(scheduled ? 'kasl.diff.date.scheduled' : 'kasl.diff.date.enforced', {
          date: formatDate(effectiveFrom, locale),
        });
  return (
    <div className="flex flex-col gap-4">
      <p>
        {[
          differing.length === 0 ? t('kasl.diff.identical') : '',
          changed > 0 ? t('kasl.diff.count', { count: changed }) : '',
          renumbered > 0 ? t('kasl.diff.count.renumbered', { count: renumbered }) : '',
          differing.length > 0 ? t('kasl.diff.marks') : '',
        ]
          .filter((sentence) => sentence !== '')
          .join(' ')}
      </p>
      <CheckboxField label={t('kasl.diff.showSame')} value={showSame} onChange={setShowSame} />
      {shown.length > 0 && (
        <PolicyDiffTable
          rows={shown}
          caption={t('kasl.diff.caption', {
            before: name(before.version),
            beforeDate: date(before),
            after: name(after.version),
            afterDate: date(after),
          })}
          beforeLabel={t('kasl.diff.column.before', { version: name(before.version) })}
          afterLabel={t('kasl.diff.column.after', { version: name(after.version) })}
          contentLang={contentLang}
        />
      )}
    </div>
  );
}
