# 붙여넣기 견본

에디터 붙여넣기 시험(`test/editor-paste.test.ts`, `e2e/editor-paste.spec.ts`)과 서버 정화 시험(`HtmlSanitizerTest`)이 쓰는 견본입니다. 지어낸 글로 만든 문서를 실제 프로그램에서 복사해 `styleguide/public/clipboard-dump.html`로 받은 클립보드 내용입니다(2026-12-08, Windows 11, 원격 데스크톱 안에서 복사·붙여넣기). 남의 글이나 인터넷에서 가져온 내용은 없습니다.

실제 프로그램에서 받은 것:

| 이름 | 프로그램 | 복사한 범위 |
| --- | --- | --- |
| `hwp-basic` | 한글 2024 (13.0.0.2760) | 전체. 글머리표 하위 항목은 왼쪽 여백으로 들여씀 |
| `word-desktop` | Microsoft 365 Word 2611 | 전체 |
| `word-online` | Word 웹, Firefox 161 (붙여넣기는 Chrome 158) | 전체 |
| `word-online-chrome` | Word 웹, Chrome 158 | 전체 |
| `excel-range` | Microsoft 365 Excel 2611 | A1:C5 |
| `excel-cell` | Microsoft 365 Excel 2611 | B2 한 칸 |
| `gdocs` | 구글 문서, Chrome 158 | 전체 |

직접 만든 것(실제 프로그램에서 받은 것이 아님):

| 이름 | 흉내 낸 것 | 내용 |
| --- | --- | --- |
| `notepad.txt` | 메모장에서 복사한 `text/plain` | CRLF 줄 끝, 빈 줄로 나눈 문단, 탭으로 나눈 표(3줄)와 탭이 하나뿐인 줄, 줄 앞 전각 공백, 태그처럼 보이는 글자와 `&` |
| `web-page.html` | Chrome(Windows)에서 일반 웹 페이지 본문을 복사한 `text/html` | `<html><body><!--StartFragment-->`와 `<meta charset>`, 계산된 인라인 스타일·class가 붙은 제목(h1·h2·h5)·문단·목록·링크·그림(주소는 `example.org`)·표(caption·thead·tfoot, 표 안의 표)·`<pre>`. 걸러져야 할 것(`javascript:` 링크, `on*` 속성, `display: none`으로 숨긴 글자, 밖에서 온 `data-kasl-*` 속성)을 일부러 섞었습니다 |

파일:

- `<이름>.html`, `.txt`, `.rtf`, `.file<n>.png`: 붙여넣기 이벤트가 준 형식별 내용. 목록과 크기는 `<이름>.info.json`. 줄 끝(CRLF)까지 받은 그대로 둡니다(`.gitattributes`)
- `<이름>-formats.txt`: 같은 내용을 복사한 직후 PowerShell로 본 Windows 클립보드의 형식 목록(브라우저가 넘겨주지 않는 형식도 보입니다. 한글은 `DOCX Format`도 넣지만 브라우저는 넘기지 않습니다)
- `sources/`: 복사한 원본 문서

받은 뒤 고친 것:

- Windows 사용자 이름이 든 경로(`C:\Users\…`)의 이름을 `user`로 바꿨습니다
- 구글 문서 그림 주소의 문서 식별자와 접근 토큰을 `DRAWING-ID`, `TOKEN`으로 바꿨습니다
- 구글 문서 내부 형식(`application/x-vnd.google-docs-…`)은 문서 식별자가 들어 있고 편집기가 읽지 않아 뺐습니다(`info.json`에 `omitted`로 남김)
- 원본 문서의 작성자·마지막 저장자와 저장 경로를 지웠습니다. 한글 원본은 같은 문서의 `.hwpx`만 두었습니다(`.hwp`는 작성자 정보를 안전하게 지울 수 없는 이진 형식입니다)
- 원본 문서와 받은 내용에 나오는 가상의 도시 이름을 `데모시`로 바꿨습니다(글자 수와 바이트 수는 그대로입니다). 한글 원본의 미리 보기 그림(`Preview/PrvImage.png`)은 옛 이름이 그려져 있어 뺐습니다
