import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import type { PolicyField, PolicyFieldColumn, PolicyShowWhen } from '../../api/types.ts';
import type { PolicyVendorExamples } from '../../api/types.ts';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { RadioGroupField, SelectField, type SelectFieldProps, TextField } from '../AdminForm.tsx';
import { Button, TextLink } from '../Button.tsx';
import { DataTable, type DataTableColumn } from '../DataTable.tsx';
import { FormDialog } from '../FormDialog.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import type { FieldText } from './policy-question-fields.tsx';
import { ExampleFill, type ExampleResult, type PickedExample } from './PolicyExampleFill.tsx';

/*
 * 초안 작성 도우미의 되풀이 목록(칸 종류 `rows`): 추가한 항목은 표로 보이고, 추가와 수정은 대화상자에서 한다.
 *
 * 항목이 늘어도 화면이 길어지지 않고 무엇을 추가했는지 한눈에 본다. 더 입력할 것이 남은 항목은 표의 "입력 상태" 열이 글과 아이콘으로
 * 알린다. 답의 형식은 그대로다(행의 목록).
 */

export type Row = Readonly<Record<string, string>>;
type Errors = Readonly<Record<string, string>>;

/** 자동 문장을 그대로 둔 칸을 빈 칸으로 바꾼 행. 답에는 고친 문장만 저장하고, 고치지 않은 칸은 문서를 만들 때의 자동 문장을 쓴다 */
export const plainRow = (field: PolicyField, row: Row) =>
  Object.fromEntries(
    Object.entries(row).map(([id, cell]) => {
      const auto = field.columns.find((column) => column.id === id)?.auto ?? null;
      return [id, auto !== null && cell.trim() === auto ? '' : cell];
    }),
  );

/** 그 행에 보이는 칸들(서버 `PolicyQuestions.cellVisible`과 같은 규칙): 조건은 같은 행의 칸을 본다 */
function shownColumns(field: PolicyField, row: Row) {
  const cells = plainRow(field, row);
  const holds = (condition: PolicyShowWhen | null) =>
    condition === null ||
    condition.values.includes(cells[condition.field] ?? '') !== condition.negate;
  return field.columns.filter(({ showWhen, alsoWhen }) => holds(showWhen) && holds(alsoWhen));
}

/** 자동 문장이 있는 칸의 영어 글 칸(`<칸>-en`)인지. 그 칸을 고칠 때만 나타나므로 자동 칸의 묶음 안에 둔다 */
const isEnglishOfAuto = (field: PolicyField, column: PolicyFieldColumn) =>
  column.id.endsWith('-en') &&
  (field.columns.find(({ id }) => id === column.id.slice(0, -'-en'.length))?.auto ?? null) !== null;

const isBlank = (row: Row) => Object.values(row).every((cell) => cell.trim() === '');

/** 표에 보일 칸: 항목을 구분하는 데 필요한 것. 여기에 있는 칸을 가진 목록은 이 차례로, 나머지 목록은 앞의 세 칸을 보인다 */
const SUMMARY_COLUMNS: readonly (readonly string[])[] = [
  ['recipient', 'country', 'retention'],
  ['recipient', 'country', 'purpose'],
  ['purpose', 'items', 'retention'],
];

function summaryColumns(field: PolicyField): PolicyFieldColumn[] {
  // 고치지 않은 자동 문장은 모든 행이 같아 구분하는 데 쓰지 못한다
  const usable = field.columns.filter(({ auto }) => auto === null);
  const wanted = SUMMARY_COLUMNS.find((ids) =>
    ids.every((id) => usable.some((column) => column.id === id)),
  );
  return wanted === undefined
    ? usable.slice(0, 3)
    : wanted.flatMap((id) => usable.filter((column) => column.id === id));
}

/** 표의 행 하나 */
interface TableRow {
  index: number;
  row: Row;
  /** 이름: "1번째 수탁자(가나클라우드)" */
  name: string;
  problems: readonly Problem[];
}

/** 더 입력하거나 고쳐야 하는 칸 */
interface Problem {
  column: PolicyFieldColumn;
  /** 오류의 이유. 없으면 비어 있는 필수 칸이다 */
  reason: string | null;
}

/** 되풀이 목록의 행 문구(수탁자 칸은 자기 문구를 쓴다) */
export interface RowText {
  row: (number: number) => string;
  add: string;
}

interface RowsInputProps {
  name: string;
  field: PolicyField;
  text: FieldText;
  rows: readonly Row[];
  errors: Errors;
  /** 표에서 고친 칸과 없앤 행의 오류를 정리한다 */
  changeErrors: (change: (errors: Errors) => Errors) => void;
  register: (field: string) => (element: HTMLElement | null) => void;
  rowText: RowText | undefined;
  trustees: readonly string[];
  examples: PolicyVendorExamples | undefined;
  exampleNote: string | undefined;
  onChange: (rows: Record<string, string>[]) => void;
}

/** 표의 [수정] 버튼을 찾는 표시. 채울 항목의 목록에서 오면 이 버튼을 눌러 대화상자까지 연다 */
export const ROW_EDIT = 'data-kasl-policy-row-edit';

/** 항목의 이름에 붙이는 첫 칸의 글을 이 글자 수까지만 쓴다(처리 목적처럼 긴 글) */
const NAME_LENGTH = 40;

export function RowsInput({
  name,
  field,
  text,
  rows,
  errors,
  changeErrors,
  register,
  rowText,
  trustees,
  examples,
  exampleNote,
  onChange,
}: RowsInputProps) {
  const t = useKaslAdminT();
  const id = useId();
  const addRef = useRef<HTMLButtonElement>(null);
  const editRefs = useRef(new Map<number, HTMLButtonElement>());
  const focusAfterRender = useFocusAfterRender();
  const [result, setResult] = useState<ExampleResult | null>(null);
  /** 연 대화상자: 고치는 행의 차례, 새 행이면 `rows.length` */
  const [editing, setEditing] = useState<number | null>(null);
  const labels: RowText = rowText ?? {
    row: (number) => t('kasl.policy.questions.rows.row', { label: text.label, number }),
    add: t('kasl.policy.questions.rows.add', { label: text.label }),
  };
  const emptyRow = () => Object.fromEntries(field.columns.map((column) => [column.id, '']));
  const copies = () => rows.map((row) => ({ ...row }));
  const tableError = errors[name];
  const errorId = `${id}-error`;
  const cellName = (index: number, column: string) => `${name}[${String(index)}].${column}`;
  const cellText = (column: PolicyFieldColumn, row: Row) => {
    const value = (row[column.id] ?? '').trim();
    if (value === '' || column.options.length === 0) return value;
    // "그 밖의 나라"를 선택했으면 직접 적은 나라 이름이 구분하는 값이다
    const written = field.columns.find(({ id: other }) => other === `${column.id}-text`);
    const own =
      written !== undefined && shownColumns(field, row).includes(written)
        ? (row[written.id] ?? '').trim()
        : '';
    return own === '' ? text.option(value) : own;
  };
  const summary = summaryColumns(field);
  const problemsOf = (row: Row, index: number): Problem[] =>
    shownColumns(field, row).flatMap((column): Problem[] => {
      const value = (row[column.id] ?? '').trim();
      if (column.kind === 'trustee' && value !== '' && !trustees.includes(value)) {
        return [{ column, reason: t('kasl.policy.questions.trustee.staleError') }];
      }
      const reason = errors[cellName(index, column.id)];
      if (reason !== undefined) return [{ column, reason }];
      // 자동 문장이 있는 칸은 비워 두면 그 문장을 적는다
      return column.required && column.auto === null && value === ''
        ? [{ column, reason: null }]
        : [];
    });
  const nameOf = (row: Row, index: number) => {
    const first = summary.map((column) => cellText(column, row)).find((value) => value !== '');
    if (first === undefined) return labels.row(index + 1);
    const short = first.length > NAME_LENGTH ? `${first.slice(0, NAME_LENGTH)}…` : first;
    return t('kasl.policy.questions.rows.named', { row: labels.row(index + 1), name: short });
  };
  const items: TableRow[] = rows.map((row, index) => ({
    index,
    row,
    name: nameOf(row, index),
    problems: problemsOf(row, index),
  }));
  /** 목록의 이름으로 찾아올 때 갈 행: 채울 것이 남은 첫 행 */
  const firstProblem = items.find(({ problems }) => problems.length > 0)?.index;
  const focusEdit = (index: number | undefined) => {
    focusAfterRender(
      () => (index === undefined ? undefined : editRefs.current.get(index)) ?? addRef.current,
    );
  };

  const apply = (index: number, row: Record<string, string>) => {
    const before = rows[index];
    setEditing(null);
    if (before === undefined) {
      onChange([...copies(), row]);
      announce(t('kasl.policy.questions.rows.added', { row: nameOf(row, index) }));
      focusAfterRender(addRef);
    } else {
      const changed = field.columns
        .map((column) => column.id)
        .filter((column) => (before[column] ?? '') !== (row[column] ?? ''));
      focusEdit(index);
      if (changed.length === 0) return;
      onChange(rows.map((item, at) => (at === index ? row : { ...item })));
      announce(t('kasl.policy.questions.rows.edited', { row: nameOf(row, index) }));
      const fixed = new Set(changed.map((column) => cellName(index, column)));
      changeErrors((current) =>
        Object.fromEntries(Object.entries(current).filter(([key]) => !fixed.has(key))),
      );
    }
    dropListError();
  };
  const dropListError = () => {
    changeErrors((current) =>
      Object.fromEntries(Object.entries(current).filter(([key]) => key !== name)),
    );
  };

  const remove = ({ index, name: removed }: TableRow) => {
    onChange(copies().filter((_, at) => at !== index));
    // 행의 번호가 달라진다: 예시로 채운 결과의 번호를 비우고, 뒤의 행에 붙은 오류는 한 행씩 당긴다
    setResult((current) => current && { ...current, message: null });
    changeErrors((current) =>
      Object.fromEntries(
        Object.entries(current).flatMap(([key, value]): [string, string][] => {
          if (key === name) return [];
          if (!key.startsWith(`${name}[`)) return [[key, value]];
          const [at = '', column = ''] = key.slice(name.length + 1).split('].');
          if (Number(at) === index) return [];
          return [[Number(at) > index ? cellName(Number(at) - 1, column) : key, value]];
        }),
      ),
    );
    announce(t('kasl.policy.questions.rows.removed', { row: removed }));
    // 다음 행, 없으면 앞 행의 [수정]으로 간다. [삭제]로 가면 Enter를 한 번 더 눌렀을 때 그 행까지 지운다
    focusEdit(rows.length === 1 ? undefined : Math.min(index, rows.length - 2));
  };

  /** 예시의 값으로 만든 행. 수탁자 칸은 수탁자 질문에 적은 업체 가운데 고른다: 목록에 없으면 비워 두고 관리자가 선택한다 */
  const exampleRow = (given: Row) => {
    const row = emptyRow();
    for (const { id: column, kind } of field.columns) {
      const cell = given[column];
      if (cell !== undefined && (kind !== 'trustee' || trustees.includes(cell))) row[column] = cell;
    }
    return row;
  };
  /** 예시가 채우는 칸이 모두 같은 행의 이름. 같은 업체라도 맡긴 일이 다르면 다른 행이다 */
  const sameRow = (given: Row): string | null => {
    const wanted = Object.entries(exampleRow(given)).filter(([, value]) => value !== '');
    const same = rows.findIndex(
      (row) =>
        wanted.length > 0 &&
        wanted.every(([column, value]) => (row[column] ?? '').trim() === value),
    );
    return same === -1 ? null : labels.row(same + 1);
  };
  /** 고른 예시마다 한 행을 더한다. 이미 적은 행은 건드리지 않는다 */
  const fill = (picked: readonly PickedExample[]) => {
    const added = picked.map(({ cells }) => exampleRow(cells));
    onChange([...copies(), ...added]);
    dropListError();
    const toWrite = added.findIndex((row, at) => problemsOf(row, rows.length + at).length > 0);
    const given = {
      count: picked.length,
      rows: added.map((_, at) => labels.row(rows.length + at + 1)).join(', '),
    };
    const message =
      toWrite === -1
        ? t('kasl.policy.questions.examples.filled', given)
        : t('kasl.policy.questions.examples.filledBlank', given);
    setResult({ message, examples: picked.map(({ example }) => example) });
    announce(message);
    focusEdit(rows.length + Math.max(toWrite, 0));
  };

  const columns: DataTableColumn<TableRow>[] = [
    {
      id: 'number',
      header: t('kasl.policy.questions.rows.number'),
      align: 'center',
      cell: ({ index }) => index + 1,
    },
    ...summary.map((column, at) => ({
      id: column.id,
      header: text.column(column),
      rowHeader: at === 0,
      cell: ({ row }: TableRow) => (
        <SummaryCell value={cellText(column, row)} link={column.kind === 'url'} />
      ),
    })),
    {
      id: 'status',
      header: t('kasl.policy.questions.rows.status'),
      cell: ({ index, problems }) => (
        <div
          id={`${id}-status-${String(index)}`}
          className="flex min-w-32 flex-col items-start gap-1"
          data-kasl-policy-row={index}
        >
          <RowStatus problems={problems} columnLabel={text.column} />
        </div>
      ),
    },
    {
      id: 'actions',
      header: t('kasl.table.actionsColumn'),
      nowrap: true,
      cell: (item) => (
        <div className="flex gap-2">
          <Button
            ref={(element) => {
              // 저장할 때 오류가 난 칸은 대화상자 안에 있다: 그 행의 [수정]으로 데려간다
              for (const column of field.columns)
                register(cellName(item.index, column.id))(element);
              if (item.index === firstProblem) register(name)(element);
              if (element === null) editRefs.current.delete(item.index);
              else editRefs.current.set(item.index, element);
            }}
            size="sm"
            aria-haspopup="dialog"
            aria-label={t('kasl.policy.questions.rows.editOf', { row: item.name })}
            aria-describedby={
              item.problems.length === 0 ? undefined : `${id}-status-${String(item.index)}`
            }
            {...{ [ROW_EDIT]: item.index }}
            onClick={() => {
              setEditing(item.index);
            }}
          >
            {t('kasl.policy.questions.rows.edit')}
          </Button>
          <Button
            size="sm"
            aria-label={t('kasl.policy.questions.rows.removeOf', { row: item.name })}
            onClick={() => {
              remove(item);
            }}
          >
            {t('kasl.policy.questions.rows.remove')}
          </Button>
        </div>
      ),
    },
  ];
  const addButton = (
    <Button
      ref={(element) => {
        addRef.current = element;
        // 채울 것이 남은 행이 없으면 목록의 오류로 찾아갈 곳은 이 버튼이다
        if (firstProblem === undefined) register(name)(element);
      }}
      size="sm"
      aria-haspopup="dialog"
      aria-describedby={tableError === undefined ? undefined : errorId}
      onClick={() => {
        setEditing(rows.length);
      }}
    >
      {labels.add}
    </Button>
  );
  const editedRow = editing === null ? undefined : rows[editing];
  return (
    <fieldset className="min-w-0">
      {/* 수탁자 칸은 위의 고르는 칸이 이미 이름을 보인다: 화면에는 다시 쓰지 않고 묶음의 이름으로만 둔다 */}
      <legend className={rowText === undefined ? 'mb-1 font-bold' : 'sr-only'}>{text.label}</legend>
      {text.help !== undefined && <p className="text-text-muted text-help mb-2">{text.help}</p>}
      {tableError !== undefined && (
        <div id={errorId} className="mb-3">
          <Notice tone="danger">{tableError}</Notice>
        </div>
      )}
      {examples === undefined ? (
        <p className="mb-3">{addButton}</p>
      ) : (
        <ExampleFill
          examples={examples}
          list={text.label}
          note={exampleNote ?? ''}
          before={addButton}
          columnLabel={(column) => {
            const found = field.columns.find((item) => item.id === column);
            return found === undefined ? column : text.column(found);
          }}
          preview={(given) => {
            const row = exampleRow(given);
            return shownColumns(field, row)
              .filter((column) => row[column.id] !== '')
              .map((column) => {
                const value = row[column.id] ?? '';
                return [
                  text.column(column),
                  column.options.length > 0 ? text.option(value) : value,
                ] as const;
              });
          }}
          sameRow={sameRow}
          room={examples.maxRows - rows.length}
          result={result}
          onFill={fill}
        />
      )}
      <DataTable
        caption={text.label}
        captionHidden
        columns={columns}
        rows={items}
        getRowId={({ index }) => String(index)}
        getRowName={({ name: row }) => row}
        empty={t(
          field.required
            ? 'kasl.policy.questions.rows.emptyRequired'
            : 'kasl.policy.questions.rows.empty',
        )}
      />
      {editing !== null && (
        <RowDialog
          key={editing}
          field={field}
          text={text}
          title={
            editedRow === undefined
              ? labels.add
              : t('kasl.policy.questions.rows.editOf', { row: nameOf(editedRow, editing) })
          }
          adding={editedRow === undefined}
          within={labels.row(editing + 1)}
          initial={{ ...emptyRow(), ...editedRow }}
          startAt={
            editedRow === undefined ? undefined : problemsOf(editedRow, editing)[0]?.column.id
          }
          errorOf={(column) => errors[cellName(editing, column)]}
          trustees={trustees}
          onApply={(row) => {
            apply(editing, row);
          }}
          onClose={() => {
            setEditing(null);
          }}
        />
      )}
    </fieldset>
  );
}

/** 표의 칸. 긴 글은 세 줄까지만 보이고 전체는 [수정]에서 본다. 주소는 맞는지 눌러 볼 수 있게 새 창으로 여는 링크다 */
function SummaryCell({ value, link }: { value: string; link: boolean }) {
  const t = useKaslAdminT();
  if (value === '') {
    return <span className="text-text-muted">{t('kasl.policy.questions.rows.blankCell')}</span>;
  }
  return (
    <div className="min-w-24 wrap-anywhere">
      {link && /^https?:\/\//iu.test(value) ? (
        <TextLink href={value} newWindow>
          {value}
        </TextLink>
      ) : (
        <span className="line-clamp-3">{value}</span>
      )}
    </div>
  );
}

function RowStatus({
  problems,
  columnLabel,
}: {
  problems: readonly Problem[];
  columnLabel: (column: PolicyFieldColumn) => string;
}) {
  const t = useKaslAdminT();
  if (problems.length === 0) {
    return <StatusBadge tone="success">{t('kasl.policy.questions.rows.complete')}</StatusBadge>;
  }
  const blank = problems.filter(({ reason }) => reason === null);
  const wrong = problems.filter(({ reason }) => reason !== null);
  return (
    <>
      {blank.length > 0 && (
        <>
          <StatusBadge tone="warning">{t('kasl.policy.questions.rows.toWrite')}</StatusBadge>
          <span className="text-help">
            {blank.map(({ column }) => columnLabel(column)).join(', ')}
          </span>
        </>
      )}
      {wrong.length > 0 && (
        <>
          <StatusBadge tone="danger">{t('kasl.policy.questions.rows.toFix')}</StatusBadge>
          {wrong.map(({ column, reason }) => (
            <span key={column.id} className="text-help">
              {columnLabel(column)}: {reason}
            </span>
          ))}
        </>
      )}
    </>
  );
}

/** 대화상자 안의 입력·제출이 React 트리를 따라 바깥 폼으로 올라가지 않게 한다: 답이 저장되거나 고친 것으로 표시된다 */
function keepInside(event: SyntheticEvent) {
  event.stopPropagation();
}

interface RowDialogProps {
  field: PolicyField;
  text: FieldText;
  title: string;
  /** 새 항목인지 */
  adding: boolean;
  /** 이 항목의 이름(자동 문장의 버튼 이름에 쓴다) */
  within: string;
  initial: Record<string, string>;
  /** 처음 초점을 둘 칸(채울 것이 남은 첫 칸). 없으면 첫 칸 */
  startAt: string | undefined;
  /** 저장할 때 서버가 알린 그 칸의 오류 */
  errorOf: (column: string) => string | undefined;
  trustees: readonly string[];
  onApply: (row: Record<string, string>) => void;
  onClose: () => void;
}

/**
 * 항목 하나를 추가하거나 수정하는 대화상자. 값은 여기에만 있다가 실행 버튼을 누를 때 표에 반영한다: 취소하면 아무것도 바뀌지 않는다.
 * 아직 모르는 필수 칸은 비워 둘 수 있다(답은 나누어 저장한다). 비운 칸은 표가 알린다
 */
function RowDialog({
  field,
  text,
  title,
  adding,
  within,
  initial,
  startAt,
  errorOf,
  trustees,
  onApply,
  onClose,
}: RowDialogProps) {
  const t = useKaslAdminT();
  const [row, setRow] = useState(initial);
  const [changed, setChanged] = useState<ReadonlySet<string>>(new Set());
  const [blank, setBlank] = useState(false);
  const startRef = useRef<HTMLElement>(null);
  const firstRef = useRef<HTMLElement>(null);
  const id = useId();
  const columns = shownColumns(field, row);
  const isAuto = (column: PolicyFieldColumn) =>
    column.auto !== null || isEnglishOfAuto(field, column);
  const first = columns.find((column) => !isAuto(column))?.id;
  const errorFor = (column: string) =>
    blank && column === first
      ? t('kasl.policy.questions.rows.allBlank')
      : changed.has(column)
        ? undefined
        : errorOf(column);
  const update = (column: string, value: string) => {
    setRow((current) => ({ ...current, [column]: value }));
    setChanged((current) => new Set(current).add(column));
    setBlank(false);
  };
  const refOf = (column: string) => (element: HTMLElement | null) => {
    if (column === startAt) startRef.current = element;
    if (column === first) firstRef.current = element;
  };
  const input = (column: PolicyFieldColumn): ReactNode => {
    const common = {
      label: text.column(column),
      required: column.required,
      value: row[column.id] ?? '',
      error: errorFor(column.id),
      inputRef: refOf(column.id),
      onChange: (next: string) => {
        update(column.id, next);
      },
    };
    const help = text.columnHelp(column);
    switch (column.kind) {
      case 'trustee':
        return <TrusteeSelect key={column.id} {...common} help={help} trustees={trustees} />;
      case 'select':
        return (
          <SelectField
            key={column.id}
            {...common}
            help={help}
            width="md"
            options={[
              { value: '', label: t('kasl.policy.questions.select.none') },
              ...column.options.map((option) => ({ value: option, label: text.option(option) })),
            ]}
          />
        );
      case 'choice':
        return (
          <RadioGroupField
            key={column.id}
            {...common}
            name={`${id}-${column.id}`}
            lead={help}
            options={column.options.map((option) => {
              const optionHelp = text.optionHelp(option);
              return {
                value: option,
                label: text.option(option),
                ...(optionHelp === undefined ? {} : { help: optionHelp }),
              };
            })}
          />
        );
      default:
        return (
          <TextField
            key={column.id}
            {...common}
            help={help}
            {...(column.kind === 'url' ? { type: 'url' as const } : {})}
            autoComplete="off"
            maxLength={column.max}
          />
        );
    }
  };
  return (
    <div
      className="contents"
      onInput={keepInside}
      onChange={keepInside}
      onSubmit={keepInside}
      data-kasl-policy-row-dialog=""
    >
      <FormDialog
        title={title}
        description={t('kasl.policy.questions.rows.dialog')}
        submitLabel={t(
          adding ? 'kasl.policy.questions.rows.submitAdd' : 'kasl.policy.questions.rows.submitEdit',
        )}
        busy={false}
        // 법적 근거를 선택하는 칸처럼 긴 칸이 있어 스크롤된다
        pinFooter
        {...(startAt === undefined ? {} : { initialFocus: startRef })}
        onSubmit={() => {
          if (isBlank(row)) {
            setBlank(true);
            if (firstRef.current !== null) focusByCode(firstRef.current);
            return;
          }
          onApply(row);
        }}
        onClose={onClose}
      >
        {columns.filter((column) => !isAuto(column)).map(input)}
        <AutoCells
          columns={columns.filter(isAuto)}
          row={row}
          text={text}
          within={within}
          errorOf={errorFor}
          register={refOf}
          onChange={update}
        />
      </FormDialog>
    </div>
  );
}

/**
 * 비워 두면 문서에 정해 둔 문장을 적는 칸들. 그 문장을 보이기만 하고, 사이트의 사정과 다를 때 [직접 수정]을 누르면 그 문장이 든 입력란을
 * 연다. 고칠 일이 드물어 접어 두고, 고친 칸이나 오류가 있으면 펼친다
 */
function AutoCells({
  columns,
  row,
  text,
  within,
  errorOf,
  register,
  onChange,
}: {
  columns: readonly PolicyFieldColumn[];
  row: Readonly<Record<string, string>>;
  text: FieldText;
  /** 이 항목의 이름 */
  within: string;
  errorOf: (column: string) => string | undefined;
  register: (column: string) => (element: HTMLElement | null) => void;
  onChange: (column: string, value: string) => void;
}) {
  const t = useKaslAdminT();
  const rootRef = useRef<HTMLDetailsElement>(null);
  const focusAfterRender = useFocusAfterRender();
  /** 입력란을 연 칸. 다 지우고 다시 적는 동안에도 입력란을 닫지 않는다 */
  const [opened, setOpened] = useState<ReadonlySet<string>>(new Set());
  const edited = columns.some(
    (column) => (row[column.id] ?? '') !== '' || errorOf(column.id) !== undefined,
  );
  /** 고친 문장이나 오류가 생기면 펼친다. 자동 문장으로 되돌려도 접지 않는다(접으면 초점을 둔 버튼이 사라진다) */
  const [open, setOpen] = useState(edited);
  const [wasEdited, setWasEdited] = useState(edited);
  if (edited !== wasEdited) {
    setWasEdited(edited);
    if (edited) setOpen(true);
  }
  if (columns.length === 0) return null;
  const focusOn = (column: string, selector: string) => {
    focusAfterRender(
      () =>
        rootRef.current?.querySelector<HTMLElement>(
          `[data-kasl-policy-auto="${column}"] ${selector}`,
        ) ?? null,
    );
  };
  return (
    <details
      ref={rootRef}
      className="border-line rounded-card border"
      open={open}
      onToggle={(event) => {
        setOpen(event.currentTarget.open);
      }}
      data-kasl-policy-auto-cells=""
    >
      <summary className="hover:kasl-overlay-fill rounded-card min-h-10 cursor-pointer px-4 py-2 font-medium">
        {t('kasl.policy.questions.auto.title')}
      </summary>
      <div className="flex flex-col gap-3 px-4 pb-4">
        <p className="text-text-muted text-help">{t('kasl.policy.questions.auto.help')}</p>
        {columns.map((column) => {
          const label = text.column(column);
          const value = row[column.id] ?? '';
          const { auto } = column;
          if (auto !== null && value === '' && !opened.has(column.id)) {
            return (
              <div
                key={column.id}
                className="flex flex-wrap items-start justify-between gap-x-4 gap-y-1"
                data-kasl-policy-auto={column.id}
              >
                <p className="min-w-0 flex-1 basis-60 wrap-anywhere">
                  <span className="font-medium">{label}</span>: {auto}
                </p>
                <Button
                  size="sm"
                  aria-label={t('kasl.policy.questions.auto.editOf', { row: within, label })}
                  onClick={() => {
                    setOpened((ids) => new Set(ids).add(column.id));
                    onChange(column.id, auto);
                    focusOn(column.id, 'input');
                  }}
                >
                  {t('kasl.policy.questions.auto.edit')}
                </Button>
              </div>
            );
          }
          return (
            <div key={column.id} className="flex flex-col gap-2" data-kasl-policy-auto={column.id}>
              <TextField
                label={label}
                help={text.columnHelp(column)}
                required={column.required}
                autoComplete="off"
                maxLength={column.max}
                value={value}
                error={errorOf(column.id)}
                inputRef={register(column.id)}
                onChange={(next) => {
                  onChange(column.id, next);
                }}
              />
              {auto !== null && (
                <p>
                  <Button
                    size="sm"
                    aria-label={t('kasl.policy.questions.auto.resetOf', { row: within, label })}
                    onClick={() => {
                      setOpened((ids) => new Set([...ids].filter((id) => id !== column.id)));
                      onChange(column.id, '');
                      focusOn(column.id, 'button');
                    }}
                  >
                    {t('kasl.policy.questions.auto.reset')}
                  </Button>
                </p>
              )}
            </div>
          );
        })}
      </div>
    </details>
  );
}

/**
 * 재수탁자 목록의 수탁자 칸: 수탁자 질문의 업체와 시스템이 아는 업체 가운데 고른다. 고른 뒤에 목록에서 빠졌거나 이름이 바뀐 업체는 지우지 않고
 * 선택지에 남겨 그 자리에서 알린다
 */
function TrusteeSelect({
  trustees,
  value,
  error,
  help,
  ...field
}: Omit<SelectFieldProps, 'options'> & { trustees: readonly string[] }) {
  const t = useKaslAdminT();
  const stale = value !== '' && !trustees.includes(value);
  return (
    <SelectField
      {...field}
      width="md"
      value={value}
      help={trustees.length === 0 ? t('kasl.policy.questions.trustee.empty') : help}
      error={stale ? t('kasl.policy.questions.trustee.staleError') : error}
      options={[
        { value: '', label: t('kasl.policy.questions.select.none') },
        ...trustees.map((name) => ({ value: name, label: name })),
        ...(stale
          ? [{ value, label: t('kasl.policy.questions.trustee.staleOption', { name: value }) }]
          : []),
      ]}
    />
  );
}
