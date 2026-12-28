import { type ReactNode } from 'react';
import { HelpParagraph, useMoreHelp } from '../ui/form.tsx';
import { useAccessibilityAdvice } from './host.tsx';
import { STATUS_TEXT } from './StatusArea.tsx';
import { useKaslEditorT } from './messages/index.ts';
import { LanguageIcon } from './tool-icons.tsx';
import { KWCAG_VERSION, WCAG_VERSION } from './standards.ts';

/**
 * 저장 전 검사가 자동으로 잡지 못해 작성자가 직접 볼 것 (ATAG B.3.1.1·B.3.1.2)과 관련 기준.
 * KWCAG에 따로 항목이 없는 기준(글자 이미지 등)은 WCAG의 것을 적는다. KWCAG 7.1.1의 본문은 페이지의 기본 언어만 말하지만,
 * 제작기법 2.2 개정판은 그 항목에서 다른 언어로 쓴 부분의 언어도 지정하라고 한다.
 */
export const MANUAL_CHECKS = [
  { id: 'altMeaning', criteria: ['kwcag511'] },
  { id: 'fakeStructure', criteria: ['kwcag642', 'wcag131'] },
  { id: 'sensory', criteria: ['kwcag533'] },
  { id: 'colorOnly', criteria: ['kwcag541'] },
  { id: 'textImage', criteria: ['wcag145'] },
  { id: 'descriptive', criteria: ['kwcag642', 'kwcag643'] },
  { id: 'language', criteria: ['kwcag711', 'wcag312'] },
] as const;

/** 문장에서 아이콘이 들어갈 자리. 문구에 나오지 않는 글자다 */
const ICON_SLOT = '\u0000';

/** 도구가 있는 도구 모음 묶음의 이름. 아이콘만 보이는 도구를 문장만 읽고 찾을 수 있게 함께 적는다 */
function useToolPlaces() {
  const t = useKaslEditorT();
  return {
    format: t('kasl.editor.group.format'),
    insert: t('kasl.editor.group.insert'),
    edit: t('kasl.editor.group.edit'),
  };
}

/** 항목의 문장. 도구를 말하면 이름 앞에 도구 모음과 같은 아이콘(장식)을 보인다 */
function CheckText({ id }: { id: (typeof MANUAL_CHECKS)[number]['id'] }) {
  const t = useKaslEditorT();
  const params = { ...useToolPlaces(), icon: ICON_SLOT };
  const [before, after] = t(`kasl.editor.manual.${id}`, params).split(ICON_SLOT);
  if (after === undefined) return before;
  return (
    <>
      {before}
      <LanguageIcon className="me-1 inline size-5 align-text-bottom" />
      {after}
    </>
  );
}

/** (?)로 펼치는 설명의 차례 */
const HELP_PARTS = ['why', 'how', 'fix', 'good', 'bad'] as const;

/** 이미지를 넣을 수 없는 본문에서는 볼 것이 없는 항목 */
const IMAGE_CHECKS: ReadonlySet<string> = new Set(['altMeaning', 'textImage']);

/**
 * "저장 전 검사" 제목의 줄. 자동 검사가 모두 찾지는 못한다는 안내를 제목 옆의 (?)로 펼친다. 제목의 이름이 바뀌지 않게 버튼은 제목
 * 안이 아니라 옆에 둔다. 펼친 글은 본문의 높이를 줄이지 않는다(`data-kasl-status-grows`, `flow-root`는 글의 바깥 여백까지 재기 위해서다).
 */
export function IssuesHelp({ children }: { children: ReactNode }) {
  const t = useKaslEditorT();
  const advice = useAccessibilityAdvice();
  const help = useMoreHelp(
    t('kasl.editor.issues.subject'),
    t(advice ? 'kasl.editor.advice.manual.intro' : 'kasl.editor.manual.intro'),
  );
  return (
    <>
      <div className="flex items-start gap-1">
        {children}
        {/* 버튼(32px)이 제목의 줄(24px)보다 높다: 위아래로 넘치는 만큼 당겨 줄을 높이지 않는다 */}
        <span className="-my-1 inline-flex shrink-0">{help.button}</span>
      </div>
      <div data-kasl-status-grows="">{help.panel}</div>
    </>
  );
}

/**
 * 저장 전 검사 구역의 "직접 확인할 내용". 자동 검사 결과 바로 아래에 접어 둔다.
 * 필수 확인이나 기록은 없다. 항목마다 (?)를 누르면 관련 기준과 자세한 설명이 나온다. 회원 글쓰기에는 관련 기준을 빼고 설명만 보인다. 에디터를 불러오는 동안의 자리(`RichTextEditor`)도
 * 같은 높이로 그리려고 Tiptap을 가져오지 않는 파일에 둔다.
 */
export function ManualChecks({
  images = true,
  placeholder = false,
}: {
  /** 본문에 이미지를 넣을 수 있는지 */
  images?: boolean;
  /** 에디터를 불러오는 동안의 자리인지. 접혀 있어 높이에 들지 않는 목록(과 그 안의 버튼)은 그리지 않는다 */
  placeholder?: boolean;
}) {
  const t = useKaslEditorT();
  const advice = useAccessibilityAdvice();
  const checks = MANUAL_CHECKS.filter(({ id }) => images || !IMAGE_CHECKS.has(id));
  return (
    <div className="mt-1" data-kasl-manual-checks="">
      <details>
        <summary className="kasl-summary hover:kasl-overlay-fill rounded-control -mx-2 min-h-10 cursor-pointer px-2 py-2 font-medium">
          {t(advice ? 'kasl.editor.advice.manual.summary' : 'kasl.editor.manual.summary', {
            count: checks.length,
          })}
        </summary>
        {!placeholder && (
          <ul className={`list-disc pb-1 pl-6 ${STATUS_TEXT}`} data-kasl-status-grows="">
            {checks.map((item) => (
              <li key={item.id} data-kasl-manual-check={item.id}>
                <HelpParagraph
                  subject={t(`kasl.editor.manual.${item.id}.subject`)}
                  moreHelp={<ManualCheckHelp item={item} advice={advice} />}
                >
                  <CheckText id={item.id} />
                </HelpParagraph>
              </li>
            ))}
          </ul>
        )}
      </details>
    </div>
  );
}

function ManualCheckHelp({
  item,
  advice,
}: {
  item: (typeof MANUAL_CHECKS)[number];
  advice: boolean;
}) {
  const t = useKaslEditorT();
  const places = useToolPlaces();
  return (
    <dl className="flex flex-col gap-2">
      {!advice && (
        <HelpPart name={t('kasl.editor.manual.part.criteria')}>
          {item.criteria.map((criterion) => (
            <dd key={criterion}>
              {t(`kasl.editor.manual.criterion.${criterion}`, {
                version: criterion.startsWith('kwcag') ? KWCAG_VERSION : WCAG_VERSION,
              })}
            </dd>
          ))}
        </HelpPart>
      )}
      {HELP_PARTS.map((part) => (
        <HelpPart key={part} name={t(`kasl.editor.manual.part.${part}`)}>
          <dd>{t(`kasl.editor.manual.${item.id}.${part}`, places)}</dd>
        </HelpPart>
      ))}
    </dl>
  );
}

function HelpPart({ name, children }: { name: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-text font-semibold">{name}</dt>
      {children}
    </div>
  );
}
