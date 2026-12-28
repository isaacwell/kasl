import { readFileSync } from 'node:fs';
import path from 'node:path';
import type {
  PolicyField,
  PolicyFieldColumn,
  PolicyKind,
  PolicyQuestion,
} from '../src/api/types.ts';

/**
 * 초안 작성 도우미의 질문 전체를 서버의 질문 목록 스냅숏(`policy-questions-catalog.txt`)에서 읽는다. 스냅숏은 서버 테스트가 정의와 비교하므로
 * 화면의 테스트가 질문과 칸을 따로 적지 않아도 새 질문·새 칸을 놓치지 않는다. 스냅숏의 한 줄:
 * `<질문> <버전> <law-gap 또는 ->|<칸>,…|<종류>=<자리>;…|<처리방침의 질문 또는 ->`, 칸은
 * `<이름>:<종류>[선택지/…](optional)<최대{목록의 칸,…}?<조건>&<둘째 조건>(auto)(en)`
 */
const CATALOG = path.resolve(
  import.meta.dirname,
  '../../../../backend/kasl-core/src/test/resources/dev/isaacwell/kasl/policy/policy-questions-catalog.txt',
);

const FIELD =
  /^([a-z0-9-]+):([a-z]+)(?:\[([^\]]*)\])?(\(optional\))?(?:<(\d+))?(\(auto\))?(?:\{(.*)\})?(?:\?([^@&(]+)(?:&([^@(]+))?)?(?:\(en\))?$/u;

/** 쉼표로 이은 칸을 나눈다(목록의 칸은 중괄호 안이라 나누지 않는다) */
function splitFields(text: string): string[] {
  const parts: string[] = [];
  let depth = 0;
  let from = 0;
  for (let at = 0; at < text.length; at += 1) {
    if (text[at] === '{') depth += 1;
    else if (text[at] === '}') depth -= 1;
    else if (text[at] === ',' && depth === 0) {
      parts.push(text.slice(from, at));
      from = at + 1;
    }
  }
  return [...parts, text.slice(from)];
}

function parseCondition(text: string | undefined): PolicyField['showWhen'] {
  if (text === undefined) return null;
  const match = /^(?:([a-z0-9-]+)\.)?([a-z0-9-]+)(!?)=(.*)$/u.exec(text);
  if (match === null) throw new Error(`읽을 수 없는 조건: ${text}`);
  const [, question, field = '', negate, values = ''] = match;
  return {
    question: question ?? null,
    field,
    values: values.split('/'),
    negate: negate === '!',
  };
}

/** 자동 칸에 서버가 보내는 문장을 대신하는 글. 스냅숏에는 자동 칸인지만 있다 */
export const AUTO_TEXT = '정해 둔 문장';

function matchField(text: string): RegExpExecArray {
  const match = FIELD.exec(text);
  if (match === null) throw new Error(`읽을 수 없는 칸: ${text}`);
  return match;
}

function parseField(text: string): PolicyField {
  const [, id = '', kind = '', options, optional, max, , columns, condition] = matchField(text);
  return {
    id,
    kind,
    options: options === undefined ? [] : options.split('/'),
    required: optional === undefined,
    showWhen: parseCondition(condition),
    max: max === undefined ? 0 : Number(max),
    columns: columns === undefined ? [] : splitFields(columns).map(parseColumn),
  };
}

function parseColumn(text: string): PolicyFieldColumn {
  const [, , , , , , auto, , , alsoWhen] = matchField(text);
  const { id, kind, options, required, max, showWhen } = parseField(text);
  return {
    id,
    kind,
    options,
    required,
    max,
    showWhen,
    alsoWhen: parseCondition(alsoWhen),
    auto: auto === undefined ? null : AUTO_TEXT,
  };
}

/** 답하지 않은 질문 전체(서버가 보내는 모양). 다른 설정에서 가져오는 값은 넣지 않는다 */
export function catalogQuestions(): PolicyQuestion[] {
  return (
    readFileSync(CATALOG, 'utf8')
      .split('\n')
      .filter((line) => line.includes('|'))
      // 칸이 없는 줄은 묻지 않고 설정과 다른 답으로 문장을 적는 호다: 서버도 질문으로 보내지 않는다
      .filter((line) => line.split('|')[1] !== '')
      .map((line) => {
        const [head = '', fields = '', places = '', from = '-'] = line.split('|');
        const [id = '', rev = '1', lawGap] = head.split(' ');
        return {
          id,
          rev: Number(rev),
          lawGap: lawGap === 'law-gap',
          // 끝의 "(either …)"는 하나 이상 채워야 하는 칸들의 표시다: 서버만 본다
          fields: splitFields(fields.replace(/\(either [^)]*\)$/u, ''))
            .filter((text) => text !== '')
            .map(parseField),
          state: 'unanswered',
          changes: [],
          added: false,
          kinds: places.split(';').map((place) => place.split('=')[0] as PolicyKind),
          derivedFrom: from === '-' ? null : from,
          derivedAnswer: null,
          answer: null,
          examples: [],
        };
      })
  );
}
