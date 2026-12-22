# CraftGO-FrameworkAPI

마크 서버 쪽 CraftGO 모듈이 컴파일할 때 쓰는 API. 설명과 판 규칙은 [README.md](README.md).

- `src/`, `docs/`, `LICENSE`는 CraftGO-Framework의 `api/`와 `docs/`에서 `tools/sync-api.sh`로 복사한 사본입니다. **여기서 고치지 않습니다.**
- 구현(SQL, Redis 클라이언트, CoreServer 통신)은 넣지 않습니다.
- 판: 태그 `vN.M.P`, N = `FrameworkApi.VERSION`. 릴리스 워크플로가 둘이 같은지 봅니다.
- 검사: `./gradlew build` (JDK 21).
- 화면을 만들기 전에: [DESIGN.md](DESIGN.md)가 가리키는 CraftGO-DesignSystem의 디자인 기준 (배치, 탭과 팝업, 색, 아이콘)
