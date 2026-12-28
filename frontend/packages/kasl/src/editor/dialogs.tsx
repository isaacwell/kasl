import { useKaslEditorT } from './messages/index.ts';
import type { Editor } from '@tiptap/core';
import { type ReactNode, type RefObject, useEffect, useId, useRef, useState } from 'react';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { useAccessibilityAdvice, useEditorHost } from './host.tsx';
import {
  CheckboxField,
  RadioGroupField,
  SelectField,
  TextAreaField,
  TextField,
} from '../ui/form.tsx';
import { NumberField } from '../ui/NumberField.tsx';
import { Button } from '../ui/Button.tsx';
import { GuardedDialog, useCloseGuard } from '../ui/CloseGuard.tsx';
import { ImageDescriptionFields } from './upload/ImageDescriptionFields.tsx';
import { ImageUploadField } from './upload/ImageUploadField.tsx';
import {
  ALT_PROBLEM_MESSAGE,
  type AltState,
  type ImageDescription,
  ALT_ALWAYS_REQUIRED,
  altProblem,
  savedDescription,
} from './upload/alt.ts';
import type { ImageLimits } from './upload/image-file.ts';
import { EMPTY_IMAGE_FIELD, type ImageFieldValue, type ImageSlotInfo } from './upload/types.ts';
import { HREF_RE, VIDEO_ID_RE } from './allowlist.ts';
import {
  type ContentBackground,
  HEX_RE,
  TEXT_CONTRAST,
  adjustForDark,
  contrast,
  thresholdFor,
  toHex,
} from './contrast.ts';
import { describeCell, describeColorValue } from './describe.ts';
import { type ExtensionContext, insertBlock, leaveSelectedBlock } from './extensions.ts';
import { cleanLabel, cleanTranscript, imageAttrs } from './lint.ts';
import { cellPosition } from './table-info.ts';
import {
  type VideoAttrs,
  type VideoDescription,
  type VideoProblem,
  type VideoSound,
  VIDEO_TITLE_MAX,
  cleanVideoTitle,
  descriptionChoices,
  isVideoDescription,
  isVideoSound,
  needsTranscript,
  videoAttrs,
  VIDEO_ALWAYS_BLOCKED,
  videoProblems,
} from './video.ts';
import type { EditorLanguage, EditorVideoProvider } from './types.ts';

/** 열려 있는 대화상자. `pos`가 있으면 그 자리의 노드를 고친다 */
export type DialogState =
  | { kind: 'image'; pos?: number; file?: File; replace?: ImageReplace }
  | { kind: 'table'; pos?: number }
  | { kind: 'video'; pos?: number }
  | { kind: 'link' }
  | { kind: 'color' }
  | { kind: 'lang' }
  | { kind: 'help' };

interface Common {
  editor: Editor;
  /**
   * 대화상자를 닫는다. `applied`면 초점이 본문의 원래 자리로, 아니면 연 자리로 돌아간다.
   * `message`는 닫힌 뒤 `aria-live`로 알린다.
   */
  close: (applied: boolean, message?: string) => void;
}

interface ShellProps {
  title: string;
  description?: ReactNode;
  submitLabel: string;
  onCancel: () => void;
  onSubmit: () => void;
  initialFocus?: RefObject<HTMLElement | null>;
  /** 취소와 적용 사이에 두는 버튼 (링크 지우기 등) */
  extra?: ReactNode;
  children: ReactNode;
}

/** 에디터 대화상자가 함께 쓰는 바깥 부품: 입력 칸을 담는 폼과 취소·적용 버튼. Enter로 적용, Esc로 닫는다. 입력한 내용이 있으면 닫기 전에 묻는다 */
function Shell({
  title,
  description,
  submitLabel,
  onCancel,
  onSubmit,
  initialFocus,
  extra,
  children,
}: ShellProps) {
  const t = useKaslEditorT();
  const { Dialog } = useEditorHost();
  const formId = useId();
  const guard = useCloseGuard(false, onCancel);
  return (
    <GuardedDialog
      dialog={Dialog}
      guard={guard}
      texts={{
        body: t('kasl.editor.dialog.discard.body'),
        keep: t('kasl.editor.dialog.discard.keep'),
        discard: t('kasl.editor.dialog.discard.confirm'),
      }}
      open
      onClose={guard.close}
      title={title}
      description={description}
      {...(initialFocus === undefined ? {} : { initialFocus })}
      footer={
        <>
          <Button onClick={guard.close}>{t('kasl.confirm.cancel')}</Button>
          <span className="flex flex-wrap gap-3">
            {extra}
            <Button type="submit" form={formId} variant="primary">
              {submitLabel}
            </Button>
          </span>
        </>
      }
    >
      {/* 선택 칸(고르기만 하는 콤보 상자)의 Enter는 목록을 열고 고르는 키라 제출로 잇지 않는다 */}
      <form
        id={formId}
        noValidate
        className="flex flex-col gap-4"
        onSubmit={(event) => {
          event.preventDefault();
          onSubmit();
        }}
      >
        {children}
      </form>
    </GuardedDialog>
  );
}

/** 오류가 난 칸으로 초점을 옮긴다. 칸에 연결된 오류 문구가 함께 읽힌다 (KWCAG 7.3.1) */
function focusField(ref: RefObject<HTMLElement | null>): void {
  // 오류 문구가 그려진 뒤에 옮겨야 문구가 함께 읽힌다
  setTimeout(() => {
    if (ref.current !== null) focusByCode(ref.current);
  }, 0);
}

/* ---------- 이미지 ---------- */

/** 코어의 본문 이미지 슬롯 (`docs/design-guide-site.md` "4. 이미지") */
export const CONTENT_SLOT: ImageSlotInfo = {
  name: 'content',
  displayWidth: 760,
  storeWidth: 1520,
  maxHeight: 4096,
};

/** 같은 파일을 가리키는 모든 이미지 노드에 설명을 적는다. 한 글에서 한 파일의 설명은 하나다 */
function applyDescription(editor: Editor, fileId: string, description: ImageDescription): void {
  editor.commands.command(({ tr, state }) => {
    state.doc.descendants((node, pos) => {
      if (node.type.name !== 'kaslImage') return true;
      if (imageAttrs(node).fileId === fileId) {
        tr.setNodeAttribute(pos, 'altState', description.altState);
        tr.setNodeAttribute(pos, 'alt', description.alt);
        tr.setNodeAttribute(pos, 'longDesc', description.longDescription);
      }
      return false;
    });
    return true;
  });
}

/** 붙여 넣지 못한 이미지 자리(`kaslMissingImage`)를 새 이미지로 바꿀 때: 그 자리와 남은 원본 설명 */
export interface ImageReplace {
  pos: number;
  alt: string;
}

export interface ImageDialogProps extends Common {
  pos?: number | undefined;
  /** 열자마자 올릴 파일 (화면 캡처를 붙여 넣었을 때) */
  file?: File | undefined;
  /** 이미지 자리를 바꾼다. 원본 설명이 있으면 "입력"으로 미리 채우고 작성자가 고치거나 다른 상태를 고른다 */
  replace?: ImageReplace | undefined;
  context: ExtensionContext;
  upload: ImageUploadFieldUpload;
  slot: ImageSlotInfo;
  /** 이미지 파일의 한도. 없으면 관리자 올리기의 한도 */
  limits?: ImageLimits | undefined;
  /** 저장할 수 있는 설명 상태(`ImageDescriptionFields`의 `states`). 없으면 셋 모두 */
  descriptionStates?: readonly AltState[] | undefined;
}

type ImageUploadFieldUpload = Parameters<typeof ImageUploadField>[0]['upload'];

/** 이미지 넣기 / 이미지 설명 편집. 설명 상태(입력, 장식용, 설명 요청)를 골라야 넣을 수 있다 */
export function ImageDialog({
  editor,
  close,
  pos,
  file,
  replace,
  context,
  upload,
  slot,
  limits,
  descriptionStates,
}: ImageDialogProps) {
  const t = useKaslEditorT();
  const advice = useAccessibilityAdvice();
  const node = pos === undefined ? null : editor.state.doc.nodeAt(pos);
  const existing = node === null ? null : imageAttrs(node);
  const prefilledAlt = existing === null ? (replace?.alt.trim() ?? '') : '';
  const [value, setValue] = useState<ImageFieldValue>(() =>
    existing === null
      ? prefilledAlt === ''
        ? EMPTY_IMAGE_FIELD
        : {
            ...EMPTY_IMAGE_FIELD,
            description: { altState: 'DESCRIBED', alt: prefilledAlt, longDescription: '' },
          }
      : {
          ...EMPTY_IMAGE_FIELD,
          description: {
            altState: existing.altState,
            alt: existing.alt,
            longDescription: existing.longDesc,
          },
        },
  );
  const [error, setError] = useState<string | undefined>(undefined);
  const formRef = useRef<HTMLDivElement>(null);
  const altRef = useRef<HTMLInputElement>(null);
  const stateRef = useRef<HTMLInputElement>(null);
  const editing = existing !== null;
  const fileName =
    existing?.fileId === null || existing === null
      ? value.image?.name
      : context.fileNames.get(existing.fileId);

  const fail = (message: string) => {
    setError(message);
    announce(message, 'assertive');
    setTimeout(() => {
      const target =
        // 이미지 내용 글이 비었다는 오류는 그 칸에 보인다
        formRef.current?.querySelector<HTMLElement>('textarea[aria-invalid="true"]') ??
        stateRef.current ??
        formRef.current?.querySelector<HTMLElement>('input[type="radio"]:checked') ??
        formRef.current?.querySelector<HTMLElement>('input[type="radio"]');
      if (target instanceof HTMLElement) focusByCode(target);
    }, 0);
  };

  const submit = () => {
    const fileId = editing ? existing.fileId : (value.image?.fileId ?? null);
    if (fileId === null) {
      const message = t('kasl.editor.image.fileRequired');
      setError(message);
      announce(message, 'assertive');
      return;
    }
    const problem = altProblem(value.description, fileName);
    if (problem !== null && (!advice || ALT_ALWAYS_REQUIRED.has(problem))) {
      fail(t(ALT_PROBLEM_MESSAGE[problem]));
      return;
    }
    const description = savedDescription(value.description);
    context.descriptions.set(fileId, description);
    context.knownFiles.add(fileId);
    if (value.image !== null) context.fileNames.set(fileId, value.image.name);
    if (editing) {
      applyDescription(editor, fileId, description);
      close(true, t('kasl.editor.image.updated'));
      return;
    }
    // 이미지 자리를 바꿀 때는 그 자리를 고른 채로 넣어 자리 표시가 새 이미지로 바뀌게 한다
    const target = replace === undefined ? null : editor.state.doc.nodeAt(replace.pos);
    if (replace !== undefined && target?.type.name === 'kaslMissingImage') {
      editor.commands.setNodeSelection(replace.pos);
    }
    insertBlock(editor, {
      type: 'kaslImage',
      attrs: {
        fileId,
        altState: description.altState,
        alt: description.alt,
        longDesc: description.longDescription,
      },
    });
    // 같은 파일이 이미 본문에 있으면 그 이미지들의 설명도 방금 적은 것으로 맞춘다
    applyDescription(editor, fileId, description);
    close(true, t('kasl.editor.image.inserted'));
  };

  const onChange = (next: ImageFieldValue) => {
    setError(undefined);
    // 이 글에 이미 있는 파일을 다시 골랐으면 그 설명에서 시작한다
    const known = next.image === null ? undefined : context.descriptions.get(next.image.fileId);
    if (known !== undefined && next.image !== value.image && next.description.altState === null) {
      setValue({ ...next, description: known });
    } else {
      setValue(next);
    }
  };

  return (
    <Shell
      title={t(editing ? 'kasl.editor.image.editTitle' : 'kasl.editor.image.insertTitle')}
      description={
        editing && fileName !== undefined
          ? t('kasl.editor.image.fileName', { name: fileName })
          : prefilledAlt !== ''
            ? t('kasl.editor.image.replacePrefilled', { alt: prefilledAlt })
            : undefined
      }
      submitLabel={t(editing ? 'kasl.editor.dialog.apply' : 'kasl.editor.dialog.insert')}
      onCancel={() => {
        close(false);
      }}
      onSubmit={submit}
      {...(editing ? { initialFocus: existing.altState === 'DESCRIBED' ? altRef : stateRef } : {})}
    >
      <div ref={formRef} className="flex flex-col gap-4">
        {editing ? (
          <ImageDescriptionFields
            name="kasl-editor-image"
            value={value.description}
            error={error}
            fileId={existing.fileId}
            {...(descriptionStates === undefined ? {} : { states: descriptionStates })}
            stateRef={stateRef}
            altRef={altRef}
            onChange={(description) => {
              setError(undefined);
              setValue({ ...value, description });
            }}
          />
        ) : (
          <ImageUploadField
            label={t('kasl.editor.image.fileLabel')}
            slot={slot}
            value={value}
            upload={upload}
            focalPoint={false}
            {...(limits === undefined ? {} : { limits })}
            {...(descriptionStates === undefined ? {} : { descriptionStates })}
            descriptionError={error}
            onChange={onChange}
            {...(file === undefined ? {} : { initialFile: file })}
          />
        )}
      </div>
    </Shell>
  );
}

/* ---------- 표 ---------- */

const MAX_ROWS = 50;
const MAX_COLUMNS = 20;

/** 표 넣기 / 표 제목·요약 편집. 제목은 필수이고(회원 글에서는 권한다) 첫 행은 항상 제목 행이다 (KWCAG 5.3.1) */
export function TableDialog({ editor, close, pos }: Common & { pos?: number | undefined }) {
  const t = useKaslEditorT();
  const advice = useAccessibilityAdvice();
  const node = pos === undefined ? null : editor.state.doc.nodeAt(pos);
  const editing = node !== null && pos !== undefined;
  const [title, setTitle] = useState(String(node?.attrs['title'] ?? ''));
  const [summary, setSummary] = useState(String(node?.attrs['summary'] ?? ''));
  const [rows, setRows] = useState('3');
  const [columns, setColumns] = useState('3');
  const [errors, setErrors] = useState<{ title?: string; summary?: string; size?: string }>({});
  const titleRef = useRef<HTMLInputElement>(null);
  const summaryRef = useRef<HTMLInputElement>(null);
  const rowsRef = useRef<HTMLInputElement>(null);

  const submit = () => {
    // 한 줄 글자다: 이어진 빈칸은 한 칸으로, 앞뒤 빈칸은 뗀다 (서버 정화와 같게)
    const cleanTitle = cleanLabel(title);
    const cleanSummary = cleanLabel(summary);
    if (cleanTitle === '' && !advice) {
      setErrors({ title: t('kasl.editor.table.titleRequired') });
      focusField(titleRef);
      return;
    }
    if (cleanSummary !== '' && cleanSummary === cleanTitle) {
      setErrors({ summary: t('kasl.editor.table.summarySame') });
      focusField(summaryRef);
      return;
    }
    if (editing) {
      editor.commands.command(({ tr }) => {
        tr.setNodeAttribute(pos, 'title', cleanTitle);
        tr.setNodeAttribute(pos, 'summary', cleanSummary);
        return true;
      });
      close(true, t('kasl.editor.table.updated'));
      return;
    }
    const rowCount = Number(rows);
    const columnCount = Number(columns);
    const valid =
      Number.isInteger(rowCount) &&
      Number.isInteger(columnCount) &&
      rowCount >= 2 &&
      rowCount <= MAX_ROWS &&
      columnCount >= 1 &&
      columnCount <= MAX_COLUMNS;
    if (!valid) {
      setErrors({
        size: t('kasl.editor.table.sizeInvalid', { maxRows: MAX_ROWS, maxColumns: MAX_COLUMNS }),
      });
      focusField(rowsRef);
      return;
    }
    editor
      .chain()
      // 이미지·동영상을 고른 채면 표가 그것을 대신하지 않고 그 뒤에 들어가게 한다
      .command(({ tr }) => {
        leaveSelectedBlock(tr);
        return true;
      })
      .insertTable({ rows: rowCount, cols: columnCount, withHeaderRow: true })
      .command(({ tr }) => {
        const { $from } = tr.selection;
        for (let depth = $from.depth; depth > 0; depth -= 1) {
          if ($from.node(depth).type.name === 'table') {
            const tablePos = $from.before(depth);
            tr.setNodeAttribute(tablePos, 'title', cleanTitle);
            tr.setNodeAttribute(tablePos, 'summary', cleanSummary);
            return true;
          }
        }
        return false;
      })
      .run();
    close(true, t('kasl.editor.table.inserted', { rows: rowCount, columns: columnCount }));
  };

  return (
    <Shell
      title={t(editing ? 'kasl.editor.table.editTitle' : 'kasl.editor.table.insertTitle')}
      submitLabel={t(editing ? 'kasl.editor.dialog.apply' : 'kasl.editor.dialog.insert')}
      onCancel={() => {
        close(false);
      }}
      onSubmit={submit}
      initialFocus={titleRef}
    >
      <TextField
        label={t('kasl.editor.table.titleLabel')}
        help={t(advice ? 'kasl.editor.table.titleHelp.advice' : 'kasl.editor.table.titleHelp')}
        required={!advice}
        autoComplete="off"
        value={title}
        error={errors.title}
        inputRef={titleRef}
        onChange={(next) => {
          setTitle(next);
          setErrors({});
        }}
      />
      <TextField
        label={t('kasl.editor.table.summaryLabel')}
        help={t('kasl.editor.table.summaryHelp')}
        autoComplete="off"
        value={summary}
        error={errors.summary}
        inputRef={summaryRef}
        onChange={(next) => {
          setSummary(next);
          setErrors({});
        }}
      />
      {!editing && (
        <>
          <NumberField
            label={t('kasl.editor.table.rowsLabel')}
            unit={t('kasl.unit.rows')}
            maxDigits={9}
            value={rows}
            error={errors.size}
            inputRef={rowsRef}
            onChange={(next) => {
              setRows(next);
              setErrors({});
            }}
          />
          <NumberField
            label={t('kasl.editor.table.columnsLabel')}
            unit={t('kasl.unit.columns')}
            maxDigits={9}
            value={columns}
            onChange={(next) => {
              setColumns(next);
              setErrors({});
            }}
          />
        </>
      )}
    </Shell>
  );
}

/* ---------- 링크 ---------- */

/** 링크 넣기·고치기·지우기. 새 창으로 여는 링크는 출력 화면에 "새 창" 표시가 붙는다 (KWCAG 7.2.1) */
export function LinkDialog({ editor, close }: Common) {
  const t = useKaslEditorT();
  const attrs = editor.getAttributes('link');
  const { from, to, empty } = editor.state.selection;
  const selected = editor.state.doc.textBetween(from, to, ' ');
  const editing = typeof attrs['href'] === 'string';
  const [href, setHref] = useState(editing ? String(attrs['href']) : '');
  const [text, setText] = useState('');
  const [newWindow, setNewWindow] = useState(attrs['newWindow'] === true);
  const [errors, setErrors] = useState<{ href?: string; text?: string }>({});
  const hrefRef = useRef<HTMLInputElement>(null);
  const textRef = useRef<HTMLInputElement>(null);
  const needsText = empty && !editing;

  const submit = () => {
    const url = href.trim();
    if (needsText && text.trim() === '') {
      setErrors({ text: t('kasl.editor.link.textRequired') });
      focusField(textRef);
      return;
    }
    if (!HREF_RE.test(url)) {
      setErrors({ href: t('kasl.editor.link.hrefInvalid') });
      focusField(hrefRef);
      return;
    }
    const mark = { href: url, newWindow };
    if (needsText) {
      editor.commands.insertContent({
        type: 'text',
        text: text.trim(),
        marks: [{ type: 'link', attrs: mark }],
      });
    } else {
      editor.chain().extendMarkRange('link').setMark('link', mark).run();
    }
    close(true, t(newWindow ? 'kasl.editor.link.appliedNewWindow' : 'kasl.editor.link.applied'));
  };

  return (
    <Shell
      title={t('kasl.editor.link.title')}
      description={needsText ? undefined : t('kasl.editor.link.selected', { text: selected })}
      submitLabel={t('kasl.editor.dialog.apply')}
      onCancel={() => {
        close(false);
      }}
      onSubmit={submit}
      initialFocus={needsText ? textRef : hrefRef}
      extra={
        editing && (
          <Button
            onClick={() => {
              editor.chain().extendMarkRange('link').unsetMark('link').run();
              close(true, t('kasl.editor.link.removed'));
            }}
          >
            {t('kasl.editor.link.remove')}
          </Button>
        )
      }
    >
      {needsText && (
        <TextField
          label={t('kasl.editor.link.textLabel')}
          help={t('kasl.editor.link.textHelp')}
          required
          autoComplete="off"
          value={text}
          error={errors.text}
          inputRef={textRef}
          onChange={(next) => {
            setText(next);
            setErrors({});
          }}
        />
      )}
      <TextField
        label={t('kasl.editor.link.hrefLabel')}
        help={t('kasl.editor.link.hrefHelp')}
        required
        type="url"
        autoComplete="off"
        value={href}
        error={errors.href}
        inputRef={hrefRef}
        onChange={(next) => {
          setHref(next);
          setErrors({});
        }}
      />
      <CheckboxField
        label={t('kasl.editor.link.newWindowLabel')}
        help={t('kasl.editor.link.newWindowHelp')}
        value={newWindow}
        onChange={setNewWindow}
      />
    </Shell>
  );
}

/* ---------- 글자 색 ---------- */

/** 색 선택기가 처음 보일 색. 밝은 배경에서 기준을 넘는 파랑이다 */
const INITIAL_COLOR = toHex([26, 86, 219]);

export interface ColorDialogProps extends Common {
  background: ContentBackground;
}

/**
 * 글자 색. 원하는 색을 자유롭게 고르되, 본문 배경과의 대비가 기준에 못 미치면 이유를 보이고 적용하지 않는다.
 * 어두운 테마에서 보일 보정 값도 함께 알려 준다.
 */
export function ColorDialog({ editor, close, background }: ColorDialogProps) {
  const t = useKaslEditorT();
  const current: unknown = editor.getAttributes('textColor')['color'];
  const [value, setValue] = useState(typeof current === 'string' ? current : INITIAL_COLOR);
  const [error, setError] = useState<string | undefined>(undefined);
  const inputRef = useRef<HTMLInputElement>(null);
  const pickerId = useId();
  const verdictId = useId();
  const { parent } = editor.state.selection.$from;
  const need = thresholdFor(parent.type.name, Number(parent.attrs['level']));
  const valid = HEX_RE.test(value);
  const ratio = valid ? contrast(value, background.light) : 0;
  const passes = valid && ratio >= need;
  const dark = valid ? adjustForDark(value, TEXT_CONTRAST, background.dark) : '';

  let verdict: string;
  if (!valid) verdict = t('kasl.editor.color.formatInvalid', { example: INITIAL_COLOR });
  else if (passes) {
    verdict = t('kasl.editor.color.passes', {
      ratio: ratio.toFixed(2),
      need,
      dark: describeColorValue(dark, t),
    });
  } else verdict = t('kasl.editor.color.fails', { ratio: ratio.toFixed(2), need });

  // 값이 완성될 때마다 판정을 알린다. 글자를 칠 때마다 읽히지 않게 완성된 값(#rrggbb)에서만 알린다
  const announced = useRef(value);
  useEffect(() => {
    if (!valid || announced.current === value) return;
    announced.current = value;
    announce(`${describeColorValue(value, t)}. ${verdict}`);
  }, [valid, value, verdict, t]);

  const submit = () => {
    if (!passes) {
      setError(verdict);
      focusField(inputRef);
      return;
    }
    if (editor.state.selection.empty) {
      setError(t('kasl.editor.color.selectFirst'));
      focusField(inputRef);
      return;
    }
    const color = value.toLowerCase();
    editor.commands.setMark('textColor', { color });
    close(
      true,
      t('kasl.editor.color.applied', {
        color: describeColorValue(color, t),
        ratio: ratio.toFixed(2),
      }),
    );
  };

  return (
    <Shell
      title={t('kasl.editor.color.title')}
      description={t('kasl.editor.color.notOnlyColor')}
      submitLabel={t('kasl.editor.dialog.apply')}
      onCancel={() => {
        close(false);
      }}
      onSubmit={submit}
      initialFocus={inputRef}
      extra={
        typeof current === 'string' && (
          <Button
            onClick={() => {
              editor.chain().extendMarkRange('textColor').unsetMark('textColor').run();
              close(true, t('kasl.editor.color.removed'));
            }}
          >
            {t('kasl.editor.color.remove')}
          </Button>
        )
      }
    >
      <TextField
        label={t('kasl.editor.color.valueLabel')}
        help={t('kasl.editor.color.valueHelp', { example: INITIAL_COLOR })}
        autoComplete="off"
        maxLength={7}
        characterCount={false}
        value={value}
        error={error}
        inputRef={inputRef}
        onChange={(next) => {
          setValue(next.trim());
          setError(undefined);
        }}
      />
      <div className="flex flex-wrap items-center gap-3">
        <label htmlFor={pickerId} className="text-text font-medium">
          {t('kasl.editor.color.pickerLabel')}
        </label>
        <input
          id={pickerId}
          type="color"
          className="border-line-strong rounded-control h-10 w-16 border"
          aria-describedby={verdictId}
          value={valid ? value.toLowerCase() : INITIAL_COLOR}
          onChange={(event) => {
            setValue(event.target.value);
            setError(undefined);
          }}
        />
      </div>
      <p id={verdictId} data-ok={passes ? '' : undefined} className="text-text">
        <strong>{t(passes ? 'kasl.editor.color.ok' : 'kasl.editor.color.notOk')}</strong>
        {`: ${verdict}`}
      </p>
      {valid && (
        // 미리보기는 눈으로 보는 보조다. 값과 판정은 위의 글로 읽힌다
        <p aria-hidden="true" className="flex flex-wrap gap-2 font-medium">
          <span
            className="border-line rounded-control border px-2 py-1"
            style={{ color: value, background: background.light }}
          >
            {t('kasl.editor.color.sampleLight')}
          </span>
          <span
            className="border-line rounded-control border px-2 py-1"
            style={{ color: dark, background: background.dark }}
          >
            {t('kasl.editor.color.sampleDark')}
          </span>
        </p>
      )}
    </Shell>
  );
}

/* ---------- 언어 표시 (WCAG 3.1.2) ---------- */

export interface LangDialogProps extends Common {
  languages: readonly EditorLanguage[];
}

/** 본문과 다른 언어로 쓴 부분에 `lang`을 지정한다. 화면 낭독기가 그 언어의 발음으로 읽는다 */
export function LangDialog({ editor, close, languages }: LangDialogProps) {
  const t = useKaslEditorT();
  const { empty } = editor.state.selection;
  const [scope, setScope] = useState<'inline' | 'block'>(empty ? 'block' : 'inline');
  const [lang, setLang] = useState(languages[0]?.code ?? '');
  const selectRef = useRef<HTMLElement>(null);

  const submit = () => {
    const name = languages.find((language) => language.code === lang)?.label ?? lang;
    if (scope === 'block') editor.commands.setBlockLang(lang === '' ? null : lang);
    else if (lang === '') editor.chain().extendMarkRange('lang').unsetMark('lang').run();
    else editor.commands.setMark('lang', { lang });
    if (lang === '') close(true, t('kasl.editor.lang.removed'));
    else {
      close(
        true,
        t(scope === 'block' ? 'kasl.editor.lang.appliedBlock' : 'kasl.editor.lang.appliedInline', {
          name,
          code: lang,
        }),
      );
    }
  };

  return (
    <Shell
      title={t('kasl.editor.lang.title')}
      description={t('kasl.editor.lang.description')}
      submitLabel={t('kasl.editor.dialog.apply')}
      onCancel={() => {
        close(false);
      }}
      onSubmit={submit}
      initialFocus={selectRef}
    >
      <RadioGroupField
        label={t('kasl.editor.lang.scopeLabel')}
        name="kasl-editor-lang-scope"
        value={scope}
        options={[
          {
            value: 'inline',
            label: t('kasl.editor.lang.scopeInline'),
            disabled: empty,
            ...(empty ? { help: t('kasl.editor.lang.scopeInlineDisabled') } : {}),
          },
          { value: 'block', label: t('kasl.editor.lang.scopeBlock') },
        ]}
        onChange={(next) => {
          setScope(next === 'inline' ? 'inline' : 'block');
        }}
      />
      <SelectField
        label={t('kasl.editor.lang.languageLabel')}
        value={lang}
        inputRef={selectRef}
        options={[
          ...languages.map((language) => ({
            value: language.code,
            label: `${language.label} (${language.code})`,
          })),
          { value: '', label: t('kasl.editor.lang.clear') },
        ]}
        onChange={setLang}
      />
    </Shell>
  );
}

/* ---------- 동영상 (KWCAG 5.2.1) ---------- */

/** 동영상 주소나 id에서 id를 뽑는다. 출처가 준 정규식에 맞으면 그 묶음을, 아니면 입력을 그대로 쓴다 */
export function extractVideoId(input: string, provider: EditorVideoProvider | undefined): string {
  const value = input.trim();
  for (const pattern of provider?.urlPatterns ?? []) {
    const id = new RegExp(pattern).exec(value)?.[1];
    if (id !== undefined) return id;
  }
  return value;
}

/**
 * 해설판 주소에서 출처와 id를 뽑는다. 출처들의 정규식에 맞는 첫 출처를 쓰고, 어느 것에도 맞지 않으면 id만 적은 것으로 보고 본 동영상의 출처를 쓴다.
 * 출처를 알아볼 수 없으면 null이다(허용된 동영상 출처 가운데 하나여야 한다. 본 동영상과 출처가 달라도 된다).
 */
export function extractDescribedVideo(
  input: string,
  providers: readonly EditorVideoProvider[],
  fallbackProvider: string,
): { provider: string; videoId: string } | null {
  const value = input.trim();
  for (const provider of providers) {
    for (const pattern of provider.urlPatterns ?? []) {
      const id = new RegExp(pattern).exec(value)?.[1];
      if (id !== undefined)
        return VIDEO_ID_RE.test(id) ? { provider: provider.id, videoId: id } : null;
    }
  }
  if (!VIDEO_ID_RE.test(value) || !providers.some((item) => item.id === fallbackProvider)) {
    return null;
  }
  return { provider: fallbackProvider, videoId: value };
}

export interface VideoDialogProps extends Common {
  pos?: number | undefined;
  providers: readonly EditorVideoProvider[];
}

type VideoField =
  | 'video'
  | 'title'
  | 'sound'
  | 'captions'
  | 'description'
  | 'described'
  | 'describedCaptions'
  | 'transcript';

/** 대화상자에서 고칠 칸과 문구 (문제의 차례는 `videoProblems`가 정한다) */
const PROBLEM_FIELD = {
  title: ['title', 'kasl.editor.video.titleRequired'],
  titleTooLong: ['title', 'kasl.editor.video.titleTooLong'],
  sound: ['sound', 'kasl.editor.video.soundRequired'],
  captions: ['captions', 'kasl.editor.video.captionsRequired'],
  description: ['description', 'kasl.editor.video.descriptionRequired'],
  describedVersion: ['described', 'kasl.editor.video.describedInvalid'],
  describedSame: ['described', 'kasl.editor.video.describedSame'],
  describedCaptions: ['describedCaptions', 'kasl.editor.video.describedCaptionsRequired'],
  transcript: ['transcript', 'kasl.editor.video.transcriptRequired'],
} as const satisfies Record<VideoProblem, readonly [VideoField, string]>;

/**
 * 동영상 넣기·고치기 (KWCAG 5.2.1, WCAG 1.2.1·1.2.2·1.2.5).
 *
 * - 회원 글에서는 아래의 필수가 모두 권장이다(`useAccessibilityAdvice`). 동영상 주소, 제목의 길이, 해설판의 주소만 막는다.
 * - 제목은 필수다. 공개 화면의 `iframe` 제목이 된다.
 * - 소리(말소리 / 음악·효과음만 / 소리 없음)를 반드시 고른다. 말소리가 있으면 자막 확인이 필수이고, 음악·효과음만 있거나 소리가 없으면
 *   대본(화면 설명)이 필수다.
 * - 말소리나 음악이 있으면 화면 해설을 반드시 고른다("해설 없음" 출구는 없다). 음악·효과음만이면 "해설이 소리에 들어 있음"과 "해설판 따로 있음"만
 *   고를 수 있다. 한 사람만 말하는 동영상은 대본이 필수이고, 해설판은 허용된 동영상 출처의 주소에서 출처 + id로 받는다.
 */
export function VideoDialog({ editor, close, pos, providers }: VideoDialogProps) {
  const t = useKaslEditorT();
  const advice = useAccessibilityAdvice();
  const node = pos === undefined ? null : editor.state.doc.nodeAt(pos);
  const editing = node !== null && pos !== undefined;
  const initial = node === null ? null : videoAttrs(node);
  const [provider, setProvider] = useState(initial?.provider ?? providers[0]?.id ?? '');
  const [video, setVideo] = useState(initial?.videoId ?? '');
  const [title, setTitle] = useState(initial?.title ?? '');
  const [sound, setSound] = useState<VideoSound | null>(initial?.sound ?? null);
  const [hasCaptions, setHasCaptions] = useState(initial?.hasCaptions ?? false);
  const [description, setDescription] = useState<VideoDescription | null>(
    initial?.description ?? null,
  );
  const [described, setDescribed] = useState(initial?.describedVideoId ?? '');
  const [describedProvider] = useState(initial?.describedProvider ?? '');
  const [describedCaptions, setDescribedCaptions] = useState(initial?.describedCaptions ?? false);
  const [transcript, setTranscript] = useState(initial?.transcript ?? '');
  const [errors, setErrors] = useState<Partial<Record<VideoField, string>>>({});
  const videoRef = useRef<HTMLInputElement>(null);
  const titleRef = useRef<HTMLInputElement>(null);
  const soundRef = useRef<HTMLInputElement>(null);
  const captionsRef = useRef<HTMLInputElement>(null);
  const descriptionRef = useRef<HTMLInputElement>(null);
  const describedRef = useRef<HTMLInputElement>(null);
  const describedCaptionsRef = useRef<HTMLInputElement>(null);
  const transcriptRef = useRef<HTMLTextAreaElement>(null);
  const choices = descriptionChoices(sound);
  const soundName = useId();
  const descriptionName = useId();

  const fail = (field: VideoField, message: string) => {
    setErrors({ [field]: message });
    const refs = {
      video: videoRef,
      title: titleRef,
      sound: soundRef,
      captions: captionsRef,
      description: descriptionRef,
      described: describedRef,
      describedCaptions: describedCaptionsRef,
      transcript: transcriptRef,
    };
    focusField(refs[field]);
  };
  // 고치려고 연 동영상에 문제가 있으면(점검 목록의 [해당 위치로 이동]으로 열 때 등) 첫 문제 칸에서 시작한다
  const [firstProblem] = initial === null ? [] : videoProblems(initial);
  const startField: VideoField =
    firstProblem === undefined ? 'video' : PROBLEM_FIELD[firstProblem][0];

  const submit = () => {
    const videoId = extractVideoId(
      video,
      providers.find((item) => item.id === provider),
    );
    if (!VIDEO_ID_RE.test(videoId)) {
      fail('video', t('kasl.editor.video.idInvalid'));
      return;
    }
    // 해설판: 고친 주소는 출처 목록으로 다시 읽고, 손대지 않은 값(저장된 id)은 저장된 출처를 그대로 쓴다
    const describedVideo =
      description !== 'separate' || described.trim() === ''
        ? null
        : described.trim() === initial?.describedVideoId && describedProvider !== ''
          ? { provider: describedProvider, videoId: described.trim() }
          : extractDescribedVideo(described, providers, provider);
    if (description === 'separate' && described.trim() !== '' && describedVideo === null) {
      fail('described', t('kasl.editor.video.describedInvalid'));
      return;
    }
    const attrs: VideoAttrs = {
      provider,
      videoId,
      title: cleanVideoTitle(title),
      sound,
      hasCaptions: sound === 'speech' && hasCaptions,
      description: description !== null && choices.includes(description) ? description : null,
      describedProvider: describedVideo?.provider ?? '',
      describedVideoId: describedVideo?.videoId ?? '',
      describedCaptions: description === 'separate' && describedCaptions,
      transcript: cleanTranscript(transcript),
    };
    const problem = videoProblems(attrs).find(
      (found) => !advice || VIDEO_ALWAYS_BLOCKED.has(found),
    );
    if (problem !== undefined) {
      const [field, message] = PROBLEM_FIELD[problem];
      fail(field, t(message));
      return;
    }
    if (editing) {
      editor.commands.command(({ tr }) => {
        for (const [name, value] of Object.entries(attrs)) tr.setNodeAttribute(pos, name, value);
        return true;
      });
      close(true, t('kasl.editor.video.updated'));
    } else {
      insertBlock(editor, { type: 'kaslVideo', attrs });
      close(true, t('kasl.editor.video.inserted'));
    }
  };

  const transcriptRequired = !advice && needsTranscript(sound, description);

  return (
    <Shell
      title={t(editing ? 'kasl.editor.video.editTitle' : 'kasl.editor.video.insertTitle')}
      submitLabel={t(editing ? 'kasl.editor.dialog.apply' : 'kasl.editor.dialog.insert')}
      onCancel={() => {
        close(false);
      }}
      onSubmit={submit}
      initialFocus={
        startField === 'title'
          ? titleRef
          : startField === 'sound'
            ? soundRef
            : startField === 'captions'
              ? captionsRef
              : startField === 'description'
                ? descriptionRef
                : startField === 'described'
                  ? describedRef
                  : startField === 'describedCaptions'
                    ? describedCaptionsRef
                    : startField === 'transcript'
                      ? transcriptRef
                      : videoRef
      }
    >
      <SelectField
        label={t('kasl.editor.video.providerLabel')}
        value={provider}
        options={providers.map((item) => ({ value: item.id, label: item.label }))}
        onChange={setProvider}
      />
      <TextField
        label={t('kasl.editor.video.idLabel')}
        help={t('kasl.editor.video.idHelp')}
        required
        autoComplete="off"
        value={video}
        error={errors.video}
        inputRef={videoRef}
        onChange={(next) => {
          setVideo(next);
          setErrors({});
        }}
      />
      <TextField
        label={t('kasl.editor.video.titleLabel')}
        help={t('kasl.editor.video.titleHelp')}
        required={!advice}
        autoComplete="off"
        maxLength={VIDEO_TITLE_MAX}
        value={title}
        error={errors.title}
        inputRef={titleRef}
        onChange={(next) => {
          setTitle(next);
          setErrors({});
        }}
      />
      <RadioGroupField
        label={t('kasl.editor.video.soundLabel')}
        help={t('kasl.editor.video.soundHelp')}
        required={!advice}
        name={soundName}
        value={sound ?? ''}
        error={errors.sound}
        inputRef={soundRef}
        options={[
          { value: 'speech', label: t('kasl.editor.video.sound.speech') },
          {
            value: 'music',
            label: t('kasl.editor.video.sound.music'),
            help: t('kasl.editor.video.sound.musicHelp'),
          },
          { value: 'none', label: t('kasl.editor.video.sound.none') },
        ]}
        onChange={(next) => {
          if (!isVideoSound(next)) return;
          setSound(next);
          // 새 소리에서 고를 수 없는 화면 해설은 비운다(보이지 않는 값이 남지 않게)
          if (description !== null && !descriptionChoices(next).includes(description)) {
            setDescription(null);
          }
          setErrors({});
        }}
      />
      {sound === 'speech' && (
        <CheckboxField
          label={t('kasl.editor.video.captionsLabel')}
          help={t(
            advice ? 'kasl.editor.video.captionsHelp.advice' : 'kasl.editor.video.captionsHelp',
          )}
          moreHelp={t('kasl.editor.video.captionsHelp.more')}
          required={!advice}
          value={hasCaptions}
          error={errors.captions}
          inputRef={captionsRef}
          onChange={(next) => {
            setHasCaptions(next);
            setErrors({});
          }}
        />
      )}
      {choices.length > 0 && (
        <RadioGroupField
          label={t('kasl.editor.video.descriptionLabel')}
          help={t('kasl.editor.video.descriptionHelp')}
          required={!advice}
          name={descriptionName}
          value={description ?? ''}
          error={errors.description}
          inputRef={descriptionRef}
          options={choices.map((choice) => DESCRIPTION_OPTION[choice](t))}
          onChange={(next) => {
            if (isVideoDescription(next)) setDescription(next);
            setErrors({});
          }}
        />
      )}
      {description === 'separate' && choices.includes('separate') && (
        <>
          <TextField
            label={t('kasl.editor.video.describedLabel')}
            help={t('kasl.editor.video.describedHelp')}
            required
            autoComplete="off"
            value={described}
            error={errors.described}
            inputRef={describedRef}
            onChange={(next) => {
              setDescribed(next);
              setErrors({});
            }}
          />
          <CheckboxField
            label={t('kasl.editor.video.describedCaptionsLabel')}
            required={!advice}
            value={describedCaptions}
            error={errors.describedCaptions}
            inputRef={describedCaptionsRef}
            onChange={(next) => {
              setDescribedCaptions(next);
              setErrors({});
            }}
          />
        </>
      )}
      <TextAreaField
        label={t('kasl.editor.video.transcriptLabel')}
        help={t('kasl.editor.video.transcriptHelp')}
        moreHelp={t('kasl.editor.video.transcriptHelp.more')}
        required={transcriptRequired}
        rows={5}
        value={transcript}
        error={errors.transcript}
        inputRef={transcriptRef}
        onChange={(next) => {
          setTranscript(next);
          setErrors({});
        }}
      />
    </Shell>
  );
}

/** 화면 해설 선택지. 라벨과 도움말(①은 확인법) */
const DESCRIPTION_OPTION: Record<
  VideoDescription,
  (t: ReturnType<typeof useKaslEditorT>) => { value: string; label: string; help: string }
> = {
  'none-needed': (t) => ({
    value: 'none-needed',
    label: t('kasl.editor.video.description.noneNeeded'),
    help: t('kasl.editor.video.description.noneNeededHelp'),
  }),
  'talking-head': (t) => ({
    value: 'talking-head',
    label: t('kasl.editor.video.description.talkingHead'),
    help: t('kasl.editor.video.description.talkingHeadHelp'),
  }),
  'in-audio': (t) => ({
    value: 'in-audio',
    label: t('kasl.editor.video.description.inAudio'),
    help: t('kasl.editor.video.description.inAudioHelp'),
  }),
  separate: (t) => ({
    value: 'separate',
    label: t('kasl.editor.video.description.separate'),
    help: t('kasl.editor.video.description.separateHelp'),
  }),
};

/* ---------- 단축키 도움말 (ATAG A.3.1.6) ---------- */

const SHORTCUTS = [
  ['Alt+F10', 'kasl.editor.help.toolbar'],
  ['Esc', 'kasl.editor.help.escape'],
  ['Alt+F9', 'kasl.editor.help.readFormat'],
  ['Alt+0', 'kasl.editor.help.help'],
  ['Alt+PageDown, Alt+PageUp', 'kasl.editor.help.movePrevNext'],
  ['Alt+Shift+PageDown, Alt+Shift+PageUp', 'kasl.editor.help.moveTarget'],
  ['Alt+Shift+F', 'kasl.editor.help.find'],
  ['Ctrl+B', 'kasl.editor.help.bold'],
  ['Ctrl+I', 'kasl.editor.help.italic'],
  ['Ctrl+Alt+0', 'kasl.editor.help.paragraph'],
  ['Ctrl+Alt+2', 'kasl.editor.help.heading2'],
  ['Ctrl+Alt+3', 'kasl.editor.help.heading3'],
  ['Ctrl+Alt+4', 'kasl.editor.help.heading4'],
  ['Ctrl+Z', 'kasl.editor.help.undo'],
  ['Ctrl+Shift+Z', 'kasl.editor.help.redo'],
  ['Tab', 'kasl.editor.help.tab'],
  ['Shift+Tab', 'kasl.editor.help.shiftTab'],
  ['Alt+Enter', 'kasl.editor.help.tableTitle'],
  ['Shift+←↑↓→', 'kasl.editor.help.selectCells'],
  ['Enter', 'kasl.editor.help.enterOnNode'],
] as const;

/** 단축키 목록. 편집 영역에서 Alt+0 또는 도구 모음의 "단축키 도움말"로 연다 */
export function HelpDialog({ close }: Pick<Common, 'close'>) {
  const t = useKaslEditorT();
  const { Dialog } = useEditorHost();
  const closeRef = useRef<HTMLButtonElement>(null);
  const cancel = () => {
    close(false);
  };
  return (
    <Dialog
      open
      onClose={cancel}
      title={t('kasl.editor.help.title')}
      description={t('kasl.editor.help.description')}
      initialFocus={closeRef}
      footer={
        <Button ref={closeRef} variant="primary" onClick={cancel}>
          {t('kasl.dialog.close')}
        </Button>
      }
    >
      <table className="w-full border-collapse text-left">
        <caption className="sr-only">{t('kasl.editor.help.title')}</caption>
        <thead>
          <tr>
            <th scope="col" className="border-line border-b p-2">
              {t('kasl.editor.help.keyColumn')}
            </th>
            <th scope="col" className="border-line border-b p-2">
              {t('kasl.editor.help.actionColumn')}
            </th>
          </tr>
        </thead>
        <tbody>
          {SHORTCUTS.map(([keys, message]) => (
            <tr key={keys}>
              <th scope="row" className="border-line border-b p-2 font-medium whitespace-nowrap">
                {/* 키가 여럿이면 줄마다 하나씩(좁은 화면에서 가로로 넘치지 않게) */}
                {keys.split(', ').map((key) => (
                  <kbd key={key} className="block">
                    {key}
                  </kbd>
                ))}
              </th>
              <td className="border-line border-b p-2">{t(message)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </Dialog>
  );
}

/** 대화상자가 닫힌 뒤 알릴 칸의 자리 (표를 넣은 직후 등) */
export function currentCell(editor: Editor, t: ReturnType<typeof useKaslEditorT>): string {
  const cell = cellPosition(editor.state);
  return cell === null ? '' : describeCell(cell, t);
}
