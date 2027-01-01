import {
  type ReactNode,
  type Ref,
  type SyntheticEvent,
  useEffect,
  useId,
  useRef,
  useState,
} from 'react';
import { focusByCode, revealInDialog, useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { Pagination } from '../headless/Pagination.tsx';
import { formatNumber } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { Button } from './Button.tsx';
import { GuardedDialog, useCloseGuard } from './CloseGuard.tsx';
import { FieldError, RequiredMark, TextField, checkClass, helpClass, labelClass } from './form.tsx';
import { PAGINATION_ARROWS, PAGINATION_CLASS_NAMES } from './pagination.tsx';
import { type TableColumn, Table } from './Table.tsx';

/** 검색 결과의 한 페이지. 서버의 `PageResponse`를 그대로 줄 수 있다 */
export interface SearchPickerPage<Item> {
  items: readonly Item[];
  /** 지금 페이지 (1부터) */
  page: number;
  totalPages: number;
  totalItems: number;
}

export interface SearchPickerProps<Item> {
  /** 칸의 이름 (예: "참여 동호회") */
  label: string;
  /** 여는 버튼과 대화상자의 제목 (예: "동호회 찾기") */
  openLabel: string;
  /** 선택한 것. 화면이 이름을 보이므로 id가 아니라 항목을 둔다. 저장할 때 `getId`의 값을 보낸다 */
  value: readonly Item[];
  onChange: (items: Item[]) => void;
  /** 선택할 수 있는 수. 기본 1(라디오). 2 이상이면 체크박스다 */
  max?: number;
  getId: (item: Item) => string | number;
  /** 항목의 이름. 결과 표의 첫 열(행 제목)이고 선택하는 라디오·체크박스의 이름이다. 같은 이름이 있으면 구별되는 값을 함께 넣는다 */
  getName: (item: Item) => string;
  /** 결과 표에서 이름 열의 제목 (예: "동호회 이름") */
  nameHeader: string;
  /** 이름 뒤에 보일 열. 이름이 비슷한 것을 구별할 값(지역, 날짜 등)을 준다. 이름은 다시 넣지 않는다 */
  columns?: readonly TableColumn<Item>[];
  /** 폼의 선택 목록에서 이름 뒤에 보일 보조 글 (예: 지역) */
  describe?: (item: Item) => ReactNode;
  /**
   * 검색. [검색]을 누르거나 페이지를 옮길 때 부른다. 앞의 검색이 끝나기 전에 다시 부르면 `signal`이 끊긴다. 던지면 검색하지 못했다고 알린다.
   * 검색어의 길이와 결과의 범위는 서버가 다시 확인한다
   */
  search: (
    query: string,
    options: { page: number; signal: AbortSignal },
  ) => Promise<SearchPickerPage<Item>>;
  /** 검색어의 최소 글자 수. 기본 1. 0이면 열 때 첫 페이지를 바로 보인다(누구나 볼 수 있는 짧은 목록) */
  minLength?: number;
  /** 검색어 입력란의 도움말 (예: "동호회 이름이나 지역으로 검색할 수 있습니다.") */
  queryHelp?: ReactNode;
  required?: boolean;
  help?: ReactNode;
  error?: string | undefined;
  /** 오류가 났을 때 초점을 옮길 자리(`useForm`의 `inputRef`): 여는 버튼 */
  inputRef?: Ref<HTMLButtonElement> | undefined;
}

/**
 * 찾아서 선택하는 칸: 폼에는 선택한 것의 목록과 여는 버튼만 두고, 찾기는 대화상자의 표에서 한다. 후보가 많아 `Combobox`에 모두 담을 수
 * 없거나 이름만으로 구별되지 않을 때 쓴다. 관리자 화면에서 글·사람을 찾는 칸(`TargetPicker`, `DataSubjectPicker`)은 따로 있다.
 *
 * - 선택은 라디오(하나)나 체크박스(여럿)이고 이름은 항목의 이름이다. 대화상자에서 선택한 것은 [선택]을 눌러야 폼에 들어간다.
 * - 입력하는 동안 저절로 찾지 않는다: [검색]이나 Enter로만 찾고, 찾은 건수와 실패를 글자와 알림 영역으로 알린다.
 * - 대화상자를 닫으면 초점이 여는 버튼으로 돌아간다. 선택한 것을 제거하면 다음(없으면 앞) 것의 [제거]나 여는 버튼으로 간다.
 *
 * 사람 확인(국내 화면 낭독기): 라디오·체크박스로 옮길 때 항목의 이름과 선택 상태가 읽히는지, 검색한 뒤 건수가 읽히는지.
 */
export function SearchPicker<Item>(props: SearchPickerProps<Item>) {
  const { label, openLabel, value, onChange, getId, getName, describe, help, error, inputRef } =
    props;
  const t = useKaslT();
  const locale = useLocale();
  const baseId = useId();
  const labelId = `${baseId}-label`;
  const helpId = `${baseId}-help`;
  const errorId = `${baseId}-error`;
  const [open, setOpen] = useState(false);
  const groupRef = useRef<HTMLDivElement>(null);
  const listRef = useRef<HTMLUListElement>(null);
  const buttonRef = useRef<HTMLButtonElement | null>(null);
  const focusAfterRender = useFocusAfterRender();
  const hasError = error !== undefined && error !== '';

  /** 값을 바꾸고 바깥 폼에 입력한 것으로 알린다: 대화상자에서 고른 것은 입력 이벤트를 내지 않아 나가기 확인이 모른다 */
  const change = (next: Item[]) => {
    onChange(next);
    groupRef.current?.dispatchEvent(new Event('input', { bubbles: true }));
  };

  const remove = (index: number) => {
    const removed = value[index];
    if (removed === undefined) return;
    change(value.filter((_, at) => at !== index));
    announce(t('kasl.searchPicker.removed', { name: getName(removed) }));
    focusAfterRender(() => {
      const buttons = listRef.current?.querySelectorAll('button') ?? [];
      return buttons[Math.min(index, buttons.length - 1)] ?? buttonRef.current;
    });
  };

  const apply = (next: Item[]) => {
    setOpen(false);
    const ids = value.map(getId);
    if (next.length === ids.length && next.every((item) => ids.includes(getId(item)))) return;
    change(next);
    const only = next.length === 1 ? next[0] : undefined;
    announce(
      only === undefined
        ? t('kasl.searchPicker.applied.count', { count: formatNumber(next.length, locale) })
        : t('kasl.searchPicker.applied', { name: getName(only) }),
    );
  };

  return (
    <div
      ref={groupRef}
      role="group"
      aria-labelledby={labelId}
      aria-describedby={help === undefined ? undefined : helpId}
      className="flex flex-col items-start gap-3"
      data-kasl-search-picker=""
    >
      <div className="flex flex-col gap-1">
        <div id={labelId} className={labelClass}>
          {label}
          {props.required === true && <RequiredMark />}
        </div>
        {help !== undefined && (
          <p id={helpId} className={helpClass}>
            {help}
          </p>
        )}
      </div>
      {value.length > 0 && (
        <ul
          ref={listRef}
          aria-label={t('kasl.searchPicker.picked', { label })}
          className="border-line rounded-card flex w-full flex-col gap-2 border p-3"
        >
          {value.map((item, index) => {
            const name = getName(item);
            const more = describe?.(item);
            return (
              <li
                key={getId(item)}
                className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1"
              >
                <span className="min-w-0 wrap-anywhere">
                  <span className="font-medium">{name}</span>
                  {more !== undefined && more !== null && more !== '' && (
                    <span className={helpClass}> · {more}</span>
                  )}
                </span>
                <Button
                  size="sm"
                  aria-label={t('kasl.searchPicker.remove.named', { name })}
                  onClick={() => {
                    remove(index);
                  }}
                >
                  {t('kasl.searchPicker.remove')}
                </Button>
              </li>
            );
          })}
        </ul>
      )}
      <Button
        ref={(node) => {
          buttonRef.current = node;
          if (typeof inputRef === 'function') inputRef(node);
          else if (inputRef !== undefined && inputRef !== null)
            Object.assign(inputRef, { current: node });
        }}
        aria-haspopup="dialog"
        aria-describedby={hasError ? `${labelId} ${errorId}` : labelId}
        data-field-error={hasError ? '' : undefined}
        onClick={() => {
          setOpen(true);
        }}
      >
        {openLabel}
      </Button>
      {hasError && <FieldError id={errorId}>{error}</FieldError>}
      {open && (
        <SearchDialog
          {...props}
          onApply={apply}
          onClose={() => {
            setOpen(false);
          }}
        />
      )}
    </div>
  );
}

/** 대화상자 안의 입력·제출이 React 트리를 따라 바깥 폼으로 올라가지 않게 한다: 폼이 제출되거나 고친 것으로 표시된다 */
function keepInside(event: SyntheticEvent) {
  event.stopPropagation();
}

/** 찾기 대화상자. 열려 있는 동안만 그린다(열 때마다 새로 시작한다) */
function SearchDialog<Item>({
  value,
  max = 1,
  getId,
  getName,
  nameHeader,
  columns = [],
  search,
  minLength = 1,
  queryHelp,
  openLabel,
  onApply,
  onClose,
}: SearchPickerProps<Item> & { onApply: (next: Item[]) => void; onClose: () => void }) {
  const t = useKaslT();
  const locale = useLocale();
  const single = max === 1;
  const inputName = useId();
  const guard = useCloseGuard(false, onClose);
  const [draft, setDraft] = useState<readonly Item[]>(value);
  const [query, setQuery] = useState('');
  const [queryError, setQueryError] = useState<string | undefined>(undefined);
  /** 마지막으로 찾은 것과 그 검색어. 페이지는 입력란의 글이 아니라 이 검색어로 옮긴다 */
  const [found, setFound] = useState<{ query: string; data: SearchPickerPage<Item> } | null>(null);
  const [searching, setSearching] = useState(minLength === 0);
  const [failed, setFailed] = useState(false);
  const [problem, setProblem] = useState<{ id: number; text: string } | null>(null);
  const running = useRef<AbortController | null>(null);
  const queryRef = useRef<HTMLInputElement>(null);
  const statusRef = useRef<HTMLParagraphElement>(null);
  /** [검색]을 눌러 결과를 기다리는 중인지. 페이지를 옮길 때와 가른다 */
  const awaiting = useRef(false);

  const load = (words: string, page: number) => {
    running.current?.abort();
    const controller = new AbortController();
    running.current = controller;
    Promise.resolve()
      .then(() => search(words, { page, signal: controller.signal }))
      .then(
        (data) => {
          if (controller.signal.aborted) return;
          setFound({ query: words, data });
          setSearching(false);
        },
        () => {
          if (controller.signal.aborted) return;
          setFailed(true);
          setSearching(false);
        },
      );
  };

  const first = useRef(minLength === 0 ? load : null);
  useEffect(() => {
    first.current?.('', 1);
    return () => {
      running.current?.abort();
    };
  }, []);

  // 낮은 창에서는 결과가 버튼 줄 아래에 나와 찾았는지 알 수 없다: 건수를 보이게 하되 초점이 있는 칸은 그대로 보인다
  useEffect(() => {
    if (!awaiting.current || searching) return;
    awaiting.current = false;
    const line = statusRef.current;
    const panel = line?.closest<HTMLElement>('[role="dialog"]') ?? null;
    if (line === null || panel === null) return;
    revealInDialog(line, panel);
    if (document.activeElement !== null) revealInDialog(document.activeElement, panel);
  }, [searching]);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    event.stopPropagation();
    const words = query.trim();
    if (words.length < minLength) {
      setQueryError(t('kasl.searchPicker.queryShort', { min: minLength }));
      if (queryRef.current !== null) focusByCode(queryRef.current);
      return;
    }
    setProblem(null);
    setFound(null);
    setFailed(false);
    setSearching(true);
    awaiting.current = true;
    load(words, 1);
  };

  const warn = (text: string) => {
    setProblem((current) => ({ id: (current?.id ?? 0) + 1, text }));
  };

  const isChosen = (item: Item) => draft.some((each) => getId(each) === getId(item));
  const toggle = (item: Item) => {
    if (single) {
      setProblem(null);
      setDraft([item]);
      return;
    }
    const chosen = isChosen(item);
    if (!chosen && draft.length >= max) {
      warn(t('kasl.searchPicker.limit', { max: formatNumber(max, locale) }));
      return;
    }
    setProblem(null);
    setDraft(chosen ? draft.filter((each) => getId(each) !== getId(item)) : [...draft, item]);
    // 하나만 고르는 찾기는 다시 고르면 된다. 여럿을 고른 것은 닫으면 모두 다시 찾아야 하므로 닫기 전에 묻는다
    guard.edited();
  };

  const statusText = () => {
    if (searching) return t('kasl.searchPicker.status.searching');
    if (failed || queryError !== undefined) return '';
    if (found === null) return t('kasl.searchPicker.status.idle');
    return found.data.totalItems === 0
      ? t('kasl.searchPicker.status.empty')
      : t('kasl.searchPicker.status.count', {
          count: formatNumber(found.data.totalItems, locale),
        });
  };

  return (
    <GuardedDialog
      open
      onClose={guard.close}
      guard={guard}
      texts={{
        body: t('kasl.searchPicker.close.body'),
        keep: t('kasl.searchPicker.close.keep'),
        discard: t('kasl.searchPicker.close.discard'),
      }}
      size="wide"
      title={openLabel}
      description={
        single
          ? t('kasl.searchPicker.guide.single')
          : t('kasl.searchPicker.guide', { max: formatNumber(max, locale) })
      }
      initialFocus={queryRef}
      // 200% 확대하면 결과가 길게 쌓인다: 낮은 창에서도 [선택]이 늘 보이게 붙인다
      pinFooter="low"
      footer={
        <>
          <div className="flex w-full flex-col gap-1">
            {problem !== null && (
              <FieldError key={problem.id} role="alert">
                {problem.text}
              </FieldError>
            )}
            {!single && (
              <p>
                {t('kasl.searchPicker.count', {
                  count: formatNumber(draft.length, locale),
                  max: formatNumber(max, locale),
                })}
              </p>
            )}
          </div>
          <Button onClick={guard.close}>{t('kasl.searchPicker.cancel')}</Button>
          <Button
            variant="primary"
            onClick={() => {
              if (draft.length === 0 && value.length === 0) {
                warn(t('kasl.searchPicker.choose'));
                return;
              }
              onApply([...draft]);
            }}
          >
            {t('kasl.searchPicker.confirm')}
          </Button>
        </>
      }
    >
      <div
        className="flex flex-col gap-4"
        onInput={keepInside}
        onChange={keepInside}
        onSubmit={keepInside}
      >
        <form
          role="search"
          noValidate
          className="flex flex-col items-start gap-3"
          onSubmit={submit}
        >
          <TextField
            label={t('kasl.searchPicker.query')}
            {...(queryHelp === undefined ? {} : { help: queryHelp })}
            required={minLength > 0}
            type="search"
            width="lg"
            autoComplete="off"
            maxLength={100}
            characterCount={false}
            value={query}
            error={queryError}
            inputRef={queryRef}
            onChange={(next) => {
              setQuery(next);
              setQueryError(undefined);
            }}
          />
          <Button type="submit">{t('kasl.searchPicker.search')}</Button>
        </form>
        <p ref={statusRef} role="status">
          {statusText()}
        </p>
        {failed && <FieldError role="alert">{t('kasl.searchPicker.failed')}</FieldError>}
        {found !== null && found.data.items.length > 0 && (
          <Table
            caption={t('kasl.searchPicker.results')}
            rows={found.data.items}
            getRowKey={getId}
            columns={[
              {
                key: 'kasl-name',
                header: nameHeader,
                rowHeader: true,
                cell: (item) => (
                  <label className="flex min-h-6 cursor-pointer items-center gap-2">
                    <input
                      type={single ? 'radio' : 'checkbox'}
                      name={inputName}
                      checked={isChosen(item)}
                      className={checkClass}
                      onChange={() => {
                        toggle(item);
                      }}
                    />
                    <span className="min-w-0">{getName(item)}</span>
                  </label>
                ),
              },
              ...columns,
            ]}
          />
        )}
        {found !== null && (
          <Pagination
            page={found.data.page}
            pageCount={found.data.totalPages}
            onPageChange={(page) => {
              setFailed(false);
              setSearching(true);
              load(found.query, page);
            }}
            classNames={PAGINATION_CLASS_NAMES}
            previous={PAGINATION_ARROWS.previous}
            next={PAGINATION_ARROWS.next}
          />
        )}
      </div>
    </GuardedDialog>
  );
}
