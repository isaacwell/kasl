import {
  type ReactNode,
  type Ref,
  type SyntheticEvent,
  useEffect,
  useId,
  useRef,
  useState,
} from 'react';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import type { PageResponse } from '../api/types.ts';
import { focusByCode, revealInDialog, useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { VisuallyHidden } from '../headless/a11y/VisuallyHidden.tsx';
import { formatDate, formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import {
  type LegalBasisInfo,
  FieldError,
  RequiredMark,
  helpClass,
  labelClass,
  useLegalBasis,
  useMoreHelp,
} from '../ui/form.tsx';
import { AdminDialog, useCloseGuard } from './AdminDialog.tsx';
import { SelectField, TextField } from './AdminForm.tsx';
import { Button, TextLink } from './Button.tsx';
import { type DataTableColumn, DataTable } from './DataTable.tsx';
import { describeManageError } from './manage/actions.ts';
import { useKaslAdminT } from './messages/index.ts';
import { DEFAULT_PAGE_SIZE, paginationOf, usePagingState } from './paging.ts';

/*
 * 찾아서 고르는 칸의 공통 부품. 글·기록을 고르는 `TargetPicker`와 사람을 고르는 `DataSubjectPicker`가 함께 쓴다.
 * 화면은 이 파일을 바로 쓰지 않고 그 둘 가운데 하나를 쓴다.
 */

/** 찾은 것 하나. 표의 한 행이 된다. 종류가 주지 못하는 값은 null이고, 모든 행에서 비어 있는 열은 그리지 않는다 */
export interface PickerItem {
  /** 고른 값. 화면이 쥐는 값과 같다(`12`, `member:42`) */
  id: string;
  /** 행의 이름. 번호가 있으면 함께 적는다("제목 (12번)") */
  name: string;
  author: string | null;
  /** 한국 날짜 `YYYY-MM-DD` */
  date: string | null;
  status: string | null;
  detail: string | null;
  /** 새 창으로 열어 볼 공개 화면의 주소 */
  href: string | null;
}

/** 찾을 수 있는 종류 하나 */
export interface PickerKind {
  type: string;
  label: string;
  /** 이름 열의 제목("제목 또는 이름", "내용") */
  nameHeader: string;
  dateHeader: string;
  /** 그 밖의 값 열의 제목("이메일", "내용"). 없으면 "부가 정보" */
  detailHeader?: string;
  /** 검색 결과가 없을 때의 안내 */
  empty: string;
}

export interface PickerTexts {
  /** 여는 버튼과 대화상자의 제목("게시물 찾기") */
  open: string;
  queryHelp: string;
  queryMoreHelp: string;
  /** 검색어가 짧을 때의 오류 */
  queryShort: string;
  /** 폼의 고른 목록과 대화상자의 고른 것 표의 제목 */
  picked: string;
  /** 여럿을 고르는 자리의 고른 목록 제목("선택한 사람 3명") */
  pickedCount: (count: string) => string;
  /** 고른 것의 원천이 없을 때 이름 뒤에 붙이는 글("찾을 수 없음", "파기됨") */
  missing: string;
}

/** 폼에 접지 않고 보이는 고른 것의 수. 더 많으면 버튼으로 펼친다 */
const SHOWN = 20;

export interface SearchPickerProps {
  label: string;
  /** 늘 보이는 도움말 */
  help?: ReactNode;
  /** (?)로 펼치는 보조 도움말 */
  moreHelp?: ReactNode;
  basis?: LegalBasisInfo | undefined;
  required?: boolean | undefined;
  error?: string | undefined;
  value: readonly string[];
  onChange: (ids: string[]) => void;
  max: number;
  /** 이렇게 고르면 넘는 한도의 안내. 넘지 않으면 null */
  limitMessage: (next: readonly string[]) => string | null;
  kinds: readonly PickerKind[];
  /** 종류를 아직 받지 못했다. 여는 버튼을 잠시 막는다 */
  pending?: boolean;
  /** 검색어의 최소 글자 수 */
  minLength: number;
  texts: PickerTexts;
  search: (
    type: string,
    query: string,
    page: number,
    size: number,
    signal: AbortSignal,
  ) => Promise<PageResponse<PickerItem>>;
  /** 고른 것의 이름과 부가 정보. 아직 모르면 이름 자리에 쓸 글만 준다 */
  itemOf: (id: string) => PickerItem;
  /** 원천이 없어진 것인지 */
  isMissing: (id: string) => boolean;
  /** 오류가 났을 때 초점을 옮길 자리: 여는 버튼 */
  inputRef?: Ref<HTMLButtonElement> | undefined;
}

const dateText = (date: string, locale: string) => formatDate(`${date}T00:00:00+09:00`, locale);

/** 부가 정보를 한 줄로: 작성자 · 날짜 · 상태 · 그 밖 */
function detailLine(item: PickerItem, locale: string): string {
  return [
    item.author,
    item.date === null ? null : dateText(item.date, locale),
    item.status,
    item.detail,
  ]
    .filter((part) => part !== null && part !== '')
    .join(' · ');
}

/**
 * 폼에는 고른 것의 목록과 찾기 버튼만 두고, 찾기는 대화상자의 표에서 한다. 결과가 많아도 폼이 길어지지 않고, 제목·작성자·날짜·상태를
 * 열로 비교해 고른다.
 *
 * - 필수 오류는 여는 버튼 아래에 보이고 그 버튼의 설명이 된다. 초점도 그 버튼이 받는다.
 * - 대화상자에서 고른 것은 [선택]을 눌러야 폼에 들어간다. [취소]와 Esc는 폼의 값을 바꾸지 않는다.
 */
export function SearchPicker(props: SearchPickerProps) {
  const { label, help, moreHelp, basis, required, error, value, onChange, texts, itemOf } = props;
  const t = useKaslAdminT();
  const locale = useLocale();
  const baseId = useId();
  const labelId = `${baseId}-label`;
  const helpId = `${baseId}-help`;
  const errorId = `${baseId}-error`;
  const pickedId = `${baseId}-picked`;
  const listId = `${baseId}-list`;
  const more = useMoreHelp(label, moreHelp);
  const [open, setOpen] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const groupRef = useRef<HTMLDivElement>(null);
  const pickedRef = useRef<HTMLUListElement>(null);
  const buttonRef = useRef<HTMLButtonElement | null>(null);
  const focusAfterRender = useFocusAfterRender();
  const single = props.max === 1;
  const hasError = error !== undefined && error !== '';
  const disabled = props.pending === true;

  /** 값을 바꾸고, 폼에 입력한 것으로 알린다: 고른 것은 입력 이벤트를 내지 않아 나가기 확인이 모른다 */
  const change = (next: string[]) => {
    onChange(next);
    groupRef.current?.dispatchEvent(new Event('input', { bubbles: true }));
  };

  const remove = (id: string) => {
    const index = value.indexOf(id);
    const next = value.filter((each) => each !== id);
    const { name } = itemOf(id);
    change(next);
    announce(t('kasl.picker.removed', { name }));
    // 초점은 다음(없으면 앞) 것의 [제거] 버튼으로, 남은 것이 없으면 찾기 버튼으로 간다
    const target = next[index] ?? next[index - 1];
    focusAfterRender(
      () =>
        [...(pickedRef.current?.querySelectorAll('li') ?? [])]
          .find((item) => item.dataset['kaslPicked'] === target)
          ?.querySelector('button') ?? buttonRef.current,
    );
  };

  const apply = (next: string[]) => {
    setOpen(false);
    if (next.length === value.length && next.every((id, index) => id === value[index])) return;
    change(next);
    const only = next.length === 1 ? next[0] : undefined;
    announce(
      only === undefined
        ? t('kasl.picker.applied.count', { count: formatNumber(next.length, locale) })
        : t('kasl.picker.applied', { name: itemOf(only).name }),
    );
  };

  const setButtonRef = (node: HTMLButtonElement | null) => {
    buttonRef.current = node;
    const { inputRef } = props;
    if (typeof inputRef === 'function') inputRef(node);
    else if (inputRef !== undefined && inputRef !== null)
      Object.assign(inputRef, { current: node });
  };

  const shown = expanded ? value : value.slice(0, SHOWN);
  return (
    <div
      ref={groupRef}
      role="group"
      aria-labelledby={labelId}
      aria-describedby={help === undefined ? undefined : helpId}
      className="flex flex-col items-start gap-3"
      data-kasl-picker=""
    >
      <div className="flex min-h-6 flex-wrap items-center gap-x-1">
        <div id={labelId} className={labelClass}>
          {label}
          {required === true && <RequiredMark />}
        </div>
        {more.button}
      </div>
      {more.panel}
      {help !== undefined && (
        <div>
          <p id={helpId} className={`${helpClass} inline`}>
            {help}
          </p>
          {basis !== undefined && <Basis subject={label} basis={basis} />}
        </div>
      )}
      {value.length > 0 && (
        <div className="border-line rounded-card flex w-full flex-col gap-2 border p-3">
          <div id={pickedId} className={labelClass}>
            {single ? texts.picked : texts.pickedCount(formatNumber(value.length, locale))}
          </div>
          <ul
            ref={pickedRef}
            id={listId}
            aria-labelledby={pickedId}
            className="flex flex-col gap-2"
          >
            {shown.map((id) => {
              const item = itemOf(id);
              const line = props.isMissing(id) ? texts.missing : detailLine(item, locale);
              return (
                <li
                  key={id}
                  className="flex flex-wrap items-center justify-between gap-x-3 gap-y-1"
                  data-kasl-picked={id}
                >
                  <span className="min-w-0 wrap-anywhere">
                    <span className="font-medium">{item.name}</span>
                    {line !== '' && <span className={helpClass}>{` · ${line}`}</span>}
                  </span>
                  <Button
                    size="sm"
                    aria-label={t('kasl.picker.remove.named', { name: item.name })}
                    onClick={() => {
                      remove(id);
                    }}
                  >
                    {t('kasl.picker.remove')}
                  </Button>
                </li>
              );
            })}
          </ul>
          {value.length > SHOWN && (
            <div>
              <Button
                size="sm"
                aria-expanded={expanded}
                aria-controls={listId}
                onClick={() => {
                  setExpanded(!expanded);
                }}
              >
                {expanded
                  ? t('kasl.picker.collapse', { count: SHOWN })
                  : t('kasl.picker.expand', {
                      count: formatNumber(value.length - SHOWN, locale),
                    })}
              </Button>
            </div>
          )}
        </div>
      )}
      <Button
        ref={setButtonRef}
        aria-haspopup="dialog"
        aria-describedby={hasError ? `${labelId} ${errorId}` : labelId}
        aria-disabled={disabled ? true : undefined}
        data-field-error={hasError ? '' : undefined}
        onClick={() => {
          if (!disabled) setOpen(true);
        }}
      >
        {texts.open}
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

function Basis({ subject, basis }: { subject: string; basis: LegalBasisInfo }) {
  const legal = useLegalBasis({ subject, basis });
  return (
    <>
      {legal.button}
      {legal.panel}
    </>
  );
}

/** 대화상자 안의 입력·제출이 React 트리를 따라 바깥 폼으로 올라가지 않게 한다: 폼이 제출되거나 고친 것으로 표시된다 */
function keepInside(event: SyntheticEvent) {
  event.stopPropagation();
}

interface Found {
  type: string;
  query: string;
  data: PageResponse<PickerItem>;
}

/**
 * 찾기 대화상자. 열려 있는 동안만 그린다(열 때마다 새로 시작한다).
 *
 * 처음 열면 목록을 미리 보이지 않는다: 여는 것만으로 찾지 않는 사람의 글과 정보가 보이고 그만큼 열람 기록이 쌓인다. 이미 고른 것이
 * 있으면 그것을 고른 채로 보인다. 같은 이유로 입력하는 동안 저절로 찾지 않고 [검색]이나 Enter로만 찾는다.
 */
function SearchDialog({
  value,
  max,
  limitMessage,
  kinds,
  minLength,
  texts,
  search,
  itemOf,
  onApply,
  onClose,
}: SearchPickerProps & { onApply: (next: string[]) => void; onClose: () => void }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const single = max === 1;
  const guard = useCloseGuard(false, onClose);
  const [draft, setDraft] = useState<ReadonlySet<string>>(() => new Set(value));
  const [type, setType] = useState(kinds[0]?.type ?? '');
  const [query, setQuery] = useState('');
  const [queryError, setQueryError] = useState<string | undefined>(undefined);
  const [found, setFound] = useState<Found | null>(null);
  const [state, setState] = useState<'idle' | 'searching' | 'paging'>('idle');
  const [failure, setFailure] = useState<string | null>(null);
  const [problem, setProblem] = useState<{ id: number; text: string } | null>(null);
  /** 고른 것을 보이는 중이면 그 목록. 표에서 선택을 풀어도 행이 사라지지 않게 보일 때의 것을 붙들어 둔다 */
  const [review, setReview] = useState<readonly string[] | null>(value.length > 0 ? value : null);
  const [size, setSize] = useState<number>(DEFAULT_PAGE_SIZE);
  const reviewPaging = usePagingState();
  const running = useRef<AbortController | null>(null);
  const queryRef = useRef<HTMLInputElement>(null);
  const statusRef = useRef<HTMLParagraphElement>(null);
  /** [검색]을 눌러 결과를 기다리는 중인지. 표의 페이지를 옮길 때와 가른다 */
  const awaiting = useRef(false);

  useEffect(
    () => () => {
      running.current?.abort();
    },
    [],
  );

  // 낮은 창에서는 결과가 버튼 줄 아래에 나와 찾았는지 알 수 없다: 결과의 수를 보이게 하되 초점이 있는 칸은 그대로 보인다
  useEffect(() => {
    if (!awaiting.current || (found === null && failure === null)) return;
    awaiting.current = false;
    const line = statusRef.current;
    const panel = line?.closest<HTMLElement>('[role="dialog"]') ?? null;
    if (line === null || panel === null) return;
    revealInDialog(found === null ? (line.parentElement?.nextElementSibling ?? line) : line, panel);
    if (document.activeElement !== null) revealInDialog(document.activeElement, panel);
  }, [found, failure]);

  const kind = kinds.find((each) => each.type === type) ?? kinds[0];

  const load = (wanted: { type: string; query: string }, page: number, rows: number) => {
    running.current?.abort();
    const controller = new AbortController();
    running.current = controller;
    setFailure(null);
    search(wanted.type, wanted.query, page, rows, controller.signal).then(
      (data) => {
        if (controller.signal.aborted) return;
        setFound({ ...wanted, data });
        setState('idle');
      },
      (reason: unknown) => {
        if (controller.signal.aborted) return;
        setState('idle');
        const fields = fieldErrorsFromApi<{ q: string }>(reason);
        if (fields?.q !== undefined) {
          setQueryError(fields.q);
          if (queryRef.current !== null) focusByCode(queryRef.current);
          return;
        }
        setFailure(describeManageError(reason, t)?.message ?? t('kasl.picker.failed'));
      },
    );
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    event.stopPropagation();
    if (kind === undefined) return;
    const words = query.trim();
    if (words.length < minLength) {
      setQueryError(texts.queryShort);
      if (queryRef.current !== null) focusByCode(queryRef.current);
      return;
    }
    setQueryError(undefined);
    setProblem(null);
    setReview(null);
    setFound(null);
    setState('searching');
    awaiting.current = true;
    load({ type: kind.type, query: words }, 1, size);
  };

  const turn = (page: number, rows: number) => {
    if (found === null) return;
    setState('paging');
    load({ type: found.type, query: found.query }, page, rows);
  };

  const warn = (text: string) => {
    setProblem((current) => ({ id: (current?.id ?? 0) + 1, text }));
  };

  const select = (next: ReadonlySet<string>) => {
    const message = next.size > draft.size ? limitMessage([...next]) : null;
    if (message !== null) {
      warn(message);
      return;
    }
    setProblem(null);
    setDraft(next);
    // 하나만 고르는 찾기는 다시 고르면 된다. 여럿을 고른 것은 닫으면 모두 다시 찾아야 하므로 닫기 전에 묻는다
    if (!single) guard.edited();
  };

  const confirm = () => {
    if (draft.size === 0 && value.length === 0) {
      warn(t('kasl.picker.choose'));
      return;
    }
    onApply([...draft]);
  };

  const count = formatNumber(draft.size, locale);
  const statusText = () => {
    if (state === 'searching') return t('kasl.picker.status.searching');
    if (failure !== null || queryError !== undefined) return '';
    if (found === null) return t('kasl.picker.status.idle');
    if (found.data.totalItems === 0) {
      return kinds.find((each) => each.type === found.type)?.empty ?? '';
    }
    return t('kasl.picker.status.count', { count: formatNumber(found.data.totalItems, locale) });
  };

  const pageOf = (ids: readonly string[]): PageResponse<PickerItem> => ({
    items: ids
      .slice((reviewPaging.page - 1) * reviewPaging.size, reviewPaging.page * reviewPaging.size)
      .map(itemOf),
    page: reviewPaging.page,
    size: reviewPaging.size,
    totalItems: ids.length,
    totalPages: Math.max(1, Math.ceil(ids.length / reviewPaging.size)),
  });
  const reviewing = review !== null;
  const shown = review !== null ? pageOf(review) : (found?.data ?? null);
  const shownKind = kinds.find((each) => each.type === found?.type) ?? kind;

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      size="wide"
      title={texts.open}
      description={single ? t('kasl.picker.guide.single') : t('kasl.picker.guide')}
      initialFocus={queryRef}
      // 200% 확대하면 결과가 카드로 길게 쌓인다: 낮은 창에서도 [선택]이 늘 보이게 붙인다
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
              <p data-kasl-picker-count="">
                {t('kasl.picker.count', { count, max: formatNumber(max, locale) })}
              </p>
            )}
          </div>
          <Button onClick={guard.close}>{t('kasl.confirm.cancel')}</Button>
          <Button variant="primary" onClick={confirm}>
            {t('kasl.picker.confirm')}
          </Button>
        </>
      }
    >
      <div
        className="flex flex-col gap-4"
        onInput={keepInside}
        onChange={keepInside}
        onSubmit={keepInside}
        data-kasl-picker-dialog=""
      >
        <form
          role="search"
          noValidate
          className="flex flex-col items-start gap-3"
          onSubmit={submit}
        >
          {kinds.length > 1 && (
            <SelectField
              label={t('kasl.picker.kind')}
              width="md"
              value={kind?.type ?? ''}
              onChange={(next) => {
                // 다른 종류의 결과가 새로 고른 종류의 것으로 보이지 않게 지운다
                running.current?.abort();
                setType(next);
                setFound(null);
                setState('idle');
              }}
              options={kinds.map((each) => ({ value: each.type, label: each.label }))}
            />
          )}
          <TextField
            label={t('kasl.picker.query')}
            help={texts.queryHelp}
            moreHelp={texts.queryMoreHelp}
            required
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
          <Button type="submit">{t('kasl.picker.search')}</Button>
        </form>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <p ref={statusRef} role="status" data-kasl-picker-status="">
            {statusText()}
          </p>
          {!single && (reviewing ? found !== null : draft.size > 0) && (
            <Button
              size="sm"
              onClick={() => {
                reviewPaging.setPage(1);
                setReview(reviewing ? null : [...draft]);
              }}
            >
              {reviewing ? t('kasl.picker.review.back') : t('kasl.picker.review', { count })}
            </Button>
          )}
        </div>
        {failure !== null && <FieldError role="alert">{failure}</FieldError>}
        {shown !== null && shown.totalItems > 0 && shownKind !== undefined && (
          <DataTable
            caption={reviewing ? texts.picked : t('kasl.picker.results', { kind: shownKind.label })}
            columns={columnsOf(
              shown.items,
              reviewing && kinds.length > 1 ? null : shownKind,
              t,
              locale,
            )}
            rows={shown.items}
            getRowId={(row) => row.id}
            getRowName={(row) => row.name}
            busy={state === 'paging' && !reviewing}
            selection={{
              selected: draft,
              onChange: select,
              mode: single ? 'single' : 'multiple',
              showCount: false,
            }}
            pagination={
              reviewing
                ? paginationOf(reviewPaging, shown)
                : {
                    page: shown.page,
                    pageCount: shown.totalPages,
                    totalItems: shown.totalItems,
                    pageSize: size,
                    onPageChange: (page) => {
                      turn(page, size);
                    },
                    onPageSizeChange: (next) => {
                      setSize(next);
                      turn(1, next);
                    },
                  }
            }
          />
        )}
      </div>
    </AdminDialog>
  );
}

/** 표의 열. 이 페이지의 어느 행에도 값이 없는 열은 뺀다. 종류가 섞인 표(`kind`가 null)는 공통 제목을 쓴다 */
function columnsOf(
  rows: readonly PickerItem[],
  kind: PickerKind | null,
  t: ReturnType<typeof useKaslAdminT>,
  locale: string,
): DataTableColumn<PickerItem>[] {
  const has = (key: 'author' | 'date' | 'status' | 'detail' | 'href') =>
    rows.some((row) => row[key] !== null && row[key] !== '');
  const columns: DataTableColumn<PickerItem>[] = [
    {
      id: 'name',
      header: kind?.nameHeader ?? t('kasl.picker.column.name'),
      rowHeader: true,
      cell: (row) => <span className="min-w-0">{row.name}</span>,
    },
  ];
  if (has('author')) {
    columns.push({
      id: 'author',
      header: t('kasl.picker.column.author'),
      cell: (row) => <span className="min-w-0">{row.author}</span>,
    });
  }
  if (has('date')) {
    columns.push({
      id: 'date',
      header: kind?.dateHeader ?? t('kasl.picker.column.date'),
      nowrap: true,
      cell: (row) => (row.date === null ? null : dateText(row.date, locale)),
    });
  }
  if (has('status')) {
    columns.push({
      id: 'status',
      header: t('kasl.picker.column.status'),
      nowrap: true,
      align: 'center',
      cell: (row) => row.status,
    });
  }
  if (has('detail')) {
    columns.push({
      id: 'detail',
      header: kind?.detailHeader ?? t('kasl.picker.column.detail'),
      cell: (row) => <span className="min-w-0">{row.detail}</span>,
    });
  }
  if (has('href')) {
    columns.push({
      id: 'href',
      header: t('kasl.picker.column.open'),
      nowrap: true,
      cell: (row) =>
        row.href === null || row.href === '' ? null : (
          <TextLink href={row.href} newWindow>
            <VisuallyHidden>{`${row.name} `}</VisuallyHidden>
            {t('kasl.picker.open')}
          </TextLink>
        ),
    });
  }
  return columns;
}
