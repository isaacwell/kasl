import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import type { PolicyVendorExample, PolicyVendorExamples } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { CheckboxGroupError, labelClass } from '../../ui/form.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { CheckboxField, SelectField } from '../AdminForm.tsx';
import { Button, TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';

/** 고른 예시 하나와 그것이 채우는 칸(더 고르는 것의 값까지 더했다) */
export interface PickedExample {
  example: PolicyVendorExample;
  cells: Readonly<Record<string, string>>;
}

/** 예시로 채운 결과. 채운 뒤에도 직접 확인할 항목과 근거를 볼 수 있게 화면에 남긴다 */
export interface ExampleResult {
  /** 무엇을 채웠는지. 행을 지워 행의 번호가 달라지면 비운다 */
  message: string | null;
  examples: readonly PolicyVendorExample[];
}

/** 예시 목록에 있는 업체의 이름. 예시가 하나면 어느 경우의 예시인지까지 적힌 예시의 이름을 쓴다 */
export function exampleNames({ items }: PolicyVendorExamples): string {
  const [only] = items;
  return only !== undefined && items.length === 1
    ? only.label
    : [...new Set(items.map(({ vendor }) => vendor))].join(', ');
}

interface ExampleFillProps {
  examples: PolicyVendorExamples;
  /** 채우는 목록의 이름. 한 화면의 여러 버튼을 구분한다 */
  list: string;
  /** 어떤 경우의 예시인지(누가 계약했는지) */
  note: string;
  /** 같은 줄의 앞에 둘 버튼([추가]) */
  before: ReactNode;
  columnLabel: (id: string) => string;
  /** 그 값으로 실제로 채울 칸의 이름과 보일 글, 화면의 차례대로 */
  preview: (cells: Readonly<Record<string, string>>) => readonly (readonly [string, string])[];
  /** 같은 내용의 행이 이미 있으면 그 행의 이름 */
  sameRow: (cells: Readonly<Record<string, string>>) => string | null;
  /** 더 채울 수 있는 행의 수 */
  room: number;
  result: ExampleResult | null;
  onFill: (picked: readonly PickedExample[]) => void;
}

/**
 * 되풀이 목록을 업체 예시로 채우는 버튼과 대화상자. 예시는 대화상자에서 고르고, 실행 버튼을 누를 때만 행을 채운다. 목록은 서버의
 * 자료 파일에서 온다(업체 이름을 화면 코드에 두지 않는다)
 */
export function ExampleFill(props: ExampleFillProps) {
  const { examples, list, result, onFill, columnLabel } = props;
  const t = useKaslAdminT();
  const [open, setOpen] = useState(false);
  const namesId = useId();
  return (
    <div className="mb-4 flex flex-col gap-2" data-kasl-policy-examples={examples.field}>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        {props.before}
        <Button
          size="sm"
          aria-haspopup="dialog"
          aria-label={t('kasl.policy.questions.examples.openOf', { list })}
          aria-describedby={namesId}
          onClick={() => {
            setOpen(true);
          }}
        >
          {t('kasl.policy.questions.examples.open')}
        </Button>
        <p id={namesId} className="text-text-muted text-help min-w-0 wrap-anywhere">
          {t('kasl.policy.questions.examples.names', { names: exampleNames(examples) })}
        </p>
      </div>
      {result !== null && (
        <div className="text-help flex flex-col gap-2" data-kasl-policy-example-result="">
          {result.message !== null && <p>{result.message}</p>}
          <details>
            <summary className="cursor-pointer font-medium">
              {t('kasl.policy.questions.examples.result')}
            </summary>
            <div className="mt-2 flex flex-col gap-4">
              {result.examples.map((example) => (
                <div key={example.id} className="flex flex-col gap-2">
                  <p className={labelClass}>{example.label}</p>
                  <ExampleNotes example={example} columnLabel={columnLabel} />
                </div>
              ))}
            </div>
          </details>
        </div>
      )}
      {open && (
        <ExampleDialog
          {...props}
          onClose={() => {
            setOpen(false);
          }}
          onFill={(picked) => {
            setOpen(false);
            onFill(picked);
          }}
        />
      )}
    </div>
  );
}

/** 직접 확인하거나 적을 항목과, 근거로 본 업체의 문서 */
function ExampleNotes({
  example,
  columnLabel,
}: {
  example: PolicyVendorExample;
  columnLabel: (id: string) => string;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  return (
    <>
      {example.notes.length > 0 && (
        <>
          <p>{t('kasl.policy.questions.examples.notes')}</p>
          <ul className="flex list-disc flex-col gap-1 ps-5">
            {example.notes.map(({ column, text }) => (
              <li key={column} className="wrap-anywhere">
                <span className="font-medium">{columnLabel(column)}</span>: {text}
              </li>
            ))}
          </ul>
        </>
      )}
      <p>
        {t('kasl.policy.questions.examples.sources', {
          date: formatDate(example.checkedOn, locale),
        })}
      </p>
      <ul className="flex list-disc flex-col gap-1 ps-5">
        {example.sources.map((source) => (
          <li key={source} className="wrap-anywhere">
            <TextLink href={source} newWindow>
              {source}
            </TextLink>
          </li>
        ))}
      </ul>
    </>
  );
}

/** 대화상자 안의 입력이 React 트리를 따라 바깥 폼으로 올라가지 않게 한다: 고르기만 해도 고친 것으로 표시된다 */
function keepInside(event: SyntheticEvent) {
  event.stopPropagation();
}

function ExampleDialog({
  examples,
  list,
  note,
  columnLabel,
  preview,
  sameRow,
  room,
  onFill,
  onClose,
}: ExampleFillProps & { onClose: () => void }) {
  const t = useKaslAdminT();
  const { items } = examples;
  const entered = new Map(
    items.map((item) => [item.id, item.choice === null ? sameRow(item.cells) : null]),
  );
  const open = items.filter(({ id }) => entered.get(id) === null);
  // 예시가 하나면 고를 것이 없다: 체크박스 없이 내용을 바로 보인다
  const single = items.length === 1;
  const guard = useCloseGuard(false, onClose);
  /** 고른 것이 있음을 알린다. 이 대화상자의 입력 이벤트는 바깥으로 올리지 않는다(`keepInside`). 예시가 하나면 다시 고르면 되므로 묻지 않는다 */
  const choose = () => {
    if (!single) guard.edited();
  };
  const [picked, setPicked] = useState<ReadonlySet<string>>(
    () => new Set(single ? open.map(({ id }) => id) : []),
  );
  const [options, setOptions] = useState<Readonly<Record<string, string>>>({});
  const [groupError, setGroupError] = useState<string | undefined>(undefined);
  const [asked, setAsked] = useState(false);
  const errorId = useId();
  const firstRef = useRef<HTMLInputElement>(null);
  const selects = useRef(new Map<string, HTMLElement>());

  const cellsOf = (item: PolicyVendorExample): Readonly<Record<string, string>> => ({
    ...item.cells,
    ...item.choice?.options.find(({ id }) => id === options[item.id])?.cells,
  });
  /** 더 고르는 칸의 오류: 고르지 않았거나, 고른 것과 같은 행이 이미 있다 */
  const choiceError = (item: PolicyVendorExample): string | undefined => {
    if (item.choice === null) return undefined;
    if ((options[item.id] ?? '') === '') {
      return asked
        ? t('kasl.policy.questions.examples.choiceRequired', { choice: item.choice.label })
        : undefined;
    }
    const row = sameRow(cellsOf(item));
    return row === null
      ? undefined
      : t('kasl.policy.questions.examples.choiceEntered', { row, choice: item.choice.label });
  };

  const submit = () => {
    const chosen = open.filter(({ id }) => picked.has(id));
    const problem =
      chosen.length === 0
        ? t('kasl.policy.questions.examples.required')
        : chosen.length > room
          ? t('kasl.policy.questions.examples.tooMany', { max: examples.maxRows })
          : undefined;
    setGroupError(problem);
    setAsked(true);
    if (problem !== undefined) {
      if (firstRef.current !== null) focusByCode(firstRef.current);
      return;
    }
    const wrong = chosen.find(
      (item) =>
        item.choice !== null &&
        ((options[item.id] ?? '') === '' || sameRow(cellsOf(item)) !== null),
    );
    if (wrong !== undefined) {
      const select = selects.current.get(wrong.id);
      if (select !== undefined) focusByCode(select);
      return;
    }
    onFill(chosen.map((example) => ({ example, cells: cellsOf(example) })));
  };

  const detail = (item: PolicyVendorExample): ReactNode => {
    const { choice } = item;
    const ready = choice === null || (options[item.id] ?? '') !== '';
    return (
      <div className="flex flex-col gap-3" data-kasl-policy-example-detail={item.id}>
        {choice !== null && (
          <SelectField
            label={choice.label}
            help={choice.help}
            required
            width="md"
            value={options[item.id] ?? ''}
            error={choiceError(item)}
            inputRef={(element: HTMLElement | null) => {
              if (element === null) selects.current.delete(item.id);
              else selects.current.set(item.id, element);
            }}
            options={[
              { value: '', label: t('kasl.policy.questions.select.none') },
              ...choice.options.map(({ id, label }) => ({ value: id, label })),
            ]}
            onChange={(next) => {
              choose();
              setOptions((current) => ({ ...current, [item.id]: next }));
            }}
          />
        )}
        <div className="text-help flex flex-col gap-2">
          {ready && (
            <>
              <p>{t('kasl.policy.questions.examples.cells')}</p>
              <ul className="flex list-disc flex-col gap-1 ps-5">
                {preview(cellsOf(item)).map(([label, value]) => (
                  <li key={label} className="wrap-anywhere">
                    <span className="font-medium">{label}</span>: {value}
                  </li>
                ))}
              </ul>
            </>
          )}
          <ExampleNotes example={item} columnLabel={columnLabel} />
        </div>
      </div>
    );
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.policy.questions.examples.openOf', { list })}
      description={
        <div className="flex flex-col gap-2">
          <p>
            {t(
              open.length === 0
                ? 'kasl.policy.questions.examples.allEntered'
                : single
                  ? 'kasl.policy.questions.examples.guideOne'
                  : 'kasl.policy.questions.examples.guide',
            )}
          </p>
          <p>{note}</p>
        </div>
      }
      {...(single ? {} : { initialFocus: firstRef })}
      // 고른 예시의 내용이 길게 펼쳐진다: 200% 확대한 낮은 창에서도 실행 버튼이 늘 보이게 붙인다
      pinFooter="low"
      footer={
        open.length === 0 ? (
          <Button onClick={onClose}>{t('kasl.policy.questions.examples.close')}</Button>
        ) : (
          <>
            <Button onClick={guard.close}>{t('kasl.confirm.cancel')}</Button>
            <Button variant="primary" onClick={submit}>
              {t(
                single
                  ? 'kasl.policy.questions.examples.fillOne'
                  : 'kasl.policy.questions.examples.fill',
              )}
            </Button>
          </>
        )
      }
    >
      <fieldset
        className="flex min-w-0 flex-col gap-3"
        onInput={keepInside}
        onChange={keepInside}
        data-kasl-policy-example-dialog=""
      >
        <legend className={`mb-2 ${labelClass}`}>
          {t('kasl.policy.questions.examples.legend')}
        </legend>
        {items.map((item) => {
          const row = entered.get(item.id) ?? null;
          const chosen = picked.has(item.id);
          return (
            <div
              key={item.id}
              className="border-line rounded-card flex flex-col gap-3 border p-3"
              data-kasl-policy-example={item.id}
            >
              {single ? (
                <div className="flex flex-col gap-1">
                  <p className={labelClass}>{item.label}</p>
                  {row !== null && (
                    <p className="text-help">
                      {t('kasl.policy.questions.examples.entered', { row })}
                    </p>
                  )}
                  {groupError !== undefined && (
                    <div role="alert">
                      <CheckboxGroupError id={errorId} error={groupError} />
                    </div>
                  )}
                </div>
              ) : (
                <CheckboxField
                  label={item.label}
                  disabled={row !== null}
                  help={
                    row === null ? undefined : t('kasl.policy.questions.examples.entered', { row })
                  }
                  value={chosen}
                  {...(item === open[0] ? { inputRef: firstRef } : {})}
                  error={groupError}
                  errorAt={errorId}
                  announceError={item === open[0]}
                  onChange={(checked) => {
                    choose();
                    setGroupError(undefined);
                    setAsked(false);
                    setPicked((current) => {
                      const next = new Set(current);
                      if (checked) next.add(item.id);
                      else next.delete(item.id);
                      return next;
                    });
                  }}
                />
              )}
              {chosen && detail(item)}
            </div>
          );
        })}
        {!single && <CheckboxGroupError id={errorId} error={groupError} />}
      </fieldset>
    </AdminDialog>
  );
}
