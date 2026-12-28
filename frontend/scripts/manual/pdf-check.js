// Chromium이 만든 PDF에서 접근성에 필요한 것을 읽는다: 태그(구조 트리), 문서 언어, 제목, 책갈피, 그림의 대체 텍스트, 쪽 수.
// Chromium(Skia)은 객체를 압축 객체 스트림에 넣지 않으므로 객체 사전을 글자로 읽을 수 있다. 모양이 다르면 읽지 못했다고 알린다.

/** PDF 문자열(`<FEFF…>`, `(…)`)을 글자로 바꾼다 */
function decodeString(raw) {
  let bytes;
  if (raw.startsWith('<')) {
    const hex = raw.slice(1, -1).replace(/\s+/g, '');
    bytes = Buffer.from(hex.length % 2 === 0 ? hex : `${hex}0`, 'hex');
  } else {
    const body = raw.slice(1, -1);
    const out = [];
    for (let index = 0; index < body.length; index += 1) {
      const char = body[index];
      if (char !== '\\') {
        out.push(body.charCodeAt(index) & 0xff);
        continue;
      }
      index += 1;
      const next = body[index] ?? '';
      const escapes = { n: 10, r: 13, t: 9, b: 8, f: 12 };
      if (next in escapes) out.push(escapes[next]);
      else if (/[0-7]/.test(next)) {
        const octal = /^[0-7]{1,3}/.exec(body.slice(index))?.[0] ?? next;
        out.push(parseInt(octal, 8) & 0xff);
        index += octal.length - 1;
      } else if (next !== '\n') out.push(body.charCodeAt(index) & 0xff);
    }
    bytes = Buffer.from(out);
  }
  if (bytes[0] === 0xfe && bytes[1] === 0xff) {
    const swapped = Buffer.from(bytes.subarray(2));
    swapped.swap16();
    return swapped.toString('utf16le');
  }
  return bytes.toString('latin1');
}

const STRING = String.raw`(<[0-9A-Fa-f\s]*>|\((?:\\.|[^\\)])*\))`;

/** PDF를 읽어 객체 사전과 접근성 정보를 돌려준다 */
export function inspectPdf(buffer) {
  const text = buffer.toString('latin1');
  /** @type {Map<string, string>} */
  const objects = new Map();
  for (const match of text.matchAll(/(\d+) 0 obj\b([\s\S]*?)\bendobj/g)) {
    const body = match[2];
    const stream = body.indexOf('stream');
    objects.set(match[1], stream < 0 ? body : body.slice(0, stream));
  }
  if (/\/Type\s*\/ObjStm/.test(text))
    throw new Error('압축 객체 스트림이 있는 PDF는 읽지 못합니다');
  const ref = (body, key) => new RegExp(String.raw`/${key}\s+(\d+) 0 R`).exec(body ?? '')?.[1];
  const str = (body, key) => {
    const found = new RegExp(String.raw`/${key}\s*${STRING}`).exec(body ?? '');
    return found === null ? undefined : decodeString(found[1]);
  };

  const catalog = [...objects.values()].find((body) => /\/Type\s*\/Catalog\b/.test(body)) ?? '';
  const infoId = /\/Info\s+(\d+) 0 R/.exec(text.slice(text.lastIndexOf('trailer')))?.[1];

  // 쪽: 쪽 트리(Pages)를 차례로 따라간다
  const pages = [];
  const walk = (id) => {
    const body = objects.get(id) ?? '';
    if (/\/Type\s*\/Pages\b/.test(body)) {
      const kids = /\/Kids\s*\[([^\]]*)\]/.exec(body)?.[1] ?? '';
      for (const kid of kids.matchAll(/(\d+) 0 R/g)) walk(kid[1]);
    } else pages.push(id);
  };
  const pagesRoot = ref(catalog, 'Pages');
  if (pagesRoot !== undefined) walk(pagesRoot);

  // 책갈피: 앞에서부터 깊이와 함께 펼친다
  const outline = [];
  const visit = (id, depth) => {
    let current = id;
    while (current !== undefined) {
      const body = objects.get(current) ?? '';
      const dest = /\/Dest\s*\[\s*(\d+) 0 R/.exec(body)?.[1];
      outline.push({
        title: str(body, 'Title') ?? '',
        depth,
        page: dest === undefined ? null : pages.indexOf(dest) + 1,
      });
      const first = ref(body, 'First');
      if (first !== undefined) visit(first, depth + 1);
      current = ref(body, 'Next');
    }
  };
  const outlines = ref(catalog, 'Outlines');
  if (outlines !== undefined) {
    const first = ref(objects.get(outlines), 'First');
    if (first !== undefined) visit(first, 1);
  }

  const alts = [];
  for (const body of objects.values()) {
    for (const found of body.matchAll(new RegExp(String.raw`/Alt\s*${STRING}`, 'g'))) {
      alts.push(decodeString(found[1]));
    }
  }

  return {
    pages: pages.length,
    tagged: /\/StructTreeRoot\s+\d+ 0 R/.test(catalog) && /\/Marked\s+true/.test(text),
    lang: str(catalog, 'Lang'),
    title: infoId === undefined ? undefined : str(objects.get(infoId), 'Title'),
    outline,
    alts,
  };
}
