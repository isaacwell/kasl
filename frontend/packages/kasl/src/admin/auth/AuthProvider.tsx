import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import {
  type ReactNode,
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useLocation, useNavigate } from 'react-router';
import { type ApiClient, api } from '../../api/client.ts';
import { isApiError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { AdminMe, AdminSession } from '../../api/types.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { AdminDialog, ReauthPrompt } from '../AdminDialog.tsx';
import { Button } from '../Button.tsx';
import { ErrorIcon } from '../icons.tsx';
import { SessionTimeoutWarning } from '../SessionTimeoutWarning.tsx';
import { clearDraftsOf, flushDraftsForSessionEnd, resumeDrafts } from '../../editor/draft.ts';
import { type AuthApi, PASSKEYS_URL, RECOVERY_CODES_URL, createAuthApi } from './auth-api.ts';
import { describeAuthError } from './errors.ts';
import { type Permission, can } from './permissions.ts';
import { MAX_LIFETIME_WARNING_BEFORE, type SessionClock, toSessionClock } from './session-clock.ts';

/** 관리자 주소 아래의 코어 화면 경로 */
export const LOGIN_PATH = '/login';
export const SETUP_PATH = '/setup';
export const ACCOUNT_PATH = '/account';
/** 복구 코드로 로그인(입력 화면, 그리고 메일의 확인 링크가 여는 화면) */
export const RECOVERY_PATH = '/recovery';
/** 기기 추가 링크가 여는 화면 */
export const DEVICE_PATH = '/device';
/** 이메일 확인 링크가 여는 화면 */
export const VERIFY_EMAIL_PATH = '/verify-email';

/**
 * 인증 상태.
 * `loading`(확인 중) → `anonymous`(로그인하지 않음) 또는 `authenticated`. `error`는 서버에 물어보지 못한 경우다.
 */
export type AuthStatus = 'loading' | 'anonymous' | 'authenticated' | 'error';

/** 세션이 끝난 이유. 안내 문구가 달라진다 */
export type SessionEndReason = 'idle' | 'max' | 'server' | 'other-tab';

/** 로그인 화면으로 넘길 때 함께 보내는 값 */
export interface LoginLocationState {
  /** 로그인한 뒤 돌아갈 경로(쿼리 포함) */
  from?: string;
  /** 방금 로그아웃했는지. 로그인 화면이 안내를 보인다 */
  loggedOut?: boolean;
}

interface Snapshot {
  me: AdminMe;
  clock: SessionClock;
}

export interface AuthContextValue {
  status: AuthStatus;
  /** 현재 사용자. 로그인하지 않았으면 null */
  me: AdminMe | null;
  /** 세션의 시각 값(이 기기의 시계). 로그인하지 않았으면 null */
  clock: SessionClock | null;
  /** 인증 API. 화면이 같은 클라이언트로 부르게 한다 */
  authApi: AuthApi;
  /** 이 화면의 API 클라이언트. 코어 화면이 재인증·세션 종료 처리를 함께 받는 클라이언트로 부른다 */
  client: ApiClient;
  /** 패스키로 로그인한다. 실패하면 던진다(`describeAuthError`로 문구를 만든다) */
  login: () => Promise<AdminMe>;
  /** 로그아웃하고 로그인 화면으로 간다 */
  logout: () => Promise<void>;
  /** 내 계정의 것(이메일 확인, 패스키 수 등)을 바꾼 뒤 부른다. 현재 사용자를 다시 불러오고, 로그인해 있는 다른 탭도 다시 읽게 알린다 */
  refresh: () => Promise<void>;
  /** 서버가 이 세션을 끝낸 것을 화면이 먼저 알 때 부른다(지금 쓰는 패스키를 지웠을 때 등). 로그인 화면으로 간다 */
  signedOut: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

/**
 * 로그아웃 등으로 이미 로그인 화면에 보내는 중이면 함께 보내는 값, 아니면 null. 이동은 transition이라 그려지기 전에 화면이 먼저 로그인하지
 * 않은 상태로 그려질 수 있다. 그때 `RequireAuth`가 보던 주소로 다시 보내면 로그아웃했다는 안내가 사라지므로 이 값을 그대로 보낸다
 */
export const LoginStateContext = createContext<() => LoginLocationState | null>(() => null);

/** 현재 사용자 캐시의 키. `me` 응답과 세션 시계를 함께 둔다 */
export const AUTH_QUERY_KEY = ['kasl', 'admin', 'auth'] as const;

/**
 * 로그인 세션 동안만 탭 저장소(`sessionStorage`)에 둘 값의 이름 앞부분. 로그아웃·세션 종료(401, 만료, 다른 탭의 로그아웃) 때
 * 이 이름으로 시작하는 값을 모두 지운다. 선택 모듈이 로그인한 사람의 것을 탭에 둘 때 쓴다(AI 챗봇의 서명된 대화)
 */
export const ADMIN_SESSION_STORAGE_PREFIX = 'kasl-admin-session:';

/** 로그인 세션 동안만 둔 탭 저장소의 값을 지운다 */
export function clearAdminSessionStorage(): void {
  try {
    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const key = sessionStorage.key(index);
      if (key?.startsWith(ADMIN_SESSION_STORAGE_PREFIX) === true) sessionStorage.removeItem(key);
    }
  } catch {
    // 저장소를 쓸 수 없으면 지울 것도 없다
  }
}

/** 탭끼리 로그인·로그아웃과 내 계정이 바뀐 것을 알리는 채널 */
const AUTH_CHANNEL = 'kasl-admin-auth';

/** 로그인해 있던 화면이 다시 읽었더니 그 세션이 없다(끝났거나 다른 계정으로 바뀌었다) */
class SessionGoneError extends Error {}

/**
 * 다시 읽은 현재 사용자를 지금 것에 합친다. 세션 값은 서버가 더 나중의 활동을 알 때만 바꾼다: 활동 신호와 엇갈려 늦게 온 응답이 만료 시계를
 * 되돌리지 않게 한다
 */
function mergeSnapshot(current: Snapshot | null, me: AdminMe): Snapshot {
  if (
    current === null ||
    Date.parse(me.session.lastActivityAt) > Date.parse(current.me.session.lastActivityAt)
  ) {
    return { me, clock: toSessionClock(me.session) };
  }
  return { me: { ...me, session: current.me.session }, clock: current.clock };
}

/**
 * 다른 탭이나 다른 기기에서 끝날 일이 남아 있는지: 확인을 기다리는 이메일, 하나뿐인 패스키(기기 추가 링크). 화면이 안내를 보이는 동안이며
 * `AccountReminders`의 조건과 짝이다
 */
function awaitsElsewhere(me: AdminMe): boolean {
  const unverified = (me.email ?? null) !== null && !me.emailVerified;
  return unverified || (me.pendingEmail ?? null) !== null || me.passkeyCount <= 1;
}

const MINUTE = 60_000;

/** 인증 상태를 읽는다. `createAdminApp`이 만든 화면 안에서만 쓸 수 있다. */
export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (value === null) throw new Error('AuthProvider 밖에서는 쓸 수 없습니다');
  return value;
}

/** 로그인한 관리자의 id. 로그인하지 않았거나 인증 상태 밖(스타일 가이드, 부품 테스트)이면 null */
export function useSignedInAdminId(): string | null {
  const id = useContext(AuthContext)?.me?.id;
  return id === undefined ? null : String(id);
}

/** 로그인한 사용자. 로그인이 필요한 화면(관리자 배치 안) 전용이다. */
export function useMe(): AdminMe {
  const { me } = useAuth();
  if (me === null) throw new Error('로그인한 화면에서만 쓸 수 있습니다');
  return me;
}

/**
 * 그 권한이 있는지. 동작 권한이 없는 버튼을 그리지 않을 때 쓴다:
 * `const canEdit = useCan('notice:UPDATE'); … {canEdit && <Button>수정</Button>}`.
 * 화면은 편의일 뿐이고 판단은 서버가 한다.
 */
export function useCan(permission: Permission): boolean {
  return can(useAuth().me, permission);
}

export interface CanProps {
  permission: Permission;
  children: ReactNode;
}

/** 권한이 있을 때만 안의 것을 그린다. */
export function Can({ permission, children }: CanProps) {
  return useCan(permission) ? children : null;
}

export interface AuthProviderProps {
  /** 기본은 공용 클라이언트(`api`). 사이트 기능의 요청도 재인증·세션 종료 처리를 함께 받는다 */
  client?: ApiClient;
  children: ReactNode;
}

/**
 * 관리자 화면의 인증 상태와 그에 딸린 창을 한곳에서 맡는다.
 *
 * - `me`로 로그인 여부·권한·메뉴를 알아낸다.
 * - 재인증: 어떤 요청이든 403 `reauth-required`를 받으면 재인증 창을 띄우고, 끝나면 API 클라이언트가 원래 요청을 다시 보낸다.
 * - 세션: 서버의 시각 값으로 만료 경고를 맞추고 활동 신호를 보낸다. 최대 유지 시간 10분 전에 알린다.
 * - 세션이 끝나면(401, 만료, 다른 탭의 로그아웃) "로그아웃되었습니다" 창을 띄운다. 자리를 비운 사이 다른 사람이 보지 못하게
 *   다시 로그인할 때까지 뒤 화면을 숨긴다. 화면을 떼지는 않으므로 작성 중인 내용이 그대로 있고, 그 자리에서 패스키로 다시 로그인하면 이어서 작업한다. 저절로 이동하지 않는다.
 * - 내 계정의 일을 다른 탭에서 끝내면(확인 이메일의 링크 등) 채널로 알림을 받아 `me`를 다시 읽는다. 다른 기기나 브라우저에서 끝냈을 수도
 *   있으므로, 그런 일이 남아 있는 동안은 이 탭으로 돌아올 때와 내 계정에 들어갈 때도 다시 읽는다.
 */
export function AuthProvider({ client = api, children }: AuthProviderProps) {
  const t = useKaslAdminT();
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const location = useLocation();
  const authApi = useMemo(() => createAuthApi(client), [client]);

  const query = useQuery({
    queryKey: AUTH_QUERY_KEY,
    queryFn: async ({ signal }): Promise<Snapshot | null> => {
      // 응답을 받은 뒤의 값과 비교한다: 기다리는 동안 활동 신호나 재인증이 세션 값을 바꿨을 수 있다
      const known = () => queryClient.getQueryData<Snapshot | null>(AUTH_QUERY_KEY) ?? null;
      try {
        const me = await authApi.me(signal);
        const current = known();
        if (current !== null && current.me.id !== me.id) throw new SessionGoneError();
        return mergeSnapshot(current, me);
      } catch (error) {
        if (!isApiError(error, 'unauthorized')) throw error;
        // 로그인해 있던 화면이면 null로 바꾸지 않는다: 로그인 화면으로 넘어가 작성 중인 내용을 잃는다. `reload`가 그 자리에서 알린다
        if (known() !== null) throw new SessionGoneError();
        return null;
      }
    },
    retry: false,
    staleTime: Infinity,
    gcTime: Infinity,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });
  const snapshot = query.data ?? null;
  let status: AuthStatus;
  if (query.data === undefined) status = query.isError ? 'error' : 'loading';
  else status = query.data === null ? 'anonymous' : 'authenticated';

  const [ended, setEnded] = useState<SessionEndReason | null>(null);
  const [reauthOpen, setReauthOpen] = useState(false);
  /** 최대 유지 시간 경고가 떴을 때 남은 분. 뜨지 않았으면 null */
  const [maxWarning, setMaxWarning] = useState<number | null>(null);
  /** 로그인할 때마다 올린다. 세션 시계를 새 세션으로 처음부터 다시 잰다 */
  const [epoch, setEpoch] = useState(0);
  const pendingReauth = useRef<{ promise: Promise<boolean>; resolve: (ok: boolean) => void }>(null);
  const channel = useRef<BroadcastChannel | null>(null);
  const authenticated = useRef(false);
  /** 로그인해 있고 세션이 끝났다는 창도 없는지. 창이 떠 있는 동안은 다시 읽지 않는다: 다시 로그인하기 전의 화면을 그대로 둔다 */
  const active = status === 'authenticated' && ended === null;
  const activeRef = useRef(false);
  const loginState = useRef<LoginLocationState | null>(null);
  const readLoginState = useCallback(() => loginState.current, []);
  useEffect(() => {
    authenticated.current = status === 'authenticated';
    activeRef.current = active;
  });

  const setSnapshot = useCallback(
    (next: Snapshot | null) => {
      queryClient.setQueryData(AUTH_QUERY_KEY, next);
    },
    [queryClient],
  );

  const updateSession = useCallback(
    (session: AdminSession) => {
      queryClient.setQueryData<Snapshot | null>(AUTH_QUERY_KEY, (current) =>
        current === null || current === undefined
          ? current
          : { me: { ...current.me, session }, clock: toSessionClock(session) },
      );
    },
    [queryClient],
  );

  const finishReauth = useCallback((ok: boolean) => {
    pendingReauth.current?.resolve(ok);
    pendingReauth.current = null;
    setReauthOpen(false);
  }, []);

  const markEnded = useCallback(
    (reason: SessionEndReason) => {
      if (!authenticated.current) return;
      // 작성 중인 본문은 지우지 않고 바로 저장해 둔다: 다시 로그인한 뒤 복구한다
      flushDraftsForSessionEnd();
      clearAdminSessionStorage();
      finishReauth(false);
      setMaxWarning(null);
      setEnded((current) => current ?? reason);
    },
    [finishReauth],
  );

  // 어떤 요청이든 재인증 요구와 세션 종료를 여기서 받는다
  useEffect(
    () =>
      client.use({
        reauth: () => {
          if (pendingReauth.current === null) {
            let resolve: (ok: boolean) => void = () => undefined;
            const promise = new Promise<boolean>((done) => {
              resolve = done;
            });
            pendingReauth.current = { promise, resolve };
            setReauthOpen(true);
          }
          return pendingReauth.current.promise;
        },
        onUnauthorized: () => {
          markEnded('server');
        },
      }),
    [client, markEnded],
  );

  const reload = useCallback(async () => {
    // 처음 불러오는 중이면 그 요청에 묻어가지 않고 새로 묻는다.
    // 방금 바꾼 것(이메일 확인 등)보다 먼저 떠난 응답을 최신으로 착각하지 않기 위해서다
    await queryClient.cancelQueries({ queryKey: AUTH_QUERY_KEY });
    const { error } = await query.refetch();
    if (error instanceof SessionGoneError) markEnded('server');
    // refetch는 렌더링마다 새 함수지만 같은 쿼리를 가리킨다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [queryClient, markEnded]);

  // 탭끼리 로그인·로그아웃과 내 계정이 바뀐 것을 나눈다
  useEffect(() => {
    if (typeof BroadcastChannel !== 'function') return undefined;
    const opened = new BroadcastChannel(AUTH_CHANNEL);
    channel.current = opened;
    opened.onmessage = (event: MessageEvent<{ type?: unknown }>) => {
      if (event.data.type === 'logout') markEnded('other-tab');
      else if (event.data.type === 'login' && !authenticated.current) void query.refetch();
      else if (event.data.type === 'account' && activeRef.current) {
        void reload();
        // 내 계정 화면을 나란히 띄워 두었으면 그 목록도 맞춘다. 보이지 않는 조회는 다음에 열 때 받는다
        for (const url of [PASSKEYS_URL, RECOVERY_CODES_URL]) {
          void queryClient.invalidateQueries({ queryKey: apiKey(url) });
        }
      }
    };
    return () => {
      opened.close();
      channel.current = null;
    };
    // refetch는 렌더링마다 새 함수지만 같은 쿼리를 가리킨다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [markEnded, reload, queryClient]);

  // 다른 기기나 브라우저에서 끝낸 일은 채널로 오지 않는다. 남은 일이 있는 동안만 돌아올 때와 내 계정에 들어갈 때 다시 읽는다
  const awaiting = active && snapshot !== null && awaitsElsewhere(snapshot.me);
  useEffect(() => {
    if (!awaiting) return undefined;
    const onVisible = () => {
      if (document.visibilityState === 'visible') void reload();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [awaiting, reload]);
  const lastPath = useRef(location.pathname);
  useEffect(() => {
    const moved = lastPath.current !== location.pathname;
    lastPath.current = location.pathname;
    if (moved && awaiting && location.pathname === ACCOUNT_PATH) void reload();
  }, [location.pathname, awaiting, reload]);

  // 최대 유지 시간: 10분 전에 알리고, 끝나면 로그아웃을 알린다
  const maxExpiresAt = status === 'authenticated' ? (snapshot?.clock.maxExpiresAt ?? null) : null;
  useEffect(() => {
    if (maxExpiresAt === null || ended !== null) return undefined;
    const left = maxExpiresAt - Date.now();
    const warn = setTimeout(
      () => {
        const minutes = Math.min(MAX_LIFETIME_WARNING_BEFORE, maxExpiresAt - Date.now()) / MINUTE;
        setMaxWarning(Math.max(1, Math.round(minutes)));
      },
      Math.max(0, left - MAX_LIFETIME_WARNING_BEFORE),
    );
    const end = setTimeout(
      () => {
        markEnded('max');
      },
      Math.max(0, left),
    );
    return () => {
      clearTimeout(warn);
      clearTimeout(end);
    };
  }, [maxExpiresAt, ended, markEnded]);

  const login = useCallback(async () => {
    const me = await authApi.login();
    loginState.current = null;
    resumeDrafts();
    setSnapshot({ me, clock: toSessionClock(me.session) });
    setEpoch((current) => current + 1);
    channel.current?.postMessage({ type: 'login' });
    return me;
  }, [authApi, setSnapshot]);

  const goLogin = useCallback(
    (state: LoginLocationState) => {
      clearAdminSessionStorage();
      finishReauth(false);
      setEnded(null);
      setMaxWarning(null);
      loginState.current = state;
      // 다른 사람이 이어서 로그인해도 앞사람의 데이터가 보이지 않게 캐시를 비운다
      queryClient.clear();
      setSnapshot(null);
      void navigate(LOGIN_PATH, { state });
    },
    [finishReauth, navigate, queryClient, setSnapshot],
  );

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } catch (error) {
      // 이미 끝난 세션이면 로그아웃된 것과 같다
      if (!isApiError(error, 'unauthorized')) throw error;
    }
    // 로그아웃은 작성 중인 본문도 지운다(공용 PC). 세션이 끝난 것과 다르다
    const id = queryClient.getQueryData<Snapshot | null>(AUTH_QUERY_KEY)?.me.id;
    if (id !== undefined) clearDraftsOf(String(id));
    channel.current?.postMessage({ type: 'logout' });
    goLogin({ loggedOut: true });
  }, [authApi, goLogin, queryClient]);

  const signedOut = useCallback(() => {
    flushDraftsForSessionEnd();
    channel.current?.postMessage({ type: 'logout' });
    goLogin({});
  }, [goLogin]);

  const refresh = useCallback(async () => {
    channel.current?.postMessage({ type: 'account' });
    await reload();
  }, [reload]);

  // 그 자리에서 다시 로그인: 화면과 입력 내용을 그대로 둔다
  const [relogin, setRelogin] = useState<{ pending: boolean; error: string | null }>({
    pending: false,
    error: null,
  });
  const previousId = snapshot?.me.id;
  const runRelogin = () => {
    if (relogin.pending) return;
    setRelogin({ pending: true, error: null });
    login().then(
      (me) => {
        setRelogin({ pending: false, error: null });
        setEnded(null);
        setMaxWarning(null);
        if (me.id !== previousId) {
          // 다른 계정으로 로그인했다. 앞사람의 화면을 이어 주지 않는다
          queryClient.clear();
          setSnapshot({ me, clock: toSessionClock(me.session) });
          void navigate('/');
          return;
        }
        announce(t('kasl.auth.relogin.done'));
        // 로그아웃된 동안 실패한 조회만 다시 받는다. 받아 둔 자료까지 다시 받으면 편집 화면의 입력은 전에 받은 내용 그대로인데 버전만
        // 최신이 되어, 그사이 다른 사람이 저장한 내용을 저장 충돌 없이 덮어쓴다
        void queryClient.invalidateQueries({
          predicate: (candidate) =>
            candidate.queryKey !== AUTH_QUERY_KEY && candidate.state.status === 'error',
        });
      },
      (error: unknown) => {
        setRelogin({ pending: false, error: describeAuthError(error, t) });
      },
    );
  };
  const toLoginScreen = () => {
    setRelogin({ pending: false, error: null });
    flushDraftsForSessionEnd();
    goLogin({ from: `${location.pathname}${location.search}` });
  };

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      me: snapshot?.me ?? null,
      clock: snapshot?.clock ?? null,
      authApi,
      client,
      login,
      logout,
      refresh,
      signedOut,
    }),
    [status, snapshot, authApi, client, login, logout, refresh, signedOut],
  );

  const reloginRef = useRef<HTMLButtonElement>(null);
  const endedBody = {
    idle: t('kasl.auth.ended.idle'),
    max: t('kasl.auth.ended.max'),
    server: t('kasl.auth.ended.server'),
    'other-tab': t('kasl.auth.ended.otherTab'),
  } satisfies Record<SessionEndReason, string>;
  const reloginStatus = (
    <>
      <p role="status">{relogin.pending ? t('kasl.reauth.pending') : ''}</p>
      {relogin.error !== null && (
        <p role="alert" className="text-danger flex items-start gap-1 font-medium">
          <ErrorIcon className="mt-0.5 size-5 shrink-0" />
          {relogin.error}
        </p>
      )}
    </>
  );
  const reloginButton = (
    <Button
      ref={reloginRef}
      variant="primary"
      aria-disabled={relogin.pending ? true : undefined}
      onClick={runRelogin}
    >
      {t('kasl.auth.relogin.action')}
    </Button>
  );

  return (
    <LoginStateContext.Provider value={readLoginState}>
      <AuthContext.Provider value={value}>
        {children}
        {status === 'authenticated' && snapshot !== null && (
          <SessionTimeoutWarning
            key={epoch}
            enabled={active}
            idleTimeout={snapshot.clock.idleTimeout}
            lastActivityAt={snapshot.clock.lastActivityAt}
            keepAlive={async () => {
              updateSession(await authApi.keepalive());
            }}
            onExpire={() => {
              markEnded('idle');
            }}
            onLogin={toLoginScreen}
          />
        )}
        <ReauthPrompt
          open={reauthOpen && active}
          {...(snapshot === null
            ? {}
            : {
                description: t('kasl.reauth.bodyMinutes', {
                  minutes: Math.max(1, Math.round(snapshot.me.session.reauthValiditySeconds / 60)),
                }),
              })}
          onReauth={async () => {
            updateSession(await authApi.reauth());
          }}
          onSuccess={() => {
            finishReauth(true);
          }}
          onCancel={() => {
            finishReauth(false);
          }}
        />
        <AdminDialog
          open={maxWarning !== null && active && !reauthOpen}
          role="alertdialog"
          closeOnEscape={false}
          onClose={() => {
            setMaxWarning(null);
          }}
          title={t('kasl.auth.maxWarning.title')}
          description={t('kasl.auth.maxWarning.body', { minutes: maxWarning ?? 1 })}
          initialFocus={reloginRef}
          footer={
            <>
              <Button
                onClick={() => {
                  setMaxWarning(null);
                }}
              >
                {t('kasl.auth.maxWarning.later')}
              </Button>
              {reloginButton}
            </>
          }
        >
          {reloginStatus}
        </AdminDialog>
        <AdminDialog
          open={status === 'authenticated' && ended !== null}
          role="alertdialog"
          hidesPage
          closeOnEscape={false}
          onClose={toLoginScreen}
          title={t('kasl.session.expiredTitle')}
          description={endedBody[ended ?? 'server']}
          initialFocus={reloginRef}
          footer={
            <>
              <Button onClick={toLoginScreen}>{t('kasl.session.login')}</Button>
              {reloginButton}
            </>
          }
        >
          {reloginStatus}
        </AdminDialog>
      </AuthContext.Provider>
    </LoginStateContext.Provider>
  );
}
