import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { CloseGuardConfirm, useCloseGuard } from '../AdminDialog.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type KeyboardEvent, useId, useLayoutEffect, useRef, useState } from 'react';
import { isApiError, isConflict } from '../../api/errors.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { Button, type ButtonVariant, TextLink } from '../Button.tsx';
import { DateTimePair } from '../DateTimeField.tsx';
import { Notice, useNotify } from '../Notice.tsx';
import { Status } from '../StatusBadge.tsx';
import { descriptionRequiredCount, isDescriptionRequired } from './body.ts';
import { ConflictNotice, conflictReason } from './edit.tsx';
import { instantToKst, kstToEpochMs } from './kst.ts';
import { toKnownStatus } from './list.tsx';
import type { PublishState, PublishStatus, PublishStatusRequest } from './types.ts';

export interface PublishPanelProps {
  /** 지금 상태(서버가 준 상세 응답). 상태를 바꾼 뒤에는 화면이 갱신된 상세로 바꿔 넣는다 */
  value: PublishState;
  /**
   * 상태 변경을 서버에 보낸다(`POST /api/admin/<기능>/{id}/status`). 부품은 주소를 모른다.
   * 성공하면 갱신된 상세를 화면의 데이터에 반영한 뒤 끝나는 Promise를, 실패하면 `ApiError`로 거부되는 Promise를 돌려준다.
   */
  onChange: (request: PublishStatusRequest) => Promise<unknown>;
  /** 그 메뉴의 수정 권한(`UPDATE`)이 있는지: `useCan('notice:UPDATE')` */
  canUpdate: boolean;
  /** 저장하지 않은 변경이 있는지. 있으면 먼저 저장하라고 안내하고 상태를 바꾸지 않는다 */
  dirty?: boolean;
  /**
   * [해당 이미지로 이동]: 설명이 필요한 이미지로 간다(`BodyFieldHandle.goToImageNeedingDescription`). 없으면 버튼을 그리지 않는다.
   * false를 돌려주면(본문에 그런 이미지가 없다) 대표 이미지 같은 다른 항목을 보라고 알림 영역에 보인다
   */
  onGoToImages?: () => boolean | undefined;
  /** [최신 내용 다시 불러오기]: 다른 관리자가 먼저 고쳤을 때(409 `conflict`) 사용자가 누르면 부른다 */
  onReload?: () => void;
  /** 구역 제목의 단계. 기본 2. 편집 화면의 게시 설정 단(`EditLayout`) 안에서는 3 */
  headingLevel?: 2 | 3;
  /** 테두리 상자로 그릴지. 기본 참. 게시 설정 단 안에서는 단이 이미 상자라 거짓으로 준다 */
  framed?: boolean;
  /**
   * 이 글의 공개 화면 주소(언어 접두어 포함, `publicContentPath`). 공개 상태이면 [공개 화면에서 보기](새 창)를 두고, 공개했다는 알림에도
   * 붙인다. 공개 화면이 없는 종류는 `null`. 빠뜨리면 컴파일 오류가 나도록 꼭 받는다
   */
  publicHref: string | null;
  /** 지금 시각(epoch ms). 테스트에서 바꾼다 */
  now?: () => number;
}

type ActionId =
  | 'publish'
  | 'publishNow'
  | 'republish'
  | 'schedule'
  | 'reschedule'
  | 'unschedule'
  | 'hide'
  | 'toDraft';

interface Action {
  id: ActionId;
  /** 바꿀 상태. 예약은 시각을 받아야 해 입력 칸을 연다 */
  target: PublishStatus;
  variant?: ButtonVariant;
}

/** 상태마다 할 수 있는 일. 서버(`Publishing.apply`)는 어느 상태로든 바꿔 주고, 화면은 뜻이 있는 것만 보인다 */
const ACTIONS: Record<PublishStatus, readonly Action[]> = {
  DRAFT: [
    { id: 'publish', target: 'PUBLISHED', variant: 'primary' },
    { id: 'schedule', target: 'SCHEDULED' },
  ],
  SCHEDULED: [
    { id: 'publishNow', target: 'PUBLISHED', variant: 'primary' },
    { id: 'reschedule', target: 'SCHEDULED' },
    { id: 'unschedule', target: 'DRAFT' },
  ],
  PUBLISHED: [
    { id: 'hide', target: 'HIDDEN' },
    { id: 'toDraft', target: 'DRAFT' },
  ],
  HIDDEN: [
    { id: 'republish', target: 'PUBLISHED', variant: 'primary' },
    { id: 'schedule', target: 'SCHEDULED' },
    { id: 'toDraft', target: 'DRAFT' },
  ],
};

const ACTION_LABEL = {
  publish: 'kasl.content.publish.action.publish',
  publishNow: 'kasl.content.publish.action.publishNow',
  republish: 'kasl.content.publish.action.republish',
  schedule: 'kasl.content.publish.action.schedule',
  reschedule: 'kasl.content.publish.action.reschedule',
  unschedule: 'kasl.content.publish.action.unschedule',
  hide: 'kasl.content.publish.action.hide',
  toDraft: 'kasl.content.publish.action.toDraft',
} as const;

interface ScheduleErrors {
  date?: string | undefined;
  time?: string | undefined;
}

type Failure = { kind: 'conflict'; reason: string } | { kind: 'description'; message: string };

/**
 * 공개 상태 부품 (`docs/recipes/admin-screen.md` "공개 상태").
 *
 * - 지금 상태를 글자와 아이콘으로 보이고(`Status`), 게시 시각·예약 시각을 한국 시간으로 적는다.
 * - 상태 변경: 공개, 숨김, 임시로 되돌리기, 예약 공개와 예약 취소. 예약 시각은 **한국 시간**으로 입력받고 지난 시각은 칸 옆 오류로 거부한다.
 * - 설명이 필요한 이미지가 있으면 수와 [해당 이미지로 이동]을 보인다. 서버가 공개를 거부(409 `description-required`)해도 같다.
 * - 다른 관리자가 먼저 고쳤으면(409 `conflict`) 저절로 덮어쓰거나 다시 불러오지 않는다. 사용자가 [최신 내용 다시 불러오기]를 누를 때만 불러온다.
 * - 저장하지 않은 변경이 있거나 권한이 없으면 버튼을 쓸 수 없는 상태(`aria-disabled`)로 두고 이유를 글로 적는다.
 * - 상태가 바뀌면 버튼 구성이 달라지므로 초점을 상태 줄로 옮긴다(누른 버튼이 사라져도 위치를 잃지 않게).
 *
 * 편집 폼(`<form>`) 안팎 어디에 두어도 된다(안에 `<form>`을 만들지 않는다).
 */
export function PublishPanel({
  value,
  onChange,
  canUpdate,
  dirty = false,
  onGoToImages,
  onReload,
  publicHref,
  headingLevel = 2,
  framed = true,
  now = Date.now,
}: PublishPanelProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const notify = useNotify();
  const actionStatus = useActionStatus();
  const headingId = useId();
  const formId = useId();
  const Heading = `h${headingLevel}` as const;
  const statusRef = useRef<HTMLParagraphElement>(null);
  const dateRef = useRef<HTMLInputElement>(null);
  const timeRef = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState(false);
  const [scheduling, setScheduling] = useState(false);
  /** 예약 시각을 입력하고 같은 버튼으로 접으면 입력한 값이 사라진다 */
  const scheduleGuard = useCloseGuard(false, () => {
    setScheduling(false);
  });
  const [date, setDate] = useState('');
  const [time, setTime] = useState('');
  const [fieldError, setFieldError] = useState<ScheduleErrors>({});
  const [failure, setFailure] = useState<Failure | null>(null);
  /** 상태가 바뀔 때마다 올린다. 화면이 새 상태를 그린 뒤 초점을 상태 줄로 옮긴다 */
  const [focusRequest, setFocusRequest] = useState(0);

  // 최신 내용을 다시 불러왔으면(버전이 달라졌으면) 지난 실패 안내를 지운다
  const [seenVersion, setSeenVersion] = useState(value.version);
  if (seenVersion !== value.version) {
    setSeenVersion(value.version);
    setFailure(null);
  }

  useLayoutEffect(() => {
    if (focusRequest > 0 && statusRef.current !== null) focusByCode(statusRef.current);
  }, [focusRequest]);

  const { status, publishedAt, scheduledAt, missingDescriptions } = value;
  const blockedReason = !canUpdate
    ? t('kasl.content.publish.noPermission')
    : failure?.kind === 'conflict'
      ? failure.reason
      : dirty
        ? t('kasl.content.publish.saveFirst')
        : null;

  /** 누를 수 있는 상태인지 본다. 아니면 이유를 알린다 */
  const ready = (): boolean => {
    if (blockedReason !== null) {
      announce(blockedReason, 'assertive');
      return false;
    }
    return !busy;
  };

  const doneMessage = (request: PublishStatusRequest): string => {
    switch (request.status) {
      case 'PUBLISHED':
        return t('kasl.content.publish.done.published');
      case 'SCHEDULED':
        return t('kasl.content.publish.done.scheduled', {
          at: formatDateTime(request.publishAt ?? 0, locale),
        });
      case 'HIDDEN':
        return t('kasl.content.publish.done.hidden');
      case 'DRAFT':
        return status === 'SCHEDULED'
          ? t('kasl.content.publish.done.unscheduled')
          : t('kasl.content.publish.done.draft');
    }
  };

  const run = (request: PublishStatusRequest) => {
    setBusy(true);
    setFailure(null);
    actionStatus.start(t('kasl.content.working'));
    onChange(request)
      .then(
        () => {
          setScheduling(false);
          actionStatus.reset();
          notify(
            doneMessage(request),
            request.status === 'PUBLISHED' && publicHref !== null
              ? { link: { href: publicHref, label: t('kasl.content.publish.viewPublic') } }
              : {},
          );
          setFocusRequest((count) => count + 1);
        },
        (error: unknown) => {
          if (isDescriptionRequired(error)) {
            const count =
              descriptionRequiredCount(error) ??
              (missingDescriptions > 0 ? missingDescriptions : null);
            const message =
              count === null
                ? (error.detail ?? t('kasl.content.publish.descriptionRequired.unknown'))
                : t('kasl.content.publish.descriptionRequired', { count });
            // 이유와 할 일은 버튼 바로 위의 안내 상자가 보인다
            actionStatus.reset();
            setFailure({ kind: 'description', message });
            announce(message, 'assertive');
            return;
          }
          if (isConflict(error)) {
            actionStatus.reset();
            const reason = conflictReason(error, t);
            setFailure({ kind: 'conflict', reason });
            announce(`${reason} ${t('kasl.content.conflict.body')}`, 'assertive');
            return;
          }
          const publishAt = isApiError(error, 'validation')
            ? error.fieldErrors.find((item) => item.field === 'publishAt')
            : undefined;
          if (publishAt !== undefined && request.status === 'SCHEDULED') {
            setFieldError({ time: publishAt.message });
            actionStatus.failAtField({ as: 'action' });
            if (timeRef.current !== null) focusByCode(timeRef.current);
            return;
          }
          actionStatus.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const openSchedule = () => {
    if (!ready()) return;
    if (scheduling) {
      scheduleGuard.close();
      return;
    }
    // 걸려 있는 예약을 고칠 때는 그 시각에서 시작한다
    const initial = scheduledAt === null ? { date: '', time: '' } : instantToKst(scheduledAt);
    setDate(initial.date);
    setTime(initial.time);
    setFieldError({});
    scheduleGuard.reset();
    setScheduling(true);
  };

  const submitSchedule = () => {
    if (!ready()) return;
    const found: ScheduleErrors = {};
    if (date === '') found.date = t('kasl.content.publish.schedule.dateRequired');
    if (time === '') found.time = t('kasl.content.publish.schedule.timeRequired');
    const at = date === '' || time === '' ? null : kstToEpochMs(date, time);
    if (found.date === undefined && found.time === undefined) {
      if (at === null) found.date = t('kasl.content.publish.schedule.invalid');
      else if (at <= now()) found.time = t('kasl.content.publish.schedule.past');
    }
    setFieldError(found);
    if (found.date !== undefined || found.time !== undefined || at === null) {
      const first = found.date !== undefined ? dateRef.current : timeRef.current;
      if (first !== null) focusByCode(first);
      announce(found.date ?? found.time ?? '', 'assertive');
      return;
    }
    run({ status: 'SCHEDULED', publishAt: new Date(at).toISOString(), version: value.version });
  };

  /** 바깥 폼 안에 놓였을 때 Enter가 글 저장으로 가지 않게 한다 */
  const submitOnEnter = (event: KeyboardEvent) => {
    if (event.key !== 'Enter') return;
    event.preventDefault();
    submitSchedule();
  };

  const detail =
    status === 'SCHEDULED' && scheduledAt !== null
      ? t('kasl.content.publish.scheduledAt', { at: formatDateTime(scheduledAt, locale) })
      : status === 'PUBLISHED' && publishedAt !== null
        ? t('kasl.content.publish.publishedAt', { at: formatDateTime(publishedAt, locale) })
        : status === 'HIDDEN'
          ? t('kasl.content.publish.hiddenNote')
          : status === 'DRAFT'
            ? t('kasl.content.publish.draftNote')
            : '';

  const goToImages = onGoToImages !== undefined && (
    <Button
      size="sm"
      onClick={() => {
        if (onGoToImages() === false) {
          actionStatus.fail(t('kasl.content.body.noImageToDescribe'), { as: 'whole' });
        }
      }}
    >
      {t('kasl.content.publish.goToImages')}
    </Button>
  );
  const disabled = blockedReason !== null || busy ? true : undefined;

  return (
    <section
      aria-labelledby={headingId}
      className={`flex flex-col gap-3 ${framed ? 'border-line rounded-card border p-4' : ''}`.trim()}
      data-kasl-publish-panel=""
    >
      <Heading id={headingId} className={headingLevel === 2 ? 'text-lg font-bold' : 'font-bold'}>
        {t('kasl.content.publish.heading')}
      </Heading>
      <p ref={statusRef} tabIndex={-1} className="flex flex-wrap items-center gap-2">
        <Status status={toKnownStatus(status)} />
        <span>{detail}</span>
      </p>
      {status === 'PUBLISHED' && publicHref !== null && (
        <p>
          <TextLink href={publicHref} newWindow data-kasl-public-link="">
            {t('kasl.content.publish.viewPublic')}
          </TextLink>
        </p>
      )}
      {failure?.kind === 'description' ? (
        <Notice tone="danger" actions={goToImages}>
          {failure.message}
        </Notice>
      ) : (
        missingDescriptions > 0 && (
          <Notice tone="warning" actions={goToImages}>
            {t('kasl.content.publish.missingDescriptions', { count: missingDescriptions })}
          </Notice>
        )
      )}
      {failure?.kind === 'conflict' && (
        <ConflictNotice reason={failure.reason} onReload={onReload} />
      )}
      {!canUpdate && <p className="text-text-muted">{t('kasl.content.publish.noPermission')}</p>}
      {canUpdate && dirty && <Notice tone="info">{t('kasl.content.publish.saveFirst')}</Notice>}
      <div className="flex flex-wrap gap-2">
        {ACTIONS[status].map((action) => {
          const opensForm = action.target === 'SCHEDULED';
          return (
            <Button
              key={action.id}
              variant={action.variant ?? 'secondary'}
              aria-disabled={disabled}
              {...(opensForm ? { 'aria-expanded': scheduling, 'aria-controls': formId } : {})}
              onClick={() => {
                if (opensForm) openSchedule();
                else if (ready()) run({ status: action.target, version: value.version });
              }}
            >
              {t(ACTION_LABEL[action.id])}
            </Button>
          );
        })}
      </div>
      <div id={formId}>
        {scheduling && (
          <div
            role="group"
            aria-label={t('kasl.content.publish.schedule.legend')}
            className="border-line rounded-card flex flex-col gap-3 border p-3"
          >
            <p className="text-text-muted">{t('kasl.content.publish.schedule.help')}</p>
            <DateTimePair
              required
              onKeyDown={submitOnEnter}
              date={{
                value: date,
                error: fieldError.date,
                inputRef: dateRef,
                onChange: (next) => {
                  scheduleGuard.edited();
                  setDate(next);
                  setFieldError((current) => ({ ...current, date: undefined }));
                },
              }}
              time={{
                value: time,
                error: fieldError.time,
                inputRef: timeRef,
                onChange: (next) => {
                  scheduleGuard.edited();
                  setTime(next);
                  setFieldError((current) => ({ ...current, time: undefined }));
                },
              }}
            />
            <div className="flex flex-wrap gap-2">
              <Button variant="primary" aria-disabled={disabled} onClick={submitSchedule}>
                {t('kasl.content.publish.schedule.submit')}
              </Button>
            </div>
          </div>
        )}
      </div>
      <ActionStatus state={actionStatus.state} />
      <CloseGuardConfirm guard={scheduleGuard} />
    </section>
  );
}
