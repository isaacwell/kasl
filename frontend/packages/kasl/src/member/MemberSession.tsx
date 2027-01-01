import { ToneIcon } from '../ui/Alert.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { type ApiClient, api as defaultClient } from '../api/client.ts';
import { isApiError } from '../api/errors.ts';
import { apiKey } from '../api/query.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { Dialog, DialogDescription, DialogTitle } from '../headless/Dialog.tsx';
import {
  expireMemberHint,
  hasMemberHint,
  isMemberHintExpired,
  setMemberHint,
  setSessionEndWindowOpen,
  useMemberHint,
} from '../site/member-hint.ts';
import { setMemberTermsUnagreed, useMemberTermsUnagreed } from '../site/member-terms.ts';
import { createSessionCountdownStore, useSessionTimeout } from '../site/session.ts';
import { useMemberShellT } from './messages/shell.ts';
import { useLocalePath } from '../routing/RouterShell.tsx';
import {
  MEMBER_IDLE_TIMEOUT,
  MEMBER_LOGIN_PATH,
  MEMBER_ME_URL,
  type MemberApi,
  createMemberApi,
  memberActivityAt,
} from './api.ts';
import { clearDraftsOfOtherMembers } from './drafts.ts';
import type { MemberClassNames } from './parts.tsx';
import type { MemberMe, MemberSessionClock } from './types.ts';

// 회원 세션의 표시는 댓글 모듈도 쓰므로 공개 사이트 쪽에 있다
export { setMemberHint, useMemberHint } from '../site/member-hint.ts';

/**
 * 로그인한 회원의 정보. 로그인하지 않았으면 `me`가 null이다.
 *
 * @param always 표시가 없어도 묻는다(내 정보 화면). 기본은 표시가 있을 때만 묻는다
 */
export function useMember(memberApi: MemberApi, always = false) {
  const hinted = useMemberHint();
  const query = useQuery({
    queryKey: apiKey(MEMBER_ME_URL),
    queryFn: async ({ client: cache }): Promise<{ me: MemberMe | null; receivedAt: number }> => {
      try {
        const me = await memberApi.me();
        // 이 화면을 연 뒤 처음 받은 내 정보다: 다른 탭에서 로그인한 회원이면 이 탭에 앞 회원의 작성분이 남아 있을 수 있다.
        // 그 뒤에 회원이 바뀐 것은 로그인하는 호출이 지운다(쓰던 편집기가 떠 있을 수 있어 여기서는 지우지 않는다)
        if (cache.getQueryData(apiKey(MEMBER_ME_URL)) === undefined) {
          clearDraftsOfOtherMembers(me.id);
        }
        setMemberHint(true);
        return { me, receivedAt: Date.now() };
      } catch (error) {
        if (!isApiError(error, 'unauthorized')) throw error;
        setMemberHint(false);
        return { me: null, receivedAt: Date.now() };
      }
    },
    enabled: always || hinted,
    staleTime: 60_000,
  });
  // 내 정보가 새로 올 때마다(불러오기, 로그인, 동의, 로그아웃) 막힌 기능을 그리지 않는 화면에도 알린다
  const { data } = query;
  useEffect(() => {
    if (data !== undefined) {
      setMemberTermsUnagreed(data.me?.terms.agreementRequired ?? false, data.me?.id ?? null);
    }
  }, [data]);
  return query;
}

export interface MemberSessionProps {
  classNames?: Pick<
    MemberClassNames,
    'dialog' | 'dialogBackdrop' | 'dialogTitle' | 'button' | 'alert' | 'actions'
  >;
  client?: ApiClient;
}

const MINUTE = 60_000;

/** 머리글의 회원 링크 옆 "자동 로그아웃까지 N분 [연장]"에 넘기는 값 */
export const memberCountdown = createSessionCountdownStore();

/**
 * 회원 세션의 만료 예고 (KWCAG 6.2.1). 사이트의 레이아웃에 하나 둔다.
 * 로그인하지 않은 방문자에게는 아무것도 하지 않는다(API도 부르지 않는다).
 *
 * 관리자와 같은 시계(`useSessionTimeout`)를 쓴다: 만료 2분 전에 `aria-live`로 예고하고, 1분 전에 경고 대화상자를 띄워
 * [계속 이용] 한 번으로 연장한다. 활동 신호(`keepalive`)는 사용자의 입력이 있었을 때와 [계속 이용]에서만 보낸다.
 *
 * 최대 유지 시간(로그인한 때부터 24시간)이 비활동 만료보다 먼저 오면 서버가 만료 시각을 그 시각으로 준다. 그때의 경고는
 * 연장할 수 없다는 안내이고 [확인]으로 닫는다. "로그인 유지"를 켠 기기(`session.keepLogin`)에서는 경고를 띄우지 않는다:
 * 세션이 끝나도 다음 요청에서 서버가 새 세션을 연다.
 *
 * 다른 탭에서 로그아웃했거나 서버가 로그인이 끝났다고 답하면(401) 시계를 끄고 머리글을 로그인하지 않은 상태로 맞춘다. 창은 띄우지 않고
 * 화면도 감추지 않는다: 쓰던 글은 그 화면이 남기고 다시 로그인하는 길을 알린다.
 *
 * 로그인 뒤 머리글의 회원 링크 옆에 남은 분과 [연장]을 늘 보인다(`MemberLink`). 그 값은 이 부품이 넘긴다.
 * 최대 유지 시간에 닿아 더 늘릴 수 없으면 [연장] 없이 남은 분만 보인다.
 */
export function MemberSession({ classNames = {}, client = defaultClient }: MemberSessionProps) {
  const t = useMemberShellT();
  const to = useLocalePath();
  const navigate = useNavigate();
  const { pathname, search, hash } = useLocation();
  const queryClient = useQueryClient();
  const [memberApi] = useState(() => createMemberApi(client));
  const member = useMember(memberApi);
  // 시계가 끝나기 전에 로그인이 끝났다(다른 탭의 로그아웃, 401). 그때 받아 둔 내 정보는 다시 받을 때까지 쓰지 않는다
  const hinted = useMemberHint();
  const [seenHint, setSeenHint] = useState(hinted);
  const [endedAt, setEndedAt] = useState<number | null>(null);
  if (seenHint !== hinted) {
    setSeenHint(hinted);
    if (!hinted && !isMemberHintExpired()) setEndedAt(member.dataUpdatedAt);
  }
  const ended = endedAt !== null && endedAt === member.dataUpdatedAt;
  useEffect(() => {
    // 다시 로그인했다. 다른 회원일 수 있으므로 내 정보를 새로 받는다
    if (hinted && ended) void queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_ME_URL) });
  }, [hinted, ended, queryClient]);
  const unagreed = useMemberTermsUnagreed();
  useEffect(() => {
    // 받아 둔 내 정보는 로그인이 끝난 회원의 것이다: 다시 받을 때까지 동의하지 않은 회원이 누구인지 모른다고 적는다
    if (ended && unagreed) setMemberTermsUnagreed(true, null);
  }, [ended, unagreed]);
  useEffect(
    () =>
      client.use({
        onUnauthorized: () => {
          if (hasMemberHint()) setMemberHint(false);
        },
      }),
    [client],
  );
  const me = ended ? null : (member.data?.me ?? null);
  const [keptAt, setKeptAt] = useState<number | undefined>(undefined);
  const [kept, setKept] = useState<MemberSessionClock | undefined>(undefined);
  /** [확인]으로 닫은 "최대 유지 시간" 경고: 그 세션의 최대 유지 시각 */
  const [dismissedFor, setDismissedFor] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);
  const continueRef = useRef<HTMLButtonElement>(null);
  // 로그아웃하면 연장한 시각도 버린다. 남겨 두면 다시 로그인한 세션이 앞 세션의 시각으로 끝난 것이 된다
  if (me === null && (kept !== undefined || keptAt !== undefined)) {
    setKept(undefined);
    setKeptAt(undefined);
  }
  const loaded =
    me === null || member.data === undefined
      ? undefined
      : memberActivityAt(me.session, member.data.receivedAt);

  const session = kept ?? me?.session;
  // 만료 시각이 최대 유지 시간에 닿았다: 더 연장할 수 없다
  const capped =
    session !== undefined && Date.parse(session.maxExpiresAt) <= Date.parse(session.idleExpiresAt);
  const keepLogin = me?.session.keepLogin === true;
  const dismissed = capped && dismissedFor === session.maxExpiresAt;

  const { stage, expiresAt, extend } = useSessionTimeout({
    idleTimeout: MEMBER_IDLE_TIMEOUT,
    enabled: me !== null && !keepLogin,
    syncedActivityAt: keptAt ?? loaded,
    keepAlive: async () => {
      const clock = await memberApi.keepAlive();
      setKept(clock);
      setKeptAt(memberActivityAt(clock, Date.now()));
    },
    onExpire: expireMemberHint,
  });
  const expired = stage === 'expired';
  useEffect(() => {
    if (!expired) return undefined;
    setSessionEndWindowOpen(true);
    return () => {
      setSessionEndWindowOpen(false);
    };
  }, [expired]);

  const noticeText = t('kasl.session.notice', { minutes: 2 });
  useEffect(() => {
    if (stage === 'notice') announce(noticeText);
  }, [stage, noticeText]);

  const keep = () => {
    setFailed(false);
    void extend().then((extended) => {
      setFailed(!extended);
      if (extended) announce(t('kasl.session.extended'));
      else if (stage !== 'warning') announce(t('kasl.session.extendFailed'), 'assertive');
    });
  };
  const keepRef = useRef(keep);
  useEffect(() => {
    keepRef.current = keep;
  });
  useEffect(() => {
    if (me === null || expiresAt === null || expired) {
      memberCountdown.set(null);
      return undefined;
    }
    memberCountdown.set({
      expiresAt,
      updatedAt: Date.now(),
      ...(capped
        ? {}
        : {
            extend: () => {
              keepRef.current();
            },
          }),
    });
    return () => {
      memberCountdown.set(null);
    };
  }, [me, expiresAt, expired, capped]);

  if (me === null && !expired) return null;
  const toLogin = () => {
    queryClient.setQueryData(apiKey(MEMBER_ME_URL), { me: null, receivedAt: Date.now() });
    // 로그인하면 보던 화면으로 돌아온다: 글을 쓰던 화면이면 이 탭에 자동 보관한 본문을 이어서 쓸 수 있다
    const next = encodeURIComponent(`${pathname}${search}${hash}`);
    void navigate(`${to(MEMBER_LOGIN_PATH)}?next=${next}`);
  };
  const dismiss = () => {
    setDismissedFor(session?.maxExpiresAt ?? null);
  };
  const action = expired ? toLogin : capped ? dismiss : keep;
  return (
    <Dialog
      open={(stage === 'warning' && !dismissed) || expired}
      role="alertdialog"
      // 로그아웃된 뒤에는 내 정보나 쓰던 글이 창 뒤로 보이지 않게 한다. 관리자 화면과 같다
      hidesPage={expired}
      closeOnEscape={false}
      onClose={action}
      initialFocus={continueRef}
      {...(classNames.dialog === undefined ? {} : { className: classNames.dialog })}
      {...(classNames.dialogBackdrop === undefined
        ? {}
        : { backdropClassName: classNames.dialogBackdrop })}
    >
      <DialogTitle
        {...(classNames.dialogTitle === undefined ? {} : { className: classNames.dialogTitle })}
      >
        {t(expired ? 'kasl.session.expiredTitle' : 'kasl.session.warningTitle')}
      </DialogTitle>
      <DialogDescription>
        {expired
          ? t(capped ? 'kasl.member.session.maxExpiredBody' : 'kasl.member.session.expiredBody')
          : capped
            ? t('kasl.member.session.maxWarningBody', { minutes: MINUTE / MINUTE })
            : t('kasl.member.session.warningBody', { minutes: MINUTE / MINUTE })}
      </DialogDescription>
      {failed && !expired && (
        <p role="alert" className={classNames.alert}>
          <ToneIcon tone="danger" />
          {t('kasl.session.extendFailed')}
        </p>
      )}
      <p className={classNames.actions}>
        <button ref={continueRef} type="button" className={classNames.button} onClick={action}>
          {t(
            expired
              ? 'kasl.session.login'
              : capped
                ? 'kasl.member.session.maxOk'
                : 'kasl.member.session.continue',
          )}
        </button>
      </p>
    </Dialog>
  );
}
