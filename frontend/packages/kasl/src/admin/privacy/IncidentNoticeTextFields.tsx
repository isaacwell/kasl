import { useState } from 'react';
import type { FocusAfterRenderTarget } from '../../headless/a11y/focus.tsx';
import { ConfirmDialog } from '../AdminDialog.tsx';
import { TextAreaField, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import type { NoticeKindCode, QuestionErrors } from './IncidentNoticeQuestions.tsx';
import { type NoticeDraft, SUBJECT_BLOCK } from './incidents-api.ts';

export type DraftText = NoticeDraft['texts'][string][string];

/** 이메일에 놓이는 차례 (`IncidentNoticeBlocks.ORDER`) */
const BLOCK_ORDER = [
  'intro',
  'update',
  'correction',
  'result',
  'leakedItems',
  'whenAndHow',
  'mitigation',
  'response',
  'contact',
  'rights',
  'followUp',
  'closing',
] as const;

/** 여러 줄이 되는 칸의 처음 높이(줄) */
const ROWS: Readonly<Record<string, number>> = { mitigation: 10, rights: 8, response: 6 };

/** 추가 통지에서 꼭 있어야 하는 칸. 그 밖의 칸은 답이 바뀌었을 때만 들어간다 */
const FOLLOW_UP_REQUIRED: readonly string[] = ['intro', 'update', 'correction', 'contact'];

/** 저장하지 않은 수정: 칸 이름(제목은 `subject`) → 글. 저장한 글과 같아진 칸은 두지 않는다 */
export type TextEdits = Readonly<Record<string, string>>;

export const storedText = (text: DraftText, block: string): string =>
  block === SUBJECT_BLOCK ? text.subject : (text.blocks[block] ?? '');

export const blocksOf = (text: DraftText): string[] =>
  BLOCK_ORDER.filter((block) => block in text.blocks);

/** 칸의 이름. 이메일에 들어가는 고정 제목("■ …")이거나, 제목이 없는 칸(제목, 머리말, 맺음말)의 이름이다 */
export function useBlockLabel(headings: Readonly<Record<string, string>>, posting: boolean) {
  const t = useKaslAdminT();
  return (block: string): string => {
    if (block === SUBJECT_BLOCK) {
      return t(
        posting
          ? 'kasl.privacyIncidents.draft.text.posting.subject'
          : 'kasl.privacyIncidents.draft.text.subject',
      );
    }
    if (block === 'intro') return t('kasl.privacyIncidents.draft.text.intro');
    if (block === 'closing') return t('kasl.privacyIncidents.draft.text.closing');
    return (headings[block] ?? block).replace(/^■\s*/, '');
  };
}

export interface MissingItem {
  id: string;
  label: string;
  /** 화면에는 입력했지만 아직 저장하지 않았다 */
  filled: boolean;
  onGo: () => void;
}

/** 빠진 법정 항목의 요약. 항목 이름을 누르면 그 칸으로 간다 */
export function MissingItemsNotice({
  kind,
  items,
}: {
  kind: NoticeKindCode;
  items: readonly MissingItem[];
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  if (items.length === 0) return null;
  return (
    <Notice
      tone="warning"
      title={t('kasl.privacyIncidents.draft.text.missing.title')}
      actions={
        <ul className="flex flex-col items-start gap-2" data-kasl-draft-missing="">
          {items.map((item) => (
            <li key={item.id}>
              <Button size="sm" onClick={item.onGo}>
                {item.filled
                  ? t('kasl.privacyIncidents.draft.text.missing.filled', { item: item.label })
                  : item.label}
              </Button>
            </li>
          ))}
        </ul>
      }
    >
      <HelpParagraph
        subject={t('kasl.privacyIncidents.draft.text.missing.title')}
        basis={lawBasis(
          'pipa',
          t('kasl.privacyIncidents.draft.text.missing.basis.article'),
          t('kasl.privacyIncidents.draft.text.missing.basis.summary'),
        )}
      >
        {t('kasl.privacyIncidents.draft.text.missing.body', {
          kind: t(`kasl.privacyIncidents.draft.kind.${kind}`),
        })}
      </HelpParagraph>
    </Notice>
  );
}

export interface IncidentNoticeTextFieldsProps {
  kind: NoticeKindCode;
  posting: boolean;
  text: DraftText;
  headings: Readonly<Record<string, string>>;
  siteName: string;
  /** 글의 언어. 화면 낭독기가 그 언어로 읽는다 */
  lang: string;
  /** 이 언어의 이름과 기본 언어의 이름(번역하지 않은 칸의 안내) */
  language: string;
  defaultLanguage: string;
  edits: TextEdits;
  errors: QuestionErrors;
  /** 저장된 글에서 연락처처럼 보이는 것이 든 칸, 답에서 다시 만들면 달라지는 칸 */
  contactWarnings: readonly string[];
  outdated: readonly string[];
  busy: boolean;
  onEdit: (block: string, value: string) => void;
  onRegenerate: (block: string) => void;
  refFor: (block: string) => (element: HTMLElement | null) => void;
  focusAfterRender: (target: FocusAfterRenderTarget) => void;
  elementOf: (block: string) => HTMLElement | null;
}

/** 통지문 하나의 제목과 칸. 이메일에 놓이는 차례 그대로다. 직접 고친 칸은 [답에 맞춰 다시 작성]으로 초안으로 되돌린다 */
export function IncidentNoticeTextFields({
  kind,
  posting,
  text,
  headings,
  siteName,
  lang,
  language,
  defaultLanguage,
  edits,
  errors,
  contactWarnings,
  outdated,
  busy,
  onEdit,
  onRegenerate,
  refFor,
  focusAfterRender,
  elementOf,
}: IncidentNoticeTextFieldsProps) {
  const t = useKaslAdminT();
  const label = useBlockLabel(headings, posting);
  const [asking, setAsking] = useState<string | null>(null);
  const valueOf = (block: string) => edits[block] ?? storedText(text, block);
  const edited = (block: string) => block in edits || text.edited.includes(block);

  const regenerate = (block: string) => {
    // 초안으로 되돌리면 누른 버튼이 사라진다: 그 칸으로 초점을 옮긴다
    focusAfterRender(() => elementOf(block));
    onRegenerate(block);
  };
  const flags = (block: string): string[] => [
    ...(block === 'response' ? [t('kasl.privacyIncidents.draft.text.response.help')] : []),
    ...(text.untranslated.includes(block) && !(block in edits)
      ? [
          t('kasl.privacyIncidents.draft.lang.untranslated', {
            language,
            default: defaultLanguage,
          }),
        ]
      : []),
    ...(contactWarnings.includes(block)
      ? [t('kasl.privacyIncidents.draft.text.personal.warning')]
      : []),
    ...(edited(block)
      ? [t('kasl.privacyIncidents.draft.text.edited')]
      : outdated.includes(block)
        ? [t('kasl.privacyIncidents.draft.text.outdated')]
        : []),
  ];
  const again = (block: string) =>
    (edited(block) || outdated.includes(block)) && (
      <div>
        <Button
          size="sm"
          aria-label={`${label(block)}: ${t('kasl.privacyIncidents.draft.text.regenerate')}`}
          aria-disabled={busy ? true : undefined}
          onClick={() => {
            if (busy) return;
            if (edited(block)) setAsking(block);
            else regenerate(block);
          }}
        >
          {t('kasl.privacyIncidents.draft.text.regenerate')}
        </Button>
      </div>
    );
  return (
    <>
      <div className="flex flex-col gap-2" data-kasl-draft-block={SUBJECT_BLOCK}>
        <TextField
          label={label(SUBJECT_BLOCK)}
          help={[
            posting
              ? t('kasl.privacyIncidents.draft.text.posting.subject.help')
              : t('kasl.privacyIncidents.draft.text.subject.help', { site: siteName }),
            ...flags(SUBJECT_BLOCK),
          ].join(' ')}
          required
          maxLength={120}
          autoComplete="off"
          lang={lang}
          value={valueOf(SUBJECT_BLOCK)}
          error={errors[SUBJECT_BLOCK]}
          inputRef={refFor(SUBJECT_BLOCK)}
          onChange={(value) => {
            onEdit(SUBJECT_BLOCK, value);
          }}
        />
        {again(SUBJECT_BLOCK)}
      </div>
      {blocksOf(text).map((block) => {
        const help = flags(block);
        return (
          <div key={block} className="flex flex-col gap-2" data-kasl-draft-block={block}>
            <TextAreaField
              label={label(block)}
              {...(help.length === 0 ? {} : { help: help.join(' ') })}
              required={
                kind === 'UPDATE' || kind === 'CORRECTION'
                  ? FOLLOW_UP_REQUIRED.includes(block)
                  : block !== 'closing'
              }
              rows={ROWS[block] ?? 4}
              maxLength={4000}
              autoComplete="off"
              lang={lang}
              value={valueOf(block)}
              error={errors[`blocks.${block}`]}
              inputRef={refFor(block)}
              onChange={(value) => {
                onEdit(block, value);
              }}
            />
            {again(block)}
          </div>
        );
      })}
      <ConfirmDialog
        open={asking !== null}
        title={t('kasl.privacyIncidents.draft.text.regenerate')}
        description={t('kasl.privacyIncidents.draft.text.regenerate.confirm')}
        confirmLabel={t('kasl.privacyIncidents.draft.text.regenerate')}
        busy={busy}
        onCancel={() => {
          setAsking(null);
        }}
        onConfirm={() => {
          if (asking === null) return;
          setAsking(null);
          regenerate(asking);
        }}
      />
    </>
  );
}
