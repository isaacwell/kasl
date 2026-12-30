import { useKaslAdminT } from './messages/index.ts';
import {
  type KeyboardEvent,
  type PointerEvent,
  type ReactNode,
  type RefObject,
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { useLocation } from 'react-router';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { isComposingKey } from '../headless/a11y/keys.ts';
import { ADMIN_SESSION_STORAGE_PREFIX } from './auth/AuthProvider.tsx';
import { Button, IconButton } from './Button.tsx';
import { CloseIcon } from './icons.tsx';
import { useVerticalOverflow, useViewportFitHeight } from './overflow.ts';
import { ADMIN_NARROW_QUERY } from './layout-breakpoint.ts';

/*
 * 관리자 화면 오른쪽의 곁 패널. 선택 모듈이 한 개를 끼운다(지금은 AI 도우미).
 *
 * - 모달이 아니다: 넓은 화면에서는 본문과 나란히 있고 본문을 계속 쓸 수 있다. 랜드마크는 이름 있는 `<aside>`(complementary)다.
 * - 메뉴를 옮겨도 패널은 그대로다: 배치(`AdminLayout`)에 있고 본문(`<Outlet>`)만 바뀐다. 닫아도 내용은 그린 채 숨긴다(쓰던 글과 가는 중인 요청이 남는다).
 * - 열림 여부는 탭 저장소에 둔다(다시 읽어도 열려 있다). 로그아웃·세션 종료 때 코어가 지운다.
 * - 좁은 화면(넓은 배치 기준 폭 64rem 미만)에서는 화면 전체를 덮고, 그동안 나머지(머리글·메뉴·본문)는 `inert`다. 본문으로 가면(링크, 단축키) 닫힌다.
 */

/** 곁 패널 `<aside>`의 id. 머리글의 열기 버튼이 `aria-controls`로 가리킨다 */
export const ADMIN_SIDE_PANEL_ID = 'kasl-side-panel';

/** 패널과 본문 사이를 오가는 단축키 (`aria-keyshortcuts`의 표기) */
export const SIDE_PANEL_SHORTCUT = 'Alt+Shift+A';

const OPEN_STORAGE_KEY = `${ADMIN_SESSION_STORAGE_PREFIX}side-panel-open`;
/** 넓은 화면의 폭. 계정이 아니라 이 브라우저에 기억한다 */
const WIDTH_STORAGE_KEY = 'kasl-admin-side-panel-width';
export const SIDE_PANEL_MIN_WIDTH = 320;
export const SIDE_PANEL_MAX_WIDTH = 720;
const SIDE_PANEL_DEFAULT_WIDTH = 400;
const SIDE_PANEL_STEP = 32;
/** 관리자 화면의 넓은 배치 기준 폭(64rem) 아래 */
const NARROW_QUERY = ADMIN_NARROW_QUERY;

/** 초점을 옮겨 달라는 요청. `seq`가 바뀔 때마다 한 번 옮긴다 */
interface FocusRequest {
  target: 'panel' | 'toggle' | 'main';
  seq: number;
}

interface SidePanelContextValue {
  /** 패널이 끼워져 있는지(모듈이 쓸 수 있다고 알렸는지) */
  available: boolean;
  setAvailable: (available: boolean) => void;
  open: boolean;
  /** 열거나 닫는다. `focus`를 주면 그린 뒤에 그곳으로 초점을 옮긴다 */
  setOpen: (open: boolean, focus?: FocusRequest['target']) => void;
  /** 초점만 옮긴다(열린 채) */
  requestFocus: (target: FocusRequest['target']) => void;
  focusRequest: FocusRequest | null;
  narrow: boolean;
}

const SidePanelContext = createContext<SidePanelContextValue | null>(null);

function readOpen(): boolean {
  try {
    return sessionStorage.getItem(OPEN_STORAGE_KEY) === 'true';
  } catch {
    return false;
  }
}

function writeOpen(open: boolean): void {
  try {
    if (open) sessionStorage.setItem(OPEN_STORAGE_KEY, 'true');
    else sessionStorage.removeItem(OPEN_STORAGE_KEY);
  } catch {
    // 저장할 수 없으면 이 화면에서만 기억한다
  }
}

function clampWidth(width: number): number {
  return Math.round(Math.min(SIDE_PANEL_MAX_WIDTH, Math.max(SIDE_PANEL_MIN_WIDTH, width)));
}

function readWidth(): number {
  try {
    const raw = Number(localStorage.getItem(WIDTH_STORAGE_KEY));
    return Number.isFinite(raw) && raw > 0 ? clampWidth(raw) : SIDE_PANEL_DEFAULT_WIDTH;
  } catch {
    return SIDE_PANEL_DEFAULT_WIDTH;
  }
}

function writeWidth(width: number): void {
  try {
    localStorage.setItem(WIDTH_STORAGE_KEY, String(width));
  } catch {
    // 저장할 수 없으면 이 화면에서만 기억한다
  }
}

/** 좁은 화면인지. `matchMedia`가 없는 곳(jsdom)에서는 넓은 화면으로 본다 */
function useNarrow(): boolean {
  const [narrow, setNarrow] = useState(
    () => typeof window.matchMedia === 'function' && window.matchMedia(NARROW_QUERY).matches,
  );
  useEffect(() => {
    if (typeof window.matchMedia !== 'function') return undefined;
    const media = window.matchMedia(NARROW_QUERY);
    const update = () => {
      setNarrow(media.matches);
    };
    update();
    media.addEventListener('change', update);
    return () => {
      media.removeEventListener('change', update);
    };
  }, []);
  return narrow;
}

/** 관리자 배치(`AdminLayout`)가 감싼다 */
export function SidePanelProvider({ children }: { children: ReactNode }) {
  const [available, setAvailable] = useState(false);
  const [open, setOpenState] = useState(readOpen);
  const [focusRequest, setFocusRequest] = useState<FocusRequest | null>(null);
  const narrow = useNarrow();

  const requestFocus = useCallback((target: FocusRequest['target']) => {
    setFocusRequest((current) => ({ target, seq: (current?.seq ?? 0) + 1 }));
  }, []);
  const setOpen = useCallback(
    (next: boolean, focus?: FocusRequest['target']) => {
      setOpenState(next);
      if (focus !== undefined) requestFocus(focus);
    },
    [requestFocus],
  );

  useEffect(() => {
    writeOpen(open);
  }, [open]);

  const value = useMemo(
    () => ({ available, setAvailable, open, setOpen, requestFocus, focusRequest, narrow }),
    [available, open, setOpen, requestFocus, focusRequest, narrow],
  );
  return <SidePanelContext.Provider value={value}>{children}</SidePanelContext.Provider>;
}

function useSidePanelContext(): SidePanelContextValue {
  const context = useContext(SidePanelContext);
  if (context === null) throw new Error('SidePanelProvider(관리자 배치) 안에서만 쓸 수 있습니다');
  return context;
}

/** 좁은 화면(메뉴가 본문 위로 올라오는 배치)인지. 관리자 배치 밖이나 `matchMedia`가 없는 곳(jsdom)에서는 false */
export function useAdminNarrow(): boolean {
  return useContext(SidePanelContext)?.narrow ?? false;
}

/** 좁은 화면에서 패널이 화면을 덮고 있는지. 배치가 이때 나머지를 `inert`로 둔다. 배치 밖(로그인 화면 등)에서는 false */
export function useSidePanelCovers(): boolean {
  const context = useContext(SidePanelContext);
  return context !== null && context.available && context.open && context.narrow;
}

export interface SidePanelToggleProps {
  children: ReactNode;
}

/**
 * 머리글의 열기·닫기 버튼. 열면 초점이 패널 안(질문 칸 등)으로 가고, 닫으면 이 버튼에 남는다.
 * 패널이 끼워져 있을 때만 그린다.
 */
export function SidePanelToggle({ children }: SidePanelToggleProps) {
  const { available, open, setOpen } = useSidePanelContext();
  if (!available) return null;
  return (
    <Button
      size="sm"
      variant={open ? 'primary' : 'secondary'}
      aria-expanded={open}
      aria-controls={ADMIN_SIDE_PANEL_ID}
      aria-keyshortcuts={SIDE_PANEL_SHORTCUT}
      data-kasl-side-panel-toggle=""
      onClick={() => {
        if (open) setOpen(false);
        else setOpen(true, 'panel');
      }}
    >
      {children}
    </Button>
  );
}

export interface SidePanelProps {
  /** 패널의 이름(제목, 랜드마크 이름) */
  title: string;
  /** 제목 옆에 놓을 것(새 대화 버튼 등) */
  actions?: ReactNode;
  /** 열 때(버튼, 단축키) 초점을 받을 요소(질문 칸 등). 없거나 그려져 있지 않으면 패널 제목이 받는다 */
  initialFocus?: RefObject<HTMLElement | null>;
  /** 패널 맨 아래에 붙여 둘 것(질문 칸 등). 내용이 짧든 길든 아래에 있고, 스크롤은 그 위의 내용만 한다 */
  footer?: ReactNode;
  children: ReactNode;
}

function isShortcut(event: globalThis.KeyboardEvent): boolean {
  // 글자가 아니라 키 자리(code)로 본다: macOS에서 Option+Shift+A는 다른 글자를 낸다
  return (
    event.altKey && event.shiftKey && !event.ctrlKey && !event.metaKey && event.code === 'KeyA'
  );
}

/**
 * 곁 패널의 바깥 상자(제목·폭 조절·스크롤 영역·바닥). 모듈이 자기 부품(`AdminExtensions.sidePanel`) 안에서 쓸 수 있을 때만 그린다.
 *
 * 접근성 (WAI-ARIA APG의 Landmark·Window Splitter):
 * - 이름 있는 `<aside>`(complementary). 모달이 아니라 초점을 가두지 않는다. 제목은 `<h2>`다.
 * - 머리글 버튼(`aria-expanded`, `aria-controls`)으로 열면 초점이 패널 안의 첫 입력 자리로, 닫으면 그 버튼으로 간다.
 * - 단축키 Alt+Shift+A: 닫혀 있으면 열고, 본문에 있으면 패널로, 패널에 있으면 본문(들어오기 전 자리)으로 간다.
 *   좁은 화면에서 패널에 있으면 닫는다. 패널 안에서 Esc는 닫는다(대화상자가 떠 있으면 대화상자가 받는다).
 * - 넓은 화면에서는 본문과 패널 사이의 분리선(`role="separator"`)을 끌거나 화살표로 폭을 바꾼다.
 */
export function SidePanel({ title, actions, initialFocus, footer, children }: SidePanelProps) {
  const t = useKaslAdminT();
  const { setAvailable, open, setOpen, requestFocus, focusRequest, narrow } = useSidePanelContext();
  const panelRef = useRef<HTMLElement>(null);
  const titleRef = useRef<HTMLHeadingElement>(null);
  const bodyRef = useRef<HTMLDivElement>(null);
  const scrollable = useVerticalOverflow(bodyRef);
  const titleId = useId();
  /** 패널로 들어오기 전에 초점이 있던 곳. 단축키로 본문으로 돌아갈 때 쓴다 */
  const lastOutside = useRef<HTMLElement | null>(null);
  const [width, setWidth] = useState(readWidth);
  const height = useViewportFitHeight(panelRef, open && !narrow);
  const { pathname } = useLocation();

  useEffect(() => {
    setAvailable(true);
    return () => {
      setAvailable(false);
    };
  }, [setAvailable]);

  // 좁은 화면에서 본문을 바꾸면(답의 링크) 패널을 닫아 본문을 보인다. 넓은 화면에서는 그대로 둔다
  // (배치의 상태라 그리는 도중이 아니라 그린 뒤에 바꾼다)
  const lastPath = useRef(pathname);
  useEffect(() => {
    if (lastPath.current === pathname) return;
    lastPath.current = pathname;
    if (narrow && open) setOpen(false);
  }, [pathname, narrow, open, setOpen]);

  useLayoutEffect(() => {
    if (focusRequest === null) return;
    if (focusRequest.target === 'panel') {
      const target = initialFocus?.current ?? titleRef.current;
      if (target !== null) focusByCode(target);
      return;
    }
    if (focusRequest.target === 'toggle') {
      const toggle = document.querySelector<HTMLElement>('[data-kasl-side-panel-toggle]');
      if (toggle !== null) focusByCode(toggle);
      return;
    }
    const back = lastOutside.current;
    if (back?.isConnected === true && back.closest('[inert],[hidden]') === null) {
      focusByCode(back);
      return;
    }
    const main = document.querySelector<HTMLElement>('main');
    if (main !== null) focusByCode(main);
  }, [focusRequest, initialFocus]);

  useEffect(() => {
    const onKeyDown = (event: globalThis.KeyboardEvent) => {
      if (!isShortcut(event)) return;
      // 대화상자가 떠 있는 동안에는 오가지 않는다(대화상자 밖은 inert다)
      const active = document.activeElement;
      if ((active?.closest('dialog,[role="dialog"],[role="alertdialog"]') ?? null) !== null) return;
      event.preventDefault();
      const inside = panelRef.current?.contains(document.activeElement) === true;
      if (!open) setOpen(true, 'panel');
      else if (!inside) {
        if (document.activeElement instanceof HTMLElement)
          lastOutside.current = document.activeElement;
        requestFocus('panel');
      } else if (narrow) setOpen(false, 'toggle');
      else requestFocus('main');
    };
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open, narrow, setOpen, requestFocus]);

  // 패널 안의 Esc와, 패널로 들어오기 전 자리. 랜드마크(`aside`)에 React 처리기를 달지 않고 문서의 이벤트로 받는다
  useEffect(() => {
    const panel = panelRef.current;
    if (panel === null) return undefined;
    const onKeyDown = (event: globalThis.KeyboardEvent) => {
      if (event.key !== 'Escape' || event.defaultPrevented || isComposingKey(event)) return;
      // 패널 안의 대화상자(개인정보 확인 등)가 떠 있으면 Esc는 그 대화상자의 것이다
      if (
        event.target instanceof Element &&
        event.target.closest('dialog,[role="dialog"],[role="alertdialog"]') !== null
      ) {
        return;
      }
      event.preventDefault();
      setOpen(false, 'toggle');
    };
    const onFocusIn = (event: globalThis.FocusEvent) => {
      const from = event.relatedTarget;
      if (from instanceof HTMLElement && !panel.contains(from)) lastOutside.current = from;
    };
    panel.addEventListener('keydown', onKeyDown);
    panel.addEventListener('focusin', onFocusIn);
    return () => {
      panel.removeEventListener('keydown', onKeyDown);
      panel.removeEventListener('focusin', onFocusIn);
    };
  }, [setOpen]);

  const resize = (next: number) => {
    const clamped = clampWidth(next);
    setWidth(clamped);
    writeWidth(clamped);
  };

  const onSeparatorKey = (event: KeyboardEvent) => {
    // 패널은 오른쪽에 있다: 분리선을 왼쪽으로 옮기면 패널이 넓어진다
    const moves: Record<string, number> = {
      ArrowLeft: width + SIDE_PANEL_STEP,
      ArrowRight: width - SIDE_PANEL_STEP,
      Home: SIDE_PANEL_MIN_WIDTH,
      End: SIDE_PANEL_MAX_WIDTH,
    };
    const next = moves[event.key];
    if (next === undefined) return;
    event.preventDefault();
    resize(next);
  };

  const onPointerDown = (event: PointerEvent<HTMLDivElement>) => {
    if (event.button !== 0) return;
    event.preventDefault();
    event.currentTarget.setPointerCapture(event.pointerId);
  };
  const onPointerMove = (event: PointerEvent<HTMLDivElement>) => {
    if (!event.currentTarget.hasPointerCapture(event.pointerId)) return;
    const right = panelRef.current?.getBoundingClientRect().right ?? window.innerWidth;
    resize(right - event.clientX);
  };

  return (
    <aside
      ref={panelRef}
      id={ADMIN_SIDE_PANEL_ID}
      aria-labelledby={titleId}
      hidden={!open}
      // 넓은 화면의 폭은 관리자가 정한 값이고, 높이는 창 안에 들어오게 맞춘다(좁은 화면에서는 화면 전체)
      style={narrow ? undefined : height === null ? { width } : { width, height }}
      // 넓은 화면에서는 본문 옆의 큰 상자, 좁은 화면에서는 화면 전체를 덮는다
      className="bg-surface text-text admin-wide:border-line admin-wide:rounded-panel admin-wide:shadow-card admin-wide:admin-panel-h max-admin-wide:fixed max-admin-wide:inset-0 max-admin-wide:z-30 admin-wide:sticky admin-wide:admin-panel-top admin-wide:max-w-1/2 admin-wide:shrink-0 admin-wide:overflow-hidden admin-wide:border flex"
      data-kasl-side-panel=""
    >
      {/* 폭 조절(APG Window Splitter). 랜드마크 안, 패널의 시작 쪽 가장자리에 둔다. 좁은 화면에서는 없다 */}
      {/* 초점을 받는 separator는 위젯이다 (APG Window Splitter) */}
      {!narrow && (
        // eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions
        <div
          role="separator"
          // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
          tabIndex={0}
          aria-orientation="vertical"
          aria-controls={ADMIN_SIDE_PANEL_ID}
          aria-label={t('kasl.admin.sidePanel.resize', { title })}
          aria-valuenow={width}
          aria-valuemin={SIDE_PANEL_MIN_WIDTH}
          aria-valuemax={SIDE_PANEL_MAX_WIDTH}
          aria-valuetext={t('kasl.admin.sidePanel.width', { width })}
          // 누르는 폭 24px(2.5.8)은 패널의 시작 쪽 안 여백(24px) 위에 겹쳐 둔다. 평소에는 선을 그리지 않고(둥근 판의 한 변에 굵은 줄을 두지 않는다)
          // 판의 테두리가 가장자리를 알린다. 가리키거나 초점을 받으면 가운데 선과 크기 조절 커서를 보인다
          className="hover:before:bg-primary focus-visible:before:bg-primary admin-wide:flex absolute inset-y-0 start-0 z-10 hidden w-6 cursor-col-resize touch-none justify-center before:w-0.5 focus-visible:-outline-offset-2"
          onKeyDown={onSeparatorKey}
          onPointerDown={onPointerDown}
          onPointerMove={onPointerMove}
          data-kasl-side-panel-resizer=""
        />
      )}
      {/* 머리(제목·버튼)와 바닥(질문 칸 등)은 제자리에 있고 그 사이의 내용만 스크롤한다 */}
      <div className="flex min-h-0 min-w-0 flex-1 flex-col">
        <div className="flex flex-wrap items-center gap-2 px-4 pt-4 pb-3 md:px-6 md:pt-6">
          <h2 ref={titleRef} id={titleId} tabIndex={-1} className="me-auto text-lg font-bold">
            {title}
          </h2>
          {actions}
          <IconButton
            size="sm"
            label={t('kasl.admin.sidePanel.close', { title })}
            onClick={() => {
              setOpen(false, 'toggle');
            }}
          >
            <CloseIcon />
          </IconButton>
        </div>
        {/* 넘칠 때만 키보드로 스크롤할 수 있게 초점을 받는다(내용이 글뿐이어도 읽을 수 있게, WCAG 2.1.1) */}
        <div
          ref={bodyRef}
          className="min-h-0 flex-1 overflow-y-auto px-4 pb-4 md:px-6"
          {...(scrollable
            ? {
                role: 'region',
                tabIndex: 0,
                'aria-label': t('kasl.admin.sidePanel.body', { title }),
              }
            : {})}
          data-kasl-side-panel-body=""
        >
          <div className="flex flex-col gap-4">
            <p className="text-text-muted text-sm">
              {t(narrow ? 'kasl.admin.sidePanel.keys.narrow' : 'kasl.admin.sidePanel.keys', {
                keys: SIDE_PANEL_SHORTCUT,
              })}
            </p>
            {children}
          </div>
        </div>
        {footer !== undefined && (
          // 바닥은 내용의 길이와 관계없이 패널 맨 아래에 붙는다. 화면이 아주 낮으면(확대) 바닥도 스스로 스크롤한다
          <div
            className="border-line max-h-3/5 shrink-0 overflow-y-auto border-t px-4 pt-3 pb-4 md:px-6 md:pb-6"
            data-kasl-side-panel-footer=""
          >
            {footer}
          </div>
        )}
      </div>
    </aside>
  );
}
