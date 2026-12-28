import { useBoardAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useParams } from 'react-router';
import { AdminDialog } from '../../admin/AdminDialog.tsx';
import { AdminForm, TextAreaField, TextField } from '../../admin/AdminForm.tsx';
import { useActionStatus } from '../../admin/ActionStatus.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, IconButton } from '../../admin/Button.tsx';
import {
  ConflictNotice,
  conflictReason,
  SaveBar,
  useLeaveGuard,
  useReloadLatest,
  conflictStatusText,
} from '../../admin/content/edit.tsx';
import { BoardCommentSummarySlot } from '../../admin/extensions.tsx';
import { TrashIcon } from '../../admin/icons.tsx';
import { LocaleTabs } from '../../admin/LocaleTabs.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { ReorderList } from '../../admin/ReorderList.tsx';
import { useLanguageName } from '../../admin/type-names.ts';
import { isApiError, isConflict } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useField } from '../../headless/form.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import {
  controlClass,
  FieldError,
  labelClass,
  RadioGroupField,
  RequiredMark,
} from '../../ui/form.tsx';
import { boardPath } from '../api.ts';
import {
  BOARDS_URL,
  BOARD_SETTINGS_MENU,
  BOARD_SETTINGS_PATH,
  type BoardAdmin,
  type BoardCategoryRemoval,
  boardAdminUrl,
  useBoardAdminApi,
} from './api.ts';

const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;

const editKey = (id: number) => [...apiKey(boardAdminUrl(id)), 'edit'] as const;
const MAX_CATEGORIES = 50;
/** 라디오의 "분류 없음" 값 */
const NO_CATEGORY = 'none';

/** 분류 줄의 화면용 키를 만든다. 값은 화면이 줄을 가리는 데만 쓰이고 저장되지 않는다 */
let lastCategoryKey = 0;
const newCategoryKey = () => {
  lastCategoryKey += 1;
  return lastCategoryKey;
};

/**
 * 이름이 같은지 비교할 형태: 앞뒤 공백을 떼고 유니코드 정규화(NFC) 뒤 대소문자를 무시한다. 서버(`BoardService.comparable`)와 같다.
 * 터키어 등의 특수한 대소문자 규칙을 타지 않도록 언어 없는 소문자로 바꾼다
 */
const comparable = (name: string) => name.trim().normalize('NFC').toLowerCase();

/**
 * 편집 중인 분류 한 줄. `key`는 화면에서만 쓰는 값이다(새 분류에는 아직 id가 없다).
 * `names`는 언어 → 이름이고 기본 언어도 들어 있다. `postCount`는 서버가 센 글 수(새 분류는 0)다
 */
interface CategoryRow {
  key: number;
  id: number | null;
  names: Readonly<Record<string, string>>;
  postCount: number;
}

/** 저장하면 지울 기존 분류. `moveTo`는 글을 옮길 분류의 id(분류 없음이면 null), 줄은 되돌릴 때 쓴다 */
interface Removal {
  row: CategoryRow;
  moveTo: number | null;
}

export interface BoardSettingsEditPageProps {
  /** 사이트의 언어(첫째가 기본 언어). 둘 이상이면 설명·분류 이름을 언어 탭으로 입력한다 */
  locales: readonly string[];
}

/** 게시판 편집(`/board-settings/:id`) */
export function BoardSettingsEditPage({ locales }: BoardSettingsEditPageProps) {
  const reloadLatest = useReloadLatest();
  const api = useBoardAdminApi();
  const params = useParams();
  const id = Number(params['id']);
  const [reloads, setReloads] = useState(0);
  const board = useQuery({
    queryKey: editKey(id),
    queryFn: ({ signal }) => api.board(id, { signal }),
    ...EDIT_QUERY,
  });
  const siteLocales = locales.length === 0 ? ['ko'] : locales;

  if (board.isPending) return <LoadingState />;
  if (isLoadFailed(board)) {
    return (
      <ErrorState
        error={board.error}
        onRetry={() => void board.refetch()}
        backTo={BOARD_SETTINGS_PATH}
      />
    );
  }
  return (
    <BoardForm
      key={`${id}:${reloads}`}
      board={board.data}
      locales={siteLocales}
      onReload={() => {
        reloadLatest(board, () => {
          setReloads((count) => count + 1);
        });
      }}
    />
  );
}

interface BoardFormProps {
  board: BoardAdmin;
  locales: readonly string[];
  onReload: () => void;
}

/** 서버의 게시판에서 언어별 설명을 꺼낸다(기본 언어는 `description`, 다른 언어는 `descriptions`) */
function descriptionsOf(board: BoardAdmin, locales: readonly string[]): Record<string, string> {
  const [defaultLocale] = locales;
  return Object.fromEntries(
    locales.map((locale) => [
      locale,
      locale === defaultLocale ? board.description : (board.descriptions[locale] ?? ''),
    ]),
  );
}

/** 서버의 분류를 편집 줄로 바꾼다 */
function rowsOf(board: BoardAdmin, defaultLocale: string): CategoryRow[] {
  return board.categories.map((category) => ({
    key: newCategoryKey(),
    id: category.id,
    names: { ...category.names, [defaultLocale]: category.name },
    postCount: category.postCount,
  }));
}

/**
 * 게시판의 설명과 분류.
 *
 * - 이름과 주소는 읽기만 한다. 공개 메뉴와 함께 개발자가 사이트 설정에 정하는 값이라고 알린다.
 * - 언어가 둘 이상이면 설명·분류 이름을 언어 탭(`LocaleTabs`)으로 입력한다. 다른 언어는 비워 두면 기본 언어의 값이 보인다.
 * - 분류는 공용 순서 바꾸기(`ReorderList`)의 줄마다 이름 칸, 글 수, 자리, [위로]·[아래로]·[삭제]가 있다.
 *   분류의 추가·삭제·순서는 언어와 상관없으므로 기본 언어 탭에서만 한다. 다른 언어 탭은 같은 순서의 이름 칸만 있다.
 * - 글이 있는 분류를 지우면 그 글을 옮길 곳(다른 분류 또는 분류 없음)을 대화상자에서 꼭 고른다. 저장할 때 적용된다.
 */
function BoardForm({ board, locales, onReload }: BoardFormProps) {
  const t = useBoardAdminT();
  const api = useBoardAdminApi();
  const queryClient = useQueryClient();
  const languageName = useLanguageName();
  const formId = useId();
  const defaultLocale = locales[0] ?? 'ko';
  const otherLocales = locales.slice(1);
  const canSave = useCan(`${BOARD_SETTINGS_MENU}:UPDATE`);
  const [descriptions, setDescriptions] = useState(() => descriptionsOf(board, locales));
  const [categories, setCategories] = useState<CategoryRow[]>(() => rowsOf(board, defaultLocale));
  const [removals, setRemovals] = useState<Removal[]>([]);
  const [removing, setRemoving] = useState<CategoryRow | null>(null);
  const [tab, setTab] = useState(defaultLocale);
  /** 설명의 오류(언어 → 문구) */
  const [descriptionErrors, setDescriptionErrors] = useState<Record<string, string>>({});
  /** 분류 이름의 오류(`줄의 key:언어` → 문구) */
  const [categoryErrors, setCategoryErrors] = useState<ReadonlyMap<string, string>>(new Map());
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [conflict, setConflict] = useState<string | null>(null);
  const leave = useLeaveGuard(dirty);
  // 고친 게시판을 저장하면 이 화면에 머문다: 결과는 저장 버튼 아래 상태 줄이 알린다
  const status = useActionStatus();
  const addRef = useRef<HTMLButtonElement>(null);

  const descriptionId = (locale: string) => `${formId}-description-${locale}`;
  const categoryId = (key: number, locale: string) => `${formId}-category-${key}-${locale}`;
  const errorKey = (key: number, locale: string) => `${key}:${locale}`;

  /** 다시 그린 뒤에(탭을 옮겼으면 그 탭이 보인 뒤에) 그 칸으로 간다 */
  const focusLater = (elementId: string) => {
    setTimeout(() => {
      const element = document.getElementById(elementId);
      if (element !== null) focusByCode(element);
    }, 0);
  };

  const categoryLabel = (row: CategoryRow, index: number) => {
    const name = row.names[defaultLocale]?.trim() ?? '';
    return name === '' ? t('kasl.board.settings.category.numbered', { number: index + 1 }) : name;
  };

  /** 오류가 있는 언어(탭에 "확인 필요"를 붙인다) */
  const invalidLocales = new Set<string>(Object.keys(descriptionErrors));
  for (const key of categoryErrors.keys()) invalidLocales.add(key.slice(key.indexOf(':') + 1));

  /**
   * 오류를 보이고 첫 오류로 간다. 차례는 화면의 칸 차례(기본 언어부터 언어마다 설명·분류 이름)다. 오류가 다른 언어에 있으면 그 언어의 탭을 연다.
   */
  const fail = (
    inDescriptions: Readonly<Record<string, string>>,
    inCategories: ReadonlyMap<string, string>,
  ) => {
    setDescriptionErrors({ ...inDescriptions });
    setCategoryErrors(inCategories);
    for (const locale of locales) {
      const targets: [string | undefined, string][] = [
        [inDescriptions[locale], descriptionId(locale)],
        ...categories.map((row): [string | undefined, string] => [
          inCategories.get(errorKey(row.key, locale)),
          categoryId(row.key, locale),
        ]),
      ];
      const first = targets.find(([message]) => message !== undefined);
      if (first !== undefined) {
        announce(first[0] ?? '', 'assertive');
        setTab(locale);
        focusLater(first[1]);
        return;
      }
    }
  };

  const save = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving || !canSave) return;
    const inCategories = new Map<string, string>();
    for (const locale of locales) {
      const seen = new Set<string>();
      for (const row of categories) {
        const value = row.names[locale] ?? '';
        if (value.trim() === '') {
          // 다른 언어의 이름은 선택이다(비우면 기본 언어 이름이 보인다)
          if (locale === defaultLocale) {
            inCategories.set(
              errorKey(row.key, locale),
              t('kasl.board.settings.error.categoryRequired'),
            );
          }
          continue;
        }
        const same = comparable(value);
        if (seen.has(same)) {
          inCategories.set(
            errorKey(row.key, locale),
            t('kasl.board.settings.error.categoryDuplicate'),
          );
        }
        seen.add(same);
      }
    }
    if (inCategories.size > 0) {
      fail({}, inCategories);
      return;
    }
    setDescriptionErrors({});
    setCategoryErrors(new Map());
    setConflict(null);
    setSaving(true);
    const sentCategories = categories;
    const request = {
      description: (descriptions[defaultLocale] ?? '').trim(),
      descriptions: Object.fromEntries(
        otherLocales.map((locale) => [locale, (descriptions[locale] ?? '').trim()]),
      ),
      categories: sentCategories.map((row) => ({
        id: row.id,
        name: (row.names[defaultLocale] ?? '').trim(),
        names: Object.fromEntries(
          otherLocales.flatMap((locale) => {
            const value = (row.names[locale] ?? '').trim();
            return value === '' ? [] : [[locale, value]];
          }),
        ),
      })),
    };
    const categoryRemovals: BoardCategoryRemoval[] = removals.flatMap((removal) =>
      removal.row.id === null ? [] : [{ id: removal.row.id, moveTo: removal.moveTo }],
    );
    api
      .updateBoard(board.id, { ...request, categoryRemovals, version: board.version })
      .then(
        async (saved) => {
          await queryClient.invalidateQueries({ queryKey: apiKey(BOARDS_URL) });
          leave.allowNext();
          setDirty(false);
          status.succeed((time) => t('kasl.board.settings.saved', { time, name: saved.name }));
          // 화면의 글(버전)을 서버의 새 값으로 삼고, 새로 생긴 분류의 id와 옮긴 뒤의 글 수를 받아 둔다. 초점은 그대로 둔다
          queryClient.setQueryData(editKey(saved.id), saved);
          setDescriptions(descriptionsOf(saved, locales));
          setCategories(rowsOf(saved, defaultLocale));
          setRemovals([]);
        },
        (error: unknown) => {
          if (isApiError(error, 'validation')) {
            const fromDescriptions: Record<string, string> = {};
            const rows = new Map<string, string>();
            const other: string[] = [];
            for (const item of error.fieldErrors) {
              const category = /^categories\[(\d+)\]\.(?:name$|names(?:\.|\[)([^\]]+)\]?$)/.exec(
                item.field,
              );
              const row = category === null ? undefined : sentCategories[Number(category[1])];
              const description = /^descriptions(?:\.|\[)([^\]]+)\]?$/.exec(item.field);
              if (row !== undefined) {
                rows.set(errorKey(row.key, category?.[2] ?? defaultLocale), item.message);
              } else if (description?.[1] !== undefined) {
                fromDescriptions[description[1]] = item.message;
              } else if (item.field === 'description') {
                fromDescriptions[defaultLocale] = item.message;
              } else {
                // 지울 분류의 글을 옮길 곳(`categoryRemovals`)처럼 칸이 없는 오류는 상태 줄에 보인다
                other.push(item.message);
              }
            }
            if (Object.keys(fromDescriptions).length > 0 || rows.size > 0) {
              fail(fromDescriptions, rows);
              status.failAtField();
              return;
            }
            if (other.length > 0) {
              status.fail(other.join(' '));
              return;
            }
          }
          if (isConflict(error)) {
            setConflict(conflictReason(error, t));
            status.fail(conflictStatusText(error, t));
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setSaving(false);
      });
  };

  const touch = () => {
    setDirty(true);
    status.markDirty();
  };
  const changeDescription = (locale: string, value: string) => {
    setDescriptions((current) => ({ ...current, [locale]: value }));
    setDescriptionErrors((current) =>
      Object.fromEntries(Object.entries(current).filter(([key]) => key !== locale)),
    );
    touch();
  };
  const changeCategory = (key: number, locale: string, value: string) => {
    setCategories((rows) =>
      rows.map((row) =>
        row.key === key ? { ...row, names: { ...row.names, [locale]: value } } : row,
      ),
    );
    setCategoryErrors((current) => {
      const next = new Map(current);
      next.delete(errorKey(key, locale));
      return next;
    });
    touch();
  };

  /** 지우려는 분류로 옮겨질 글까지 더한 글 수. 이 분류를 지우면 그 글도 다시 옮길 곳을 정해야 한다 */
  const postsOf = (row: CategoryRow) =>
    row.postCount +
    removals
      .filter((removal) => row.id !== null && removal.moveTo === row.id)
      .reduce((sum, removal) => sum + removal.row.postCount, 0);

  /**
   * 목록에서 뺀다. 저장해야 반영된다. 다른 분류의 글이 이 분류로 옮겨지기로 했으면 그 글도 `moveTo`로 다시 정한다
   * (서버는 남는 분류로만 옮긴다).
   */
  const remove = (row: CategoryRow, moveTo: number | null) => {
    const index = categories.indexOf(row);
    const next = categories.filter((candidate) => candidate !== row);
    setCategories(next);
    setRemovals((current) => [
      ...current.map((removal) =>
        row.id !== null && removal.moveTo === row.id ? { ...removal, moveTo } : removal,
      ),
      ...(row.id === null ? [] : [{ row, moveTo }]),
    ]);
    setCategoryErrors((current) => {
      const kept = new Map(current);
      for (const locale of locales) kept.delete(errorKey(row.key, locale));
      return kept;
    });
    touch();
    const name = categoryLabel(row, index);
    const posts = postsOf(row);
    announce(
      posts === 0
        ? t('kasl.board.settings.category.removed', { name })
        : t('kasl.board.settings.category.removedMoving', {
            name,
            count: posts,
            target: targetName(moveTo),
          }),
    );
    // 누른 버튼이 사라진다. 다음 줄(없으면 앞 줄, 그것도 없으면 [분류 추가])의 이름 칸으로 간다
    const neighbor = next[index] ?? next[index - 1];
    if (neighbor !== undefined) focusLater(categoryId(neighbor.key, defaultLocale));
    else
      setTimeout(() => {
        if (addRef.current !== null) focusByCode(addRef.current);
      }, 0);
  };
  const askRemove = (row: CategoryRow) => {
    // 글이 없으면 묻지 않고 뺀다
    if (postsOf(row) === 0) remove(row, null);
    else setRemoving(row);
  };
  const undoRemoval = (removal: Removal) => {
    if (categories.length >= MAX_CATEGORIES) return;
    setRemovals((current) => current.filter((candidate) => candidate !== removal));
    setCategories((rows) => [...rows, removal.row]);
    touch();
    announce(
      t('kasl.board.settings.removal.undone', {
        name: removal.row.names[defaultLocale] ?? '',
      }),
    );
    focusLater(categoryId(removal.row.key, defaultLocale));
  };
  const addCategory = () => {
    if (categories.length >= MAX_CATEGORIES) return;
    const key = newCategoryKey();
    setCategories([...categories, { key, id: null, names: {}, postCount: 0 }]);
    touch();
    focusLater(categoryId(key, defaultLocale));
  };
  const targetName = (moveTo: number | null) => {
    if (moveTo === null) return t('kasl.board.settings.removal.none');
    const index = categories.findIndex((row) => row.id === moveTo);
    const row = categories[index];
    return row === undefined ? '' : categoryLabel(row, index);
  };
  const localePanel = (locale: string) => {
    const isDefault = locale === defaultLocale;
    const fallback = (descriptions[defaultLocale] ?? '').trim();
    return (
      <>
        <TextAreaField
          id={descriptionId(locale)}
          label={t('kasl.board.settings.field.description')}
          help={
            isDefault
              ? t('kasl.board.settings.field.description.help')
              : fallback === ''
                ? t('kasl.board.settings.fallback')
                : t('kasl.board.settings.fallbackValue', { value: fallback })
          }
          lang={locale}
          maxLength={500}
          rows={3}
          value={descriptions[locale] ?? ''}
          error={descriptionErrors[locale]}
          onChange={(value) => {
            changeDescription(locale, value);
          }}
        />
        {isDefault ? defaultCategories() : otherCategories(locale)}
      </>
    );
  };

  const defaultCategories = () => (
    <fieldset className="flex flex-col gap-3">
      <legend className="mb-1 font-medium">{t('kasl.board.settings.categories')}</legend>
      <p className="text-text-muted">{t('kasl.board.settings.categories.help')}</p>
      {categories.length === 0 ? (
        <p className="text-text-muted">{t('kasl.board.settings.categories.empty')}</p>
      ) : (
        <>
          {/* 줄마다 붙이지 않고 목록 위에 한 번 알린다. 칸마다 `required`도 있다 */}
          <p className={labelClass} aria-hidden="true">
            {t('kasl.board.settings.category.nameLabel')}
            <RequiredMark />
          </p>
          <ReorderList
            label={t('kasl.board.settings.category.list')}
            items={categories}
            getId={(row) => String(row.key)}
            getName={(row) => categoryLabel(row, categories.indexOf(row))}
            dragHandleOnly
            renderItem={(row) => {
              const index = categories.indexOf(row);
              return (
                <CategoryNameInput
                  id={categoryId(row.key, defaultLocale)}
                  lang={defaultLocale}
                  label={t('kasl.board.settings.category.nameLabel')}
                  hiddenLabel={t('kasl.board.settings.category.position', {
                    position: index + 1,
                    total: categories.length,
                  })}
                  value={row.names[defaultLocale] ?? ''}
                  error={categoryErrors.get(errorKey(row.key, defaultLocale))}
                  onChange={(value) => {
                    changeCategory(row.key, defaultLocale, value);
                  }}
                />
              );
            }}
            renderMeta={(row) =>
              row.id === null
                ? null
                : t('kasl.board.settings.category.posts', { count: postsOf(row) })
            }
            renderActions={(row, index) => (
              <IconButton
                size="sm"
                className="text-text"
                data-category-remove=""
                label={t('kasl.board.settings.category.removeOf', {
                  name: categoryLabel(row, index),
                })}
                onClick={() => {
                  askRemove(row);
                }}
              >
                <TrashIcon />
              </IconButton>
            )}
            onReorder={(next) => {
              setCategories(next);
              touch();
            }}
          />
        </>
      )}
      <div>
        <Button
          ref={addRef}
          aria-disabled={categories.length >= MAX_CATEGORIES ? true : undefined}
          onClick={addCategory}
        >
          {t('kasl.board.settings.category.add')}
        </Button>
      </div>
      {removals.length > 0 && (
        <div className="flex flex-col gap-2" data-category-removals="">
          <p className="font-medium">{t('kasl.board.settings.removal.title')}</p>
          <ul className="flex flex-col gap-1">
            {removals.map((removal) => {
              const name = removal.row.names[defaultLocale] ?? '';
              return (
                <li key={removal.row.key} className="flex flex-wrap items-center gap-x-3 gap-y-1">
                  <span>
                    {removal.row.postCount === 0
                      ? name
                      : t('kasl.board.settings.removal.item', {
                          name,
                          count: removal.row.postCount,
                          target: targetName(removal.moveTo),
                        })}
                  </span>
                  <Button
                    size="sm"
                    aria-label={t('kasl.board.settings.removal.undoOf', { name })}
                    aria-disabled={categories.length >= MAX_CATEGORIES ? true : undefined}
                    onClick={() => {
                      undoRemoval(removal);
                    }}
                  >
                    {t('kasl.board.settings.removal.undo')}
                  </Button>
                </li>
              );
            })}
          </ul>
        </div>
      )}
    </fieldset>
  );

  const otherCategories = (locale: string) =>
    categories.length === 0 ? null : (
      <fieldset className="flex flex-col gap-3">
        <legend className="mb-1 font-medium">{t('kasl.board.settings.categories')}</legend>
        <p className="text-text-muted">
          {t('kasl.board.settings.categories.otherHelp', {
            language: languageName(defaultLocale),
          })}
        </p>
        <ol className="flex flex-col gap-4">
          {categories.map((row, index) => (
            <li key={row.key}>
              <TextField
                id={categoryId(row.key, locale)}
                label={t('kasl.board.settings.category.nameOf', {
                  name: categoryLabel(row, index),
                })}
                autoComplete="off"
                lang={locale}
                maxLength={50}
                value={row.names[locale] ?? ''}
                error={categoryErrors.get(errorKey(row.key, locale))}
                onChange={(value) => {
                  changeCategory(row.key, locale, value);
                }}
              />
            </li>
          ))}
        </ol>
      </fieldset>
    );

  return (
    <>
      <PageHeader title={t('kasl.board.settings.edit')} />
      <AdminForm onSubmit={save}>
        {conflict !== null && <ConflictNotice reason={conflict} onReload={onReload} />}
        {board.open ? (
          <div className="flex flex-col gap-2" data-kasl-board-identity="">
            <dl className="flex flex-col gap-y-1">
              <div className="flex flex-wrap gap-x-4">
                <dt className="text-text-muted min-w-24">{t('kasl.board.settings.field.name')}</dt>
                <dd className="font-medium">{board.name}</dd>
              </div>
              <div className="flex flex-wrap gap-x-4">
                <dt className="text-text-muted min-w-24">
                  {t('kasl.board.settings.field.address')}
                </dt>
                <dd className="break-all">{`${window.location.origin}${boardPath(board.slug)}`}</dd>
              </div>
            </dl>
            <p className="text-help">{t('kasl.board.settings.fixed')}</p>
          </div>
        ) : (
          <Notice tone="warning" title={`${board.name}: ${t('kasl.board.settings.closed')}`}>
            {t('kasl.board.settings.closed.body')}
          </Notice>
        )}
        <LocaleTabs locales={locales} value={tab} onChange={setTab} invalid={invalidLocales}>
          {localePanel}
        </LocaleTabs>
        <BoardCommentSummarySlot boardId={board.id} />
        <SaveBar
          saving={saving}
          cancelTo={BOARD_SETTINGS_PATH}
          canSave={canSave}
          status={status.state}
        />
      </AdminForm>
      <RemoveCategoryDialog
        row={removing}
        posts={removing === null ? 0 : postsOf(removing)}
        name={removing === null ? '' : categoryLabel(removing, categories.indexOf(removing))}
        targets={categories
          .filter((row) => row !== removing && row.id !== null)
          .map((row) => ({
            id: row.id ?? 0,
            name: categoryLabel(row, categories.indexOf(row)),
          }))}
        unsavedTargets={categories.some((row) => row !== removing && row.id === null)}
        onConfirm={(moveTo) => {
          const row = removing;
          setRemoving(null);
          if (row !== null) remove(row, moveTo);
        }}
        onCancel={() => {
          setRemoving(null);
        }}
      />
      {leave.dialog}
    </>
  );
}

interface CategoryNameInputProps {
  id: string;
  lang: string;
  /** 보이는 레이블(짧게 "분류 이름") */
  label: string;
  /** 화면 낭독기에만 읽히는 레이블의 뒷부분(몇 번째인지) */
  hiddenLabel: string;
  value: string;
  error: string | undefined;
  onChange: (value: string) => void;
}

/**
 * 순서 목록 줄 안의 분류 이름 칸. 줄이 좁아 공용 칸(`TextField`)의 글자 수를 두지 않고 브라우저 `maxLength`(50)로 막는다.
 * 필수 표시는 목록 위에 한 번 있고, 칸은 `required`로 필수를 알린다
 */
function CategoryNameInput({
  id,
  lang,
  label,
  hiddenLabel,
  value,
  error,
  onChange,
}: CategoryNameInputProps) {
  const field = useField({ id, error, required: true });
  return (
    <div className="flex flex-col gap-1">
      <label {...field.labelProps} className="text-text-muted text-sm">
        {label}
        <span className="sr-only">{` (${hiddenLabel})`}</span>
      </label>
      <input
        {...field.controlProps}
        type="text"
        lang={lang}
        autoComplete="off"
        maxLength={50}
        value={value}
        className={controlClass}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      {error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </div>
  );
}

interface RemoveCategoryDialogProps {
  /** 지우려는 분류. null이면 닫혀 있다 */
  row: CategoryRow | null;
  name: string;
  /** 옮겨야 할 글 수 */
  posts: number;
  /** 글을 옮길 수 있는 분류(남는 기존 분류. 새 분류는 아직 id가 없어 고를 수 없다) */
  targets: readonly { id: number; name: string }[];
  /** 저장하지 않은 새 분류가 있는지. 고를 수 없는 이유를 알린다 */
  unsavedTargets: boolean;
  onConfirm: (moveTo: number | null) => void;
  onCancel: () => void;
}

/** 글이 있는 분류를 지울 때 그 글을 옮길 곳을 꼭 고르게 한다. 미리 골라 두지 않는다(확인 없이 옮겨지지 않게) */
function RemoveCategoryDialog({
  row,
  name,
  posts,
  targets,
  unsavedTargets,
  onConfirm,
  onCancel,
}: RemoveCategoryDialogProps) {
  const t = useBoardAdminT();
  const [choice, setChoice] = useState('');
  const [error, setError] = useState<string | undefined>(undefined);
  const radioRef = useRef<HTMLInputElement>(null);
  const formId = useId();

  const close = () => {
    setChoice('');
    setError(undefined);
    onCancel();
  };
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (choice === '') {
      setError(t('kasl.board.settings.removal.required'));
      if (radioRef.current !== null) focusByCode(radioRef.current);
      return;
    }
    setChoice('');
    setError(undefined);
    onConfirm(choice === NO_CATEGORY ? null : Number(choice));
  };

  return (
    <AdminDialog
      open={row !== null}
      onClose={close}
      title={t('kasl.board.settings.removal.dialogTitle', { name })}
      description={t('kasl.board.settings.removal.dialogBody', { count: posts })}
      initialFocus={radioRef}
      footer={
        <>
          <Button onClick={close}>{t('kasl.board.settings.removal.cancel')}</Button>
          <Button type="submit" form={formId} variant="danger">
            {t('kasl.board.settings.category.remove')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit}>
        {unsavedTargets && <p className="mb-4">{t('kasl.board.settings.removal.unsaved')}</p>}
        <RadioGroupField
          label={t('kasl.board.settings.removal.moveTo')}
          name={`${formId}-move-to`}
          required
          value={choice}
          error={error}
          inputRef={radioRef}
          options={[
            ...targets.map((target) => ({ value: String(target.id), label: target.name })),
            { value: NO_CATEGORY, label: t('kasl.board.settings.removal.none') },
          ]}
          onChange={(value) => {
            setChoice(value);
            setError(undefined);
          }}
        />
      </form>
    </AdminDialog>
  );
}
