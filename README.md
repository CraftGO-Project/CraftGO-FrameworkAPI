<!-- logo -->
<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/logo-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="assets/logo.svg">
    <img alt="CraftGO FrameworkAPI" src="assets/logo.png" width="641">
  </picture>
</p>
<!-- /logo -->

# CraftGO-FrameworkAPI

CraftGO의 마크 서버 쪽 모듈(Kotlin, Paper/Folia 1.21.11 플러그인)이 **컴파일할 때 쓰는 API**입니다.
`CraftGO`, `CraftGOModule`, 데이터·Redis·스케줄러·GUI·RESR·연동값의 인터페이스와 공개 타입이 들어 있습니다.
실제 동작은 서버에 설치된 CraftGO-Framework가 하며, 이 JAR만으로는 실행되지 않습니다.

- 전체 가이드: [docs/module-guide.md](docs/module-guide.md)
- AI 코딩 에이전트용 요약: [docs/SKILL-FRAMEWORK.md](docs/SKILL-FRAMEWORK.md)
- CoreServer 쪽에서 도는 Go 모듈은 [CraftGO-CDK](https://github.com/CraftGO-Project/CraftGO-CDK)를 씁니다.

## 쓰기

[릴리스](https://github.com/CraftGO-Project/CraftGO-FrameworkAPI/releases)의 `CraftGO-FrameworkAPI.jar`를 모듈의 `libs/`에 넣습니다.

```kotlin
dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly(files("libs/CraftGO-FrameworkAPI.jar"))
    compileOnly(kotlin("stdlib"))
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
```

**항상 `compileOnly`입니다.** 모듈 JAR에 이 클래스들을 넣으면 서버의 Framework와 겹쳐 모듈이 켜지지 않습니다.
`plugin.yml`에는 `depend: [CraftGO-Framework]`를 적습니다.

## 판

태그 `vN.M.P`에서 **N은 모듈 API 번호**(`FrameworkApi.VERSION`)입니다. `v15.x.x`로 빌드한 모듈은 API 15 이상인 Framework에서 돕니다.
M과 P는 API 번호가 그대로인 문서·주석 수정입니다.

## 고치기

`src/`, `docs/`, `LICENSE`는 CraftGO-Framework 레포에서 복사해 온 사본이라 여기서 직접 고치지 않습니다.
바꾸고 싶은 것이 있으면 이 레포에 이슈나 PR로 제안해 주세요. 받아들이면 Framework에 먼저 넣고 여기로 내보냅니다.

## 라이선스

[CraftGO License](LICENSE): CraftGO에서만 쓸 수 있고, 이것으로 다른 플랫폼이나 생태계를 만들 수 없습니다. 활용한 프로그램의 이름은 `CraftGO-`로 시작해야 합니다. MIT 문구를 바탕으로 했지만 오픈소스 라이선스는 아닙니다.
