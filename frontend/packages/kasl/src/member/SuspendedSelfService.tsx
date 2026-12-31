import { useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { apiKey } from '../api/query.ts';
import { useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { useForm } from '../headless/form.ts';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { useNavigateWithNotice } from '../site/navigation-notice.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import {
  MEMBER_LOGIN_PATH,
  MEMBER_ME_URL,
  type SuspendedLogin,
  isSuspendedLoginAgain,
} from './api.ts';
import { Frame, type PageContext, Result, meCacheEntry } from './auth-pages.tsx';
import { setMemberHint } from './MemberSession.tsx';
import { useMemberT } from './messages/index.ts';
import { ChoiceRow, ConfirmStep, FailureAlert, type MemberClassNames } from './parts.tsx';
import type {
  MemberContentChoice,
  MemberStatus,
  MemberSuspendedContentGroup,
  MemberSuspendedContentItem,
} from './types.ts';
import {
  WithdrawalNoticeList,
  chosenKey,
  deleteChoiceKey,
  useWithdrawalNotices,
} from './withdrawal-notices.tsx';

/*
 * 이용이 정지된 회원의 화면: 로그인 화면(소셜이면 돌아온 화면)에서 본인 확인을 마친 브라우저가 15분 동안 자기 글 삭제와 탈퇴만 한다.
 * 회원 세션이 아니므로 다른 회원 화면은 열리지 않는다. 주소를 따로 두지 않고 로그인 화면의 다음 단계로 그린다.
 */

/** 탈퇴 구역의 제목. 맨 위의 링크가 여기로 온다 */
const WITHDRAW_ANCHOR = 'kasl-suspended-withdraw';

/** 로그인이 막힌 까닭의 문구. 복원 뒤 본인 확인이 필요한 정지는 따로 알린다 */
export function InactiveReason({
  status,
  suspended,
}: {
  status: Exclude<MemberStatus, 'ACTIVE'>;
  suspended: SuspendedLogin | null;
}) {
  const t = useMemberT();
  if (suspended?.identityCheck === true) {
    return <p>{t('kasl.member.login.inactive.SUSPENDED.identity')}</p>;
  }
  return (
    <>
      <p>{t(`kasl.member.login.inactive.${status}`)}</p>
      {suspended?.selfService === true && (
        <p>{t('kasl.member.login.inactive.SUSPENDED.selfService')}</p>
      )}
    </>
  );
}

/** 정지된 회원의 화면을 여는 버튼 */
export function SuspendedOpenButton({
  classNames,
  onOpen,
}: {
  classNames: MemberClassNames;
  onOpen: () => void;
}) {
  const t = useMemberT();
  return (
    <p className={classNames.actions}>
      <button type="button" className={classNames.secondaryButton} onClick={onOpen}>
        {t('kasl.member.login.inactive.SUSPENDED.selfServiceLink')}
      </button>
    </p>
  );
}

export function SuspendedSelfService({
  context,
  onLogin,
}: {
  context: PageContext;
  /** 다시 로그인하러 갈 때(로그인 화면이면 이 화면을 닫는다) */
  onLogin?: () => void;
}) {
  const { api, classNames, options } = context;
  const t = useMemberT();
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const focusAfterRender = useFocusAfterRender();
  const rootRef = useRef<HTMLDivElement>(null);
  // 표의 시간이 지났거나 정지가 풀렸다: 할 수 있는 일은 다시 로그인하는 것뿐이다
  const [ended, setEnded] = useState(false);
  const [leaving, setLeaving] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  // 누른 버튼이 사라지므로 이 화면의 제목으로 초점을 옮긴다 (KWCAG 6.1.2)
  useLayoutEffect(() => {
    focusAfterRender(() => rootRef.current?.querySelector('h1') ?? null);
  }, [focusAfterRender]);
  const again = useCallback(() => {
    setEnded(true);
  }, []);
  const goHome = (message: string) => {
    setMemberHint(false);
    queryClient.setQueryData(apiKey(MEMBER_ME_URL), meCacheEntry(null));
    void navigateWithNotice(to(options.afterLogout ?? '/'), message);
  };
  const leave = () => {
    if (leaving) return;
    setLeaving(true);
    setFailure(null);
    api.logout().then(
      () => {
        goHome(t('kasl.member.suspended.left'));
      },
      (error: unknown) => {
        setLeaving(false);
        setFailure(error);
      },
    );
  };
  let content: ReactNode;
  if (ended) {
    content = (
      <Result
        classNames={classNames}
        actions={
          <Link to={to(MEMBER_LOGIN_PATH)} className={classNames.link} onClick={onLogin}>
            {t('kasl.member.login.title')}
          </Link>
        }
      >
        {t('kasl.member.suspended.ended')}
      </Result>
    );
  } else {
    content = (
      <>
        {/* 글 목록이 길면 탈퇴 구역이 화면 밖에 있다. 주소의 #은 바꾸지 않고 그 제목으로 초점만 옮긴다(내 정보의 바로가기와 같다) */}
        <p>
          <a
            href={`#${WITHDRAW_ANCHOR}`}
            className={classNames.link}
            onClick={(event) => {
              const target = document.getElementById(WITHDRAW_ANCHOR);
              if (target === null) return;
              event.preventDefault();
              target.focus();
            }}
          >
            {t('kasl.member.suspended.withdraw.jump')}
          </a>
        </p>
        <OwnContents context={context} onEnded={again} />
        <SuspendedWithdrawal
          context={context}
          onEnded={again}
          onDone={() => {
            goHome(t('kasl.member.me.withdraw.done'));
          }}
        />
        <FailureAlert error={failure} classNames={classNames} />
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            aria-disabled={leaving ? true : undefined}
            onClick={leave}
          >
            {t('kasl.member.suspended.leave')}
          </button>
        </p>
      </>
    );
  }
  return (
    <div ref={rootRef} data-kasl-member-suspended="">
      <Frame
        name="suspended"
        title={t('kasl.member.suspended.title')}
        lead={ended ? undefined : t('kasl.member.suspended.lead')}
        classNames={classNames}
      >
        {content}
      </Frame>
    </div>
  );
}

/** 지울 글 */
interface Target {
  group: MemberSuspendedContentGroup;
  item: MemberSuspendedContentItem;
}

/** 내가 쓴 글과 댓글: 기능별 한 쪽씩 */
function OwnContents({ context, onEnded }: { context: PageContext; onEnded: () => void }) {
  const { api, classNames, options } = context;
  const { loading: Loading, failed: Failed } = options;
  const t = useMemberT();
  const locale = useLocale();
  const listRef = useRef<HTMLElement>(null);
  const focusAfterRender = useFocusAfterRender();
  const [groups, setGroups] = useState<MemberSuspendedContentGroup[] | null>(null);
  const [loadFailed, setLoadFailed] = useState(false);
  const [target, setTarget] = useState<Target | null>(null);
  const [busy, setBusy] = useState(false);
  const [dialogFailure, setDialogFailure] = useState<unknown>(null);
  const [failure, setFailure] = useState<unknown>(null);
  const [done, setDone] = useState(false);

  const load = useCallback(
    () =>
      api.suspendedContent().then(
        (found) => {
          setLoadFailed(false);
          setGroups(found.groups);
        },
        (error: unknown) => {
          if (isSuspendedLoginAgain(error)) onEnded();
          else setLoadFailed(true);
        },
      ),
    [api, onEnded],
  );
  useEffect(() => {
    void load();
  }, [load]);

  /** 그 기능의 제목으로, 목록에서 빠졌으면 구역의 제목으로 초점을 옮긴다 */
  const focusGroup = (handler: string) => {
    focusAfterRender(
      () =>
        listRef.current?.querySelector<HTMLElement>(
          `[data-kasl-member-suspended-group="${handler}"] h3`,
        ) ??
        listRef.current?.querySelector('h2') ??
        null,
    );
  };
  const replace = (handler: string, next: MemberSuspendedContentGroup | undefined) => {
    setGroups(
      (current) =>
        current?.flatMap((group) =>
          group.handler !== handler
            ? [group]
            : next === undefined || next.items.length === 0
              ? []
              : [next],
        ) ?? null,
    );
  };
  /** 한 기능의 한 쪽을 읽는다. 지워서 빈 쪽이 됐으면 앞쪽을 읽는다 */
  const read = async (handler: string, page: number) => {
    const next = (await api.suspendedContent(handler, page)).groups[0];
    return next?.items.length === 0 && page > 1
      ? (await api.suspendedContent(handler, page - 1)).groups[0]
      : next;
  };

  const turn = (group: MemberSuspendedContentGroup, page: number) => {
    if (busy) return;
    setBusy(true);
    setFailure(null);
    setDone(false);
    read(group.handler, page)
      .then(
        (next) => {
          replace(group.handler, next);
          focusGroup(group.handler);
          announce(t('kasl.member.suspended.content.page', { page: next?.page ?? 1 }));
        },
        (error: unknown) => {
          if (isSuspendedLoginAgain(error)) onEnded();
          else setFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const remove = async ({ group, item }: Target) => {
    setBusy(true);
    setDialogFailure(null);
    try {
      try {
        await api.deleteSuspendedContent(group.handler, item.id);
      } catch (error) {
        // 다른 창에서 먼저 지웠다: 지운 것과 같다
        if (!isApiError(error, 'not-found')) throw error;
      }
    } catch (error) {
      setBusy(false);
      if (isSuspendedLoginAgain(error)) onEnded();
      else setDialogFailure(error);
      return;
    }
    const rest = { ...group, items: group.items.filter((other) => other.id !== item.id) };
    let next: MemberSuspendedContentGroup | undefined = rest;
    let ended = false;
    try {
      next = await read(group.handler, group.page);
    } catch (error) {
      // 지우기는 끝났다: 목록을 다시 읽지 못했으면 지운 것만 뺀다
      ended = isSuspendedLoginAgain(error);
      if (!ended) setFailure(error);
    }
    announce(t('kasl.member.suspended.content.deleted'));
    setBusy(false);
    setTarget(null);
    if (ended) {
      onEnded();
      return;
    }
    setDone(true);
    replace(group.handler, next);
    focusGroup(group.handler);
  };

  /** 신고로 조치된 글은 본인에게도 내용을 보이지 않는다 */
  const summaryOf = (item: MemberSuspendedContentItem) =>
    item.summary === '' ? t('kasl.member.suspended.content.measured') : item.summary;

  return (
    <section ref={listRef} className={classNames.section} data-kasl-member-suspended-content="">
      <h2 className={classNames.sectionTitle}>{t('kasl.member.suspended.content.title')}</h2>
      {done && (
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {t('kasl.member.suspended.content.deleted')}
        </p>
      )}
      <FailureAlert error={failure} classNames={classNames} />
      {loadFailed ? (
        <Failed
          onRetry={() => {
            void load();
          }}
        />
      ) : groups === null ? (
        <Loading />
      ) : groups.length === 0 ? (
        <p>{t('kasl.member.suspended.content.empty')}</p>
      ) : (
        groups.map((group) => (
          <div key={group.handler} data-kasl-member-suspended-group={group.handler}>
            <h3 className={classNames.subsectionTitle}>{group.name}</h3>
            <ul>
              {group.items.map((item) => (
                <li key={item.id} className="border-line border-b py-3">
                  <p className="min-w-0 wrap-anywhere">{summaryOf(item)}</p>
                  <p className={classNames.actions}>
                    <time dateTime={item.writtenAt}>{formatDateTime(item.writtenAt, locale)}</time>
                    <button
                      type="button"
                      className={classNames.secondaryButton}
                      aria-label={t('kasl.member.suspended.content.deleteLabel', {
                        summary: summaryOf(item),
                      })}
                      onClick={() => {
                        setDone(false);
                        setDialogFailure(null);
                        setTarget({ group, item });
                      }}
                    >
                      {t('kasl.member.suspended.content.delete')}
                    </button>
                  </p>
                </li>
              ))}
            </ul>
            {(group.page > 1 || group.hasNext) && (
              <nav
                aria-label={t('kasl.member.suspended.content.pages', { name: group.name })}
                className={`mt-4 ${classNames.actions ?? ''}`}
              >
                {group.page > 1 && (
                  <button
                    type="button"
                    className={classNames.secondaryButton}
                    aria-disabled={busy ? true : undefined}
                    onClick={() => {
                      turn(group, group.page - 1);
                    }}
                  >
                    {t('kasl.member.suspended.content.previous')}
                  </button>
                )}
                <span>{t('kasl.member.suspended.content.page', { page: group.page })}</span>
                {group.hasNext && (
                  <button
                    type="button"
                    className={classNames.secondaryButton}
                    aria-disabled={busy ? true : undefined}
                    onClick={() => {
                      turn(group, group.page + 1);
                    }}
                  >
                    {t('kasl.member.suspended.content.next')}
                  </button>
                )}
              </nav>
            )}
          </div>
        ))
      )}
      <ConfirmStep
        open={target !== null}
        title={t('kasl.member.suspended.content.deleteTitle')}
        body={
          <>
            {target !== null && <strong className="wrap-anywhere">{summaryOf(target.item)}</strong>}
            <br />
            {t('kasl.member.suspended.content.deleteConfirm')}
          </>
        }
        confirmLabel={t('kasl.member.suspended.content.delete')}
        danger
        busy={busy}
        error={dialogFailure}
        onConfirm={() => {
          if (target !== null && !busy) void remove(target);
        }}
        onCancel={() => {
          setTarget(null);
        }}
        classNames={classNames}
      />
    </section>
  );
}

/** 회원 탈퇴: 내 정보의 탈퇴와 같고 비밀번호는 다시 묻지 않는다(방금 로그인으로 확인했다) */
function SuspendedWithdrawal({
  context,
  onEnded,
  onDone,
}: {
  context: PageContext;
  onEnded: () => void;
  onDone: () => void;
}) {
  const { api, classNames } = context;
  const t = useMemberT();
  const notices = useWithdrawalNotices(api.suspendedWithdrawalNotices, (error) => {
    if (!isSuspendedLoginAgain(error)) return false;
    onEnded();
    return true;
  });
  // 바로 탈퇴하지 않고 고른 것을 다시 보여 확인받는다 (WCAG 3.3.4)
  const [review, setReview] = useState<MemberContentChoice | null>(null);
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState<unknown>(null);
  const form = useForm<{ contentChoice: MemberContentChoice | '' }>({
    // 글의 처리에는 기본값이 없다: 회원이 직접 고른다
    initialValues: { contentChoice: '' },
    validate: (values): Record<string, string> =>
      values.contentChoice === '' ? { contentChoice: t('kasl.member.error.contentChoice') } : {},
    onSubmit: (values) => {
      if (values.contentChoice === '') return;
      setFailure(null);
      setReview(values.contentChoice);
    },
  });
  const confirm = () => {
    if (review === null || busy) return;
    setBusy(true);
    setFailure(null);
    api.withdrawSuspended(review).then(onDone, (error: unknown) => {
      setBusy(false);
      if (isSuspendedLoginAgain(error)) {
        setReview(null);
        onEnded();
      } else setFailure(error);
    });
  };
  return (
    <section className={classNames.section} data-kasl-member-suspended-withdraw="">
      <h2 id={WITHDRAW_ANCHOR} tabIndex={-1} className={classNames.sectionTitle}>
        {t('kasl.member.suspended.withdraw.title')}
      </h2>
      <form noValidate className={classNames.form} onSubmit={form.handleSubmit}>
        <p className={classNames.help}>{t('kasl.member.suspended.withdraw.help')}</p>
        <ChoiceRow
          legend={t('kasl.member.me.withdraw.content.legend')}
          choices={[
            {
              value: 'KEEP',
              label: t('kasl.member.me.withdraw.content.keep'),
              description: t('kasl.member.me.withdraw.content.keepNotice'),
            },
            { value: 'DELETE', label: t(deleteChoiceKey(notices)) },
          ]}
          {...form.field('contentChoice')}
          classNames={classNames}
        />
        <WithdrawalNoticeList loaded={notices} classNames={classNames} />
        <p className={classNames.actions}>
          <button type="submit" className={classNames.dangerButton ?? classNames.secondaryButton}>
            {t('kasl.member.me.withdraw.submit')}
          </button>
        </p>
      </form>
      <ConfirmStep
        open={review !== null}
        title={t('kasl.member.me.withdraw.confirm.title')}
        body={
          <>
            {t('kasl.member.me.withdraw.confirm.body')} {t(chosenKey(notices, review ?? undefined))}
            <WithdrawalNoticeList loaded={notices} classNames={classNames} confirming />
          </>
        }
        confirmLabel={t('kasl.member.me.withdraw.submit')}
        danger
        busy={busy}
        error={failure}
        onConfirm={confirm}
        onCancel={() => {
          setReview(null);
        }}
        classNames={classNames}
      />
    </section>
  );
}
