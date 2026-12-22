# 모듈 개발 가이드

이 문서 하나만 읽고 CraftGO 모듈을 처음부터 만들 수 있게 쓰였습니다. 사람과 AI(Claude Code 등) 모두를 위한 문서입니다.
기준: **Framework 1.0.0, 모듈 API 15** (`FrameworkApi.VERSION = 15`). 코드와 다르면 코드가 맞고, 이 문서를 고칩니다.

> 처음이면 README.md(문서 지도) → getting-started.md(개발 서버 준비) → architecture.md(구조) → 이 문서 순서로 보세요.
> AI 코딩 에이전트용 요약본은 [SKILL-FRAMEWORK.md](SKILL-FRAMEWORK.md)입니다. 둘이 다르면 이 문서가 맞습니다.
>
> **AI에게:** 새 모듈 레포를 만들 때는 12절의 `CLAUDE.md` 템플릿을 그 레포에 넣으세요.
> 10절의 "아직 없는 API"는 쓰지 말고, 필요하면 사용자에게 알리세요.

## 0. 한눈에

- 모듈 = **CraftGO-Framework에 의존하는 일반 Paper/Folia 플러그인**이고, `CraftGOModule` 인터페이스를 구현합니다.
- Framework는 CoreServer 인증을 마치고 Redis와 DB에 직접 접속한 뒤, 그 연결을 추상화한 API를 모듈에 줍니다.
  모듈은 Redis 주소, DB, 토큰, CoreServer를 **알 필요도, 알아서도 안 됩니다.**
- 모듈의 진짜 시작점은 `onEnable`이 아니라 **`onReady`**입니다.
- 모든 것은 `CraftGO` 객체에서 시작합니다: `CraftGO.register`, `CraftGO.data(module)`, `CraftGO.redis`, `CraftGO.keys`, `CraftGO.scheduler(plugin)`.
- 잃으면 안 되는 데이터는 `CraftGO.data(this)`(MySQL), 잃어도 되는 것과 서버 간 메시지는 `CraftGO.redis`입니다.

## 1. 새 모듈 레포의 파일

```
my-module/
├─ settings.gradle.kts
├─ build.gradle.kts
├─ libs/CraftGO-FrameworkAPI.jar     ← 컴파일용. 레포에 커밋하지 않아도 됨 (아래 참고)
├─ CLAUDE.md                         ← 12절 템플릿
└─ src/main/
   ├─ kotlin/<패키지>/MyModulePlugin.kt
   └─ resources/plugin.yml
```

**API JAR 구하기:** 모듈은 [CraftGO-FrameworkAPI](https://github.com/CraftGO-Project/CraftGO-FrameworkAPI)의 `CraftGO-FrameworkAPI.jar`로 컴파일합니다.
[릴리스](https://github.com/CraftGO-Project/CraftGO-FrameworkAPI/releases)에서 받거나, 맞는 릴리스가 아직 없으면 그 레포에서 `./gradlew build`로 만든 `build/libs/CraftGO-FrameworkAPI.jar`를 `libs/`에 둡니다.
이 JAR에는 이 가이드에 나오는 클래스만 들어 있고, 실제 동작은 서버의 CraftGO-Framework가 합니다. 예전처럼 `CraftGO-Framework.jar`로 컴파일해도 결과는 같습니다.
릴리스 `vN.M.P`의 N이 모듈 API 번호입니다. 서버에 올린 Framework의 API와 같거나 낮은 N을 쓰세요. 더 높은 N으로 컴파일하면 `requiredApi`가 서버의 API보다 커질 수 있습니다.

`settings.gradle.kts`:

```kotlin
rootProject.name = "CraftGO-MyModule"
```

`build.gradle.kts`:

```kotlin
plugins {
    kotlin("jvm") version "2.1.0"                          // Framework와 같은 Kotlin 버전
    kotlin("plugin.serialization") version "2.1.0"         // 데이터 API의 @Serializable 클래스용
}

group = "kr.zepick.craftgo"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly(files("libs/CraftGO-FrameworkAPI.jar"))
    compileOnly(kotlin("stdlib"))      // Kotlin 런타임은 Framework JAR에 들어 있음
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")   // 이것도 Framework JAR에 들어 있음
}

kotlin { jvmToolchain(21) }

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
}
```

- Framework, Paper API, Kotlin stdlib은 **전부 `compileOnly`**입니다. 모듈 JAR에 넣으면(셰이딩) 클래스가 중복 로드되고 Redis 연결이 모듈 수만큼 생깁니다.
- 모듈에 다른 라이브러리가 필요하면 shadow 플러그인으로 넣고 **반드시 relocate**합니다 (Paper의 클래스로더는 부모 우선).
- Kotlin으로 씁니다. Framework API가 Kotlin 람다(`() -> Unit`, `(ByteArray) -> Unit`)를 쓰므로 Java에서는 불편합니다.

`src/main/resources/plugin.yml`:

```yaml
name: CraftGO-MyModule
version: '${version}'
main: kr.zepick.craftgo.mymodule.MyModulePlugin
api-version: '1.21'
folia-supported: true
depend: [CraftGO-Framework]
```

`depend`가 있어야 Framework보다 늦게 로드되고, Framework 없이는 로드되지 않습니다.

## 2. 수명주기

```kotlin
class MyModulePlugin : JavaPlugin(), CraftGOModule {
    override val id = "my-module"        // 짧고 고유한 이름. Redis 키와 CoreServer 표시에 쓰임
    override val version = "1.0.0"
    override val requiredApi = 9         // 빌드할 때의 FrameworkApi.VERSION

    override fun onEnable() = CraftGO.register(this, this)

    override fun onReady() { /* 실제 시작 코드 */ }

    override fun onShutdown() { /* 정리 코드 */ }
}
```

| 시점 | 무엇이 일어나나 | 모듈이 할 일 |
|---|---|---|
| 플러그인 `onEnable` | Framework는 아직 CoreServer를 기다리는 중일 수 있음 | `CraftGO.register(this, this)`만. 이벤트 리스너·명령 등록은 해도 되지만, 그 안에서 Redis를 쓰기 전에 `CraftGO.state == READY`를 확인 |
| Framework가 READY | 인증과 Redis 연결이 끝남 | `onReady()`가 **정확히 한 번**, 글로벌 리전 스레드(Paper에서는 서버 스레드)에서 호출됨. 이미 READY인 뒤에 등록하면 바로 호출됨 |
| 모든 모듈의 `onReady`가 끝남 | Framework가 로그인을 열고 CoreServer에 "플레이어 받을 준비 됨"을 알림 (D44) | `onReady`를 오래 끌지 않기. 끝나야 플레이어가 들어옴 |
| 실행 중 CoreServer가 사라짐 | Redis와 DB는 계속 동작. `CraftGO.isCoreReachable == false`. Framework는 CoreServer에 계속 다시 붙음 (D56) | 아무것도 안 해도 됨. 모듈은 멈추지 않음. DB도 끊기면 Framework가 새 로그인만 막음 |
| 실행 중 Redis가 끊겼다 복구 | 구독은 자동 복구 | 끊긴 동안 놓쳤을 상태는 `redis.onReconnect { }`에서 다시 읽기 |
| 모듈 플러그인 비활성화 / 서버 종료 | 등록이 자동 해제됨 | `onShutdown()`이 호출됨 (`onReady`가 시작된 경우만). 호출한 스레드(보통 서버 스레드)에서 실행 |
| CoreServer가 이 서버를 거부 | Framework가 모든 모듈 플러그인을 비활성화 | 따로 처리할 것 없음 |

- `requiredApi`가 맞지 않으면 `register`가 `IncompatibleModuleException`을 던지고, 메시지에 어느 쪽을 업데이트해야 하는지 나옵니다.
- 같은 `id`를 두 번 등록하면 `IllegalArgumentException`입니다.
- `onReady`나 `onShutdown`에서 예외가 나면 Framework가 로그를 남기고 다른 모듈은 계속 돕니다.
  `onReady`가 예외로 끝난 모듈은 CoreServer에 보내는 모듈 목록(웹패널 서버 카드)에 실리지 않습니다 (D44).

## 3. API 레퍼런스 (API 15)

`requiredApi`에는 **쓰는 기능이 처음 생긴 API 번호 이상**을 적습니다. 보통은 빌드할 때의 `FrameworkApi.VERSION`을 그대로 적으면 됩니다.
Framework는 `requiredApi`가 자기 `VERSION`보다 크거나 `MIN_SUPPORTED`(지금 1)보다 작으면 등록을 거부합니다.

| API | 더해진 것 |
|---|---|
| 1 | `CraftGO`, `CraftGOModule`, `RedisService`(발행·구독, 키, Set), `Keys`, `Scheduler` |
| 2 | 데이터 API: `CraftGO.data` (`PlayerData`, `GlobalData`, `Counter`) |
| 3 | `CraftGO.tracking` (엔티티 위치 보내기) |
| 4 | `RedisService.hashSet`/`hashGetAll`/`hashDelete` |
| 5 | `CraftGO.resr` (RESR 애드온 API) |
| 6 | `CraftGO.gui` (`.cggui` GUI 띄우기·클릭 받기, jar의 `resources/gui/` 자동 등록) |
| 7 | `CraftGO.gui`가 `anvil`·`merchant`·`dialog`도 띄움, `onSubmit`(dialog 답) |
| 8 | `CraftGO.serverGroup`, 데이터 API의 `beforeSave`(저장 직전 훅)·`history`(`PlayerHistory`)·`PlayerData.updateStored`(접속 안 한 플레이어 쓰기) (CraftGO-Docs P16·P17·D84) |
| 9 | GUI 전체 이름 `네임스페이스:gui/id` (CraftGO-Docs D85·D87). 짧게 쓴 id는 `default:gui/`로 읽고, 이벤트의 `gui`는 전체 이름 |
| 10~14 | GUI: 플레이어 인벤토리(10), 버튼·토글(11), 제목 글자 표시(12), 개발자 표로 채우기(13), 한 클릭에 여러 동작(14). 아래 "GUI" |
| 15 | `CraftGO.placeholders`: 글자 안 `{주인.키}` 연동값 (CraftGO-Docs D93). 값은 P&V Core에 등록하고, Framework 글자(GUI 등)가 저절로 바꿈 |

### `CraftGO` (패키지 `kr.zepick.craftgo.framework.paper`)

| 멤버 | 설명 |
|---|---|
| `register(owner: Plugin, module: CraftGOModule)` | 모듈 등록. 보통 `onEnable`에서 `register(this, this)` |
| `unregister(module)` | 수동 해제. 플러그인이 꺼지면 자동으로 되므로 보통 쓸 일 없음 |
| `data(module: CraftGOModule): ModuleData` | 이 모듈의 영구 데이터 이름공간 (MySQL). `module`은 `register`한 객체. 아래 "데이터 API" |
| `tracking: Tracking` | 엔티티 위치를 CoreServer로 매 틱 보내기 (모델·HUD처럼 Core가 그리는 표시용). 아래 "엔티티 위치 보내기" |
| `redis: RedisService` | 모든 모듈이 공유하는 Redis 연결 |
| `keys: Keys` | 키·채널 이름 생성기 |
| `scheduler(owner: Plugin): Scheduler` | Paper/Folia 공용 스케줄러. 플러그인이 꺼지면 작업도 취소됨 |
| `placeholders: Placeholders` (API 15) | 글자 안 `{주인.키}` 연동값. 아래 "연동값" |
| `gui: GuiService` (API 6) | `.cggui`로 정의한 GUI를 이름으로 띄우고 버튼 클릭을 받음. 아래 "GUI" |
| `resr: ResrApi?` (API 5) | RESR 애드온 API: 스크립트가 쓸 액션·조회·이벤트를 더함. RESR이 꺼진 서버에서는 null. 아래 "RESR" |
| `serverId: String` | 이 서버의 이름 (Framework config의 `server-id`) |
| `serverGroup: String?` (API 8) | 이 서버의 CoreServer 그룹 (`coreserver.yml`의 `servers[].group`, 예 `lobby`, `world`). 핸드셰이크 뒤(onReady부터) 알 수 있고, 그룹을 보내지 않는 옛 CoreServer면 null |
| `state: FrameworkState` | `STARTING`, `CONNECTING`, `READY`, `REJECTED`, `STOPPED` |
| `isCoreReachable: Boolean` | CoreServer가 응답하는지. false여도 Redis는 동작할 수 있음 |

Framework가 켜져 있지 않을 때 `CraftGO`의 멤버를 쓰면 `IllegalStateException`("Add 'depend: [CraftGO-Framework]'...")이 납니다.

### `CraftGOModule` (패키지 `kr.zepick.craftgo.framework.core.module`)

`id: String`, `version: String`, `requiredApi: Int`, `onReady()`, `onShutdown()`(기본 구현 있음).
`JavaPlugin`이 `name`을 이미 가지고 있어서 이름 속성은 `id`입니다.

### `RedisService` (패키지 `kr.zepick.craftgo.framework.core.redis`)

| 메서드 | 반환 |
|---|---|
| `publish(channel, payload: ByteArray)` / `publish(channel, text: String)` | `CompletableFuture<Long>` (받은 구독자 수) |
| `subscribe(channel, handler: (ByteArray) -> Unit)` | `Subscription` (`close()`로 해제) |
| `get(key)` | `CompletableFuture<ByteArray?>` |
| `set(key, value: ByteArray)` | `CompletableFuture<Unit>` |
| `delete(vararg keys)` | `CompletableFuture<Long>` |
| `setAdd(key, vararg members: String)` / `setRemove(...)` | `CompletableFuture<Long>` |
| `setMembers(key)` | `CompletableFuture<Set<String>>` |
| `hashSet(key, fields: Map<String, ByteArray>)` (API 4) | `CompletableFuture<Long>` (새로 생긴 필드 수) |
| `hashGetAll(key)` (API 4) | `CompletableFuture<Map<String, ByteArray>>` |
| `hashDelete(key, vararg fields)` (API 4) | `CompletableFuture<Long>` |
| `onReconnect(listener: () -> Unit)` | `Subscription` |
| `isConnected` | `Boolean` |

- 명령(`publish`, `get`, `set`...)은 READY 전에 부르면 **즉시 `IllegalStateException`을 던집니다** (실패한 future가 아니라 예외). `onReady` 이후에 쓰세요.
- `subscribe`와 `onReconnect`는 READY 전에 불러도 되고, 연결되면 적용됩니다.
- 명령은 호출한 스레드를 막지 않습니다. **서버 스레드에서 `.get()`/`.join()`으로 기다리지 마세요.** 결과는 `thenAccept` 등으로 받고, 게임 상태를 만질 때는 스케줄러로 넘깁니다.

### RESR (Framework에 들어 있음, D28)

게임 이벤트를 Redis로 내보내고 밖에서 온 액션을 실행하는 RESR은 Framework 안에서 내장 모듈 `resr`로 돕니다
(`/craftgo status`의 모듈 목록에 보임, `resr.yml`의 `enabled: false`면 꺼짐).
게임 안 이벤트를 밖(스크립트, CoreModule)에서 다루는 것이 RESR의 일이고, 그 쪽 SDK와 프로토콜 문서는 레포 CraftGO-RESR-ScriptSDK에 있습니다.

**애드온 API (API 5, D41):** 모듈이 스크립트에게 자기 기능을 열 때 씁니다. `onReady`에서 `CraftGO.resr`를 받으세요(null이면 이 서버는 RESR이 꺼짐).
패키지 `kr.zepick.craftgo.framework.resr.api`.

| 멤버 | 설명 |
|---|---|
| `registerAction(owner: Plugin, name, handler: (ResrAction) -> Unit)` | 액션 이름 `[A-Z][A-Z0-9_]{0,47}`, 내장 이름(SEND_MESSAGE 등)은 안 됨. 대상 플레이어의 스레드(없으면 전역 틱)에서 RESR의 틱 예산 안에서 실행. `ResrAction(name, player?, payload: Map)` |
| `registerQuery(owner, name, handler: (ResrQuery) -> Any?)` | 반환값(숫자·문자열·불리언·null·리스트·맵)이 답. `ResrQueryError("msg")`를 던지면 `{"ok": false, "error": "msg"}`. `ResrQuery(name, player?, params: Map)` |
| `publish(name, player: Player?, data: Map)` | 이벤트 이름 `[a-z][a-z0-9_.]{0,47}` (예: `stats.change`). 듣는 스크립트가 없으면 아무것도 안 보냄. 어느 스레드에서나 |
| `hasListeners(name)` | 듣는 스크립트가 있는지 (데이터 만들기 전에 확인) |

- 이름이 겹치거나 형식이 틀리면 `IllegalArgumentException`. 예제(`examples/stats`)처럼 등록을 `try`로 감싸 두면 안전합니다.
- 등록은 `owner` 플러그인이 꺼지면 사라집니다. 스크립트는 `s.supports("addon:<플러그인 이름 소문자>")`로 확인합니다.
- 핸들러는 게임 스레드에서 돕니다. 1ms보다 훨씬 짧게, DB·Redis를 기다리지 마세요.
- 스크립트 쪽: Python `player.action("SCORE_ADD", {"amount": 5})`, `player.ask("SCORE")`, `@s.on("stats.change")`. 예제: `examples/stats`.
- `CraftGO.resr.serverId`는 `CraftGO.serverId`와 같습니다.
- 모듈이 만든 **Bukkit 이벤트**(`callEvent`)도 스크립트가 받을 수 있습니다. 운영자가 `resr.yml`의 `events.allow`에 그 패키지를 더하면
  스크립트가 전체 클래스 이름으로 구독합니다 (D42, 예: `examples/stats`의 `ScoreChangedEvent`). 스크립트에 열 이벤트가 몇 개뿐이면 `publish`가 더 가볍습니다.

### 데이터 API (패키지 `kr.zepick.craftgo.framework.core.data`)

`val data = CraftGO.data(this)`로 얻는 `ModuleData`에서 이름을 붙여 세 종류를 선언합니다. 이름은 모듈 안에서 고유하고 `[a-z0-9_-]{1,64}`입니다.
값은 kotlinx.serialization `@Serializable` 클래스이고 JSON으로 저장됩니다. 키는 1~191자, 값 하나는 JSON 1 MiB까지입니다.

| 선언 | 용도 | 읽기 | 쓰기 |
|---|---|---|---|
| `data.player(name, T.serializer()) { 기본값 }` → `PlayerData<T>` | 플레이어별 문서 (통계, 인벤토리, 진행도) | 동기, 메모리 | 메모리에 즉시, 저장은 Framework가 |
| `data.global(name, T.serializer())` → `GlobalData<T>` | 모든 서버가 같이 보는 키-문서 (길드, 상점, 설정) | 비동기 | 비동기, `update`는 원자적 |
| `data.counter(name)` → `Counter` | 여러 서버가 동시에 올리는 정수 (전체 처치 수, 순위) | 비동기 | 비동기, `add`는 원자적 |
| `data.history(name)` → `PlayerHistory` (API 8) | 플레이어별로 쌓이는 기록 (인벤토리 스냅샷, 거래 기록) | 비동기 | 비동기, 추가만 (지우기·메모 바꾸기 가능) |

**`PlayerData<T>`** (`paper.data`의 확장 함수로 `UUID` 대신 `Player`도 받음: `import kr.zepick.craftgo.framework.paper.data.get` 등)

| 메서드 | 설명 |
|---|---|
| `profile[player]` / `get(uuid)` | 현재 값. 이 서버에 로드돼 있지 않으면 `DataNotLoadedException`. 어느 스레드에서나 됨 |
| `getOrNull`, `isLoaded` | 로드 여부와 함께 |
| `update(player) { it.copy(...) }` | 원자적으로 바꾸고 바뀐 값을 반환. 람다는 플레이어 락 안에서 돎: **짧고 부수효과 없이** |
| `set(player, value)` | 통째로 교체 |
| `saveNow(player)` | 바로 DB에 커밋 (`CompletableFuture<Unit>`). 거래 직후처럼 잃으면 안 될 때 |
| `readStored(uuid)` | 이 서버에 없는 플레이어의 저장된 값 (읽기 전용, `CompletableFuture<T?>`) |
| `updateStored(uuid) { it.copy(...) }` (API 8) | **접속하지 않은** 플레이어의 저장된 값을 바꿈 (`CompletableFuture<T>`). 잠깐 그 플레이어의 리스를 잡으므로 다른 서버와 엇갈리지 않음. 람다는 `CraftGO-DB` 스레드에서 돎. 이 서버에 있으면 `update` + `saveNow`와 같고, 다른 서버에 있으면(또는 여기서 퇴장 저장 중이면) `PlayerOnlineException` → 그 서버에 부탁 |
| `isWritable(player)` | 지금 쓸 수 있는지 (서버 이동 중이면 false) |

- **선언은 `onReady` 안에서.** 서버가 켜진 채 모듈이 설치돼 늦게 불려도 됩니다: 이미 접속한 플레이어 값은 Framework가 그 자리에서 불러옵니다(못 불러오면 `IllegalStateException`으로 모듈이 빠짐). `onReady` 밖(명령·이벤트 안)에서 선언하지 않습니다. (`global`, `counter`는 언제든.)
- **`PlayerJoinEvent`부터 `PlayerQuitEvent` 처리 끝까지 `profile[player]`는 항상 됩니다.** Framework가 로그인 전에 불러오고, 불러오지 못하면 접속을 거부합니다.
- 저장된 적 없는 플레이어는 기본값으로 시작하고, 바뀌기 전에는 저장하지 않습니다.
- 자동 저장은 30초마다, 퇴장할 때, 서버를 끌 때. 서버가 죽으면 마지막 30초치를 잃을 수 있습니다 → 중요하면 `saveNow`.
- `update`/`set`은 값이 1 MiB를 넘으면 `DataTooLargeException`(반영 안 됨).

**`GlobalData<T>`**: `get(key)`, `set(key, value)`, `delete(key)`, `update(key) { old -> new }`(충돌하면 람다가 여러 번 불림 → 순수하게, `null` 반환은 삭제, 8번 연속 충돌이면 `DataConflictException`), `keys(prefix, limit)`, `observe { change -> }`(어느 서버에서든 값이 바뀌면 `CraftGO-Redis` 스레드에서 호출, `change.key == null`이면 "전부 다시 읽기"). 전부 `CompletableFuture`.

**`ModuleData.beforeSave { uuid -> }`** (API 8, P16): 이 서버가 그 플레이어의 PlayerData를 저장하기 **직전**에 불립니다 — 30초 자동 저장, 퇴장, 다른 서버로 옮기는 순간.
**그 플레이어의 스레드**(Folia면 엔티티 스레드)에서 돌므로 인벤토리 같은 게임 상태를 읽어 `update`로 담으면 됩니다.
서버를 옮길 때는 이미 다른 쓰기가 막혀 있고(`isWritable == false`) 훅의 `update`만 그 저장에 들어갑니다. 저장은 훅을 최대 1초 기다리고 그때까지 담긴 값으로 저장합니다.
모듈마다 하나(다시 부르면 바뀜)이고, `saveNow` 때는 불리지 않습니다. 플러그인이 꺼지면 자동으로 빠집니다.

**`PlayerHistory`** (API 8, P17): 테이블 `cg_player_history`. 어느 서버에서나 누구의 기록이든 씁니다. 전부 `CompletableFuture`.

| 메서드 | 설명 |
|---|---|
| `append(uuid, HistoryRecord(tag, reason, summary, body, note))` | 기록 추가, 새 id(시간 순으로 커짐). `tag` 0~64자(예: 서버 그룹), `reason` 1~32자, `summary: Map<String, Long>`(비교·검색용 작은 숫자들), `body: String`(보통 JSON, gzip해 4 MiB까지), `note` 512자까지 |
| `list(uuid, tag = null, beforeId = null, limit = 50)` | 최신 먼저, `body`는 null. `beforeId`로 이전 쪽 넘기기, limit 1~1000 |
| `read(id)` | 기록 하나(`body` 포함) 또는 null |
| `since(atMs, tag = null, afterId = null, limit = 1000)` | 모든 플레이어의 그 시각(DB 시계) 이후 기록, 오래된 것 먼저, `body` 없음 |
| `players(afterPlayer = null, limit = 1000)` | 기록이 있는 플레이어 목록(정리 작업용) |
| `delete(ids)`, `setNote(id, note)` | 지우기(지운 수), 메모 바꾸기 |

`HistoryEntry`: `id`, `player`, `tag`, `reason`, `atMs`(DB 시계 ms), `server`(쓴 서버), `summary`, `note`, `body`.

**`Counter`**: `get(key)`(없으면 0), `add(key, delta)`(원자적, 새 값), `set(key, value)`, `top(limit)`(값 내림차순 `List<Pair<String, Long>>`, limit ≤ 1000). 전부 `CompletableFuture`.

- `GlobalData`/`Counter`의 메서드를 READY 전에 부르면 즉시 `IllegalStateException`.
- 모든 future는 `CraftGO-DB` 스레드에서 끝납니다. **게임 상태를 만지려면 스케줄러로 넘기세요.**

### 엔티티 위치 보내기 (패키지 `kr.zepick.craftgo.framework.paper.tracking`)

모델(MotionEngine)이나 머리 위 HUD처럼 **CoreServer가 계산해 Gate로 보내는 표시**는 엔티티가 어디 있고 누가 보는지 알아야 합니다.
모듈이 엔티티를 고르면 Framework가 그 위치·월드·보는 플레이어를 매 틱 Core로 보냅니다.

| 멤버 | 설명 |
|---|---|
| `CraftGO.tracking.track(this, entity)` → `TrackedEntity` | 보내기 시작. 어느 스레드든. 같은 모듈·엔티티는 같은 핸들. 서버당 2000개까지(넘으면 `IllegalStateException`) |
| `CraftGO.tracking.tracked(this)` | 이 모듈이 보내는 엔티티 핸들 목록 |
| `handle.close()` / `handle.isOpen` / `handle.entityId` | 그만 보내기. 엔티티가 사라지면 저절로 닫힘. 모듈이 꺼지면 전부 닫힘 |

엔티티 읽기는 Framework가 그 엔티티의 스케줄러에서 하므로 Folia에서도 안전합니다. Core 쪽에서 받는 것은 CoreServer와 CoreModule이 다룹니다.
**플레이어는 Framework가 항상 보냅니다** (D29: SkillEngine이 판정과 "누가 보는지"에 씀). 모듈이 플레이어를 따로 `track`할 필요는 없고, 해도 같은 스트림에 한 번만 실립니다. 2000개 한도에 플레이어도 셉니다.

### 짝 CoreModule과 주고받기 (Redis 채널)

CoreServer 쪽(Go)에서 도는 **CoreModule**과 짝을 이루는 Framework 모듈(예: SkillEngine ↔ CraftGO-Skill)은 Redis 채널로 주고받습니다.
Framework에는 CoreServer나 CoreModule을 직접 부르는 API가 없습니다 (10절).

- **발행은 자기 이름 아래에만.** Framework 모듈은 `CraftGO.keys.of(id, ...)`/`shared(id, ...)`, CoreModule은 `m.Publish("craftgo:<자기 이름>:...")`
  (CDK, 즉 CoreModule용 Go 패키지는 다른 접두어를 거부하고, 모든 게임 서버의 Redis에 보냅니다).
- **상대 채널은 구독만.** 상대 이름으로 같은 키 생성기를 씁니다: `CraftGO.redis.subscribe(CraftGO.keys.of("skillengine", "apply")) { ... }`
  → `craftgo:skillengine:<server-id>:apply`. 한 서버에만 갈 메시지는 CoreModule이 채널에 서버 id를 넣습니다.
- 채널 이름과 메시지 형식(보통 JSON)은 두 모듈이 정하고 **양쪽 README에 적습니다**. 실제 예: CraftGO-Docs `specs/skillcore.md`
  (SkillEngine → `craftgo:skillengine:<server_id>:apply`, Skill → `craftgo:skill:*shared*:applied`, 켜져 있음 알림 `craftgo:skill:*shared*:hello`).
- 상대는 꺼져 있을 수 있습니다. 메시지는 Redis 발행이라 그때 받는 쪽이 없으면 사라집니다. 꼭 전달돼야 하는 것은 데이터 API에 두고 알림만 채널로 보냅니다.

### `Keys` (패키지 `kr.zepick.craftgo.framework.core`)

| 메서드 | 결과 |
|---|---|
| `keys.of(id, "a", "b")` | `craftgo:<id>:<server-id>:a:b` (이 서버 전용) |
| `keys.shared(id, "a")` | `craftgo:<id>:*shared*:a` (모든 서버가 같은 이름) |

모든 Redis 키와 채널 이름은 이것으로 만듭니다. 첫 인자는 자기 모듈의 `id`입니다.

### GUI (패키지 `kr.zepick.craftgo.framework.gui`, API 6, CraftGO-Docs D62)

**기획자는 웹패널(ContentCore의 GUI 탭)이나 `.cggui` 파일로 GUI를 그리고, 코드는 GUI 이름과 버튼 이름만 씁니다.** 칸을 옮겨도 코드는 그대로입니다.
정의 파일 규격은 CraftGO-Docs `specs/gui-core.md` 3·4절, IDE 자동완성은 파일 첫 줄에
`# yaml-language-server: $schema=https://raw.githubusercontent.com/CraftGO-Project/CraftGO-ContentCore/main/schema/cggui.schema.json`.

```yaml
# src/main/resources/gui/shop.cggui  — CraftGO.register가 자동으로 등록 (하위 폴더 가능, id 생략 시 파일 이름)
format: craftgo-gui/1
id: score.shop                     # 모듈 GUI는 <모듈 id>.<이름> 권장
title: "<gold>상점 <gray>({page}/{pages})"
layout:
  - "#########"
  - "#@@@@@@@#"
  - "#<##X##>#"
items:
  "#": { material: GRAY_STAINED_GLASS_PANE, tooltip: false }
  "@": { list: true }                                   # 코드가 넘긴 목록으로 채움
  "<": { material: ARROW, name: "이전", action: prev_page }
  ">": { material: ARROW, name: "다음", action: next_page }
  X:   { material: BARRIER, name: "<red>닫기", action: close }
```

```kotlin
override fun onReady() {
    CraftGO.gui.onClick(this, "score.shop") { e ->            // 플레이어 스레드에서 돎
        val item = e.data ?: return@onClick                   // 목록 항목의 data
        e.player.sendMessage("고른 것: $item (${e.click})")
    }
}
fun open(player: Player) {
    val list = listOf(GuiItem(material = "DIAMOND", name = "<aqua>보석", button = "buy", data = "gem"))
    CraftGO.gui.show(player, "score.shop", mapOf("price" to "100"), list)   // 아무 스레드에서 불러도 됨
}
```

| 멤버 | 설명 |
|---|---|
| `show(player, id, vars = emptyMap(), list = null): GuiSession` | 연다(다음 틱, 그 플레이어 스레드). 정의가 없으면 `GuiNotFoundException`. 모든 `type`을 엽니다(`anvil`·`merchant`·`dialog`는 API 7부터) |
| `onClick(owner, id, button = null) { e: GuiClickEvent -> }` | 클릭. 칸 클릭은 항상 취소된 뒤 오므로 아이템이 움직이지 않습니다(`input: true` 칸 제외). `button` null이면 그 GUI의 모든 칸 |
| `onSubmit(owner, id, button = null) { e: GuiSubmitEvent -> }` | `dialog`의 버튼 (API 7). `e.values`: 입력 `key` → 값(`text`·`option`은 String, `bool`은 Boolean, `range`는 Double) |
| `onClose(owner, id) { e: GuiCloseEvent -> }` | 닫힘. `reason`: `PLAYER`, `REPLACED`, `PLUGIN`, `DISCONNECT`. `inputItems`는 이 뒤에 플레이어에게 돌려줌 |
| `onChange(owner) { id -> }` | 정의가 바뀜 (Framework 스레드) |
| `session(player)` / `close(player)` / `exists(id)` / `ids()` | |
| `contentItems(owner) { id, player -> ItemStack? }` | `content: <아이템 ID>` 칸을 그리는 쪽 (ContentCore 짝 플러그인이 등록) |

`GuiClickEvent`: `session`, `player`, `gui`, `button`, `slot`, `char`(레이아웃 글자), `click`(`GuiClick.LEFT`·`RIGHT`·`SHIFT_LEFT`·`SHIFT_RIGHT`·`MIDDLE`·`NUMBER_KEY`·`DROP`·`CONTROL_DROP`·`DOUBLE_CLICK`·`SWAP_OFFHAND`), `hotbar`, `item`, `listIndex`, `data`, `text`(anvil: 입력칸 글자, 앞뒤 공백 제거·`max_length`에서 자름), `tradeIndex`(merchant: `merchant.trades` 번호), `area`(API 10, `GuiArea.GUI`·`PLAYER`: 창 아래 플레이어 인벤 36칸이면 `PLAYER`), `playerSlot`(API 10, 그 칸의 플레이어 인벤 번호: 0-8 핫바, 9-35 인벤), `toggled`(API 11, 토글 버튼의 바뀐 상태, 아니면 null).

**플레이어 인벤토리 영역 (API 10, `player_inventory`, chest·dispenser·hopper):**
- `use: true` + `layout`(4줄 × 9: 인벤 3줄, 마지막 줄 핫바, 글자는 `items`에서): 그 36칸도 GUI 칸입니다. `slot`은 창 칸 수 + 0..35(창의 raw 칸 번호와 같음)라 `setSlot`·`list` 칸도 그대로 씁니다. 진짜 인벤은 **바뀌지 않고** 패킷으로 그 칸에 GUI 아이템만 보여 주며, 닫으면 원래 아이템을 다시 보냅니다(튕김·서버 꺼짐에도 잃는 것 없음). 열려 있는 동안 아이템 줍기는 막히고, `input` 칸은 그 영역에 둘 수 없습니다. 그동안 `e.item`은 플레이어에게 보이는 GUI 아이템입니다.
- `use: false`(기본): 플레이어 아이템이 보입니다. `clicks: true`면 자기 아이템 클릭도 `onClick`으로 옵니다(`area = PLAYER`, `button`·`char` null, `item` = 그 아이템, 취소하지 않음). `move: false`면 열려 있는 동안 자기 아이템을 못 움직입니다(넣는 칸으로 넣기도 막힘).
- 진짜로 인벤을 비웠다가 돌려줘야 하는 일(저장·복원)은 GUI가 아니라 InventoryCore 몫입니다.

**제목 글자 표시 (API 12, `texts`):** 창 안팎 아무 곳에 글자·연동값·플레이어 얼굴·박스를 놓습니다. 
`texts: [{text|head, x, y, color, font, align, chars, box: {image | color, border, w, h, x, y}}]` (x·y는 창 왼쪽 위 기준 px, 제목 줄은 (8, 6)). 
ContentCore가 높이별 글자 그림(`gui:background` 글리프)을 만들어 정의에 `glyphs.texts`·`glyphs.sets`로 실어 보내고, Framework가 열 때 연동값을 넣어 공백 글리프로 위치를 옮겨 제목에 그립니다(리소스팩에 그림이 들어가기 전에는 그리지 않음). 
그림이 없는 글자는 빠지므로 연동값에 쓸 한글은 `chars`나 vars 기본값에 적어 둡니다. `head`는 1.21.9+ 플레이어 얼굴 텍스트(리소스팩 없이 보임, 높이는 제목 줄 고정). 글자 색은 요소의 `color`(#RRGGBB)이고 `&` 코드는 `texts`에서 쓰지 않습니다. 
제목에 바로 `<head:{player}>`(MiniMessage)를 써도 얼굴이 나옵니다.

**버튼 (API 11, 패널 편집기가 "기능이 정해진 버튼"을 놓으며 적는 칸):**
- `kind`: 편집기가 놓은 버튼 종류(`button`, `toggle`, `list`, `next_page`, `prev_page`, `close`, `back`, `deco`, `input`). 게임은 이 값이 아니라 아래 `clicks`·`toggle`·`list`·`input`으로 움직입니다.
- `clicks: {left, right, shift_left, shift_right}`: 클릭마다 하는 일. `event`(그 `button` 이름으로 `onClick`·`gui_click`), `player:<명령>`(그 플레이어가 친 것처럼), `console:<명령>`(콘솔), 또는 기본 동작(`close`, `back`, `refresh`, `next_page`, `prev_page`, `open:<id>`). 명령의 `{player}` 등 변수는 바뀐 뒤 실행되고, 패널 미리보기에서는 명령을 실행하지 않습니다. 적지 않은 클릭은 아무것도 하지 않습니다. `clicks`가 없으면 예전처럼 모든 클릭이 `onClick`으로 오고 `action`이 돕니다.
  API 14부터 한 클릭에 여러 동작을 목록으로 적으면 순서대로 합니다: `left: [event, "console:give {player} diamond 1", close]`(16개까지). 코드에서는 `GuiItem.clickSteps`(여러 개일 때만 채워짐)나 `GuiItem.steps()`로 읽고, `clicks`에는 각 클릭의 첫 동작이 남습니다. 최상위 `logic`(노드 그래프)은 ContentCore가 `gui_click`을 받아 실행하는 것이라 Framework는 목록인지만 봅니다.
- `toggle: {start, look}`: 누를 때마다 켜짐·꺼짐이 바뀌는 버튼. `look`은 켜졌을 때 모습(적은 필드만 바뀜: `material`, `amount`, `name`, `lore`, `glow`, `model`, `custom_model_data`, `head`, `content`), `start`는 처음 상태. 바뀐 상태는 `e.toggled`(`gui_click`의 `toggled`)로 옵니다. 상태는 그 창이 열려 있는 동안만 기억합니다. (YAML에서 `on`·`yes`는 참/거짓으로 읽힐 수 있어 키 이름을 `look`으로 했습니다.)
- `fill: {from, sort, category}`: `list` 칸을 채울 데이터 원본(예 `shop:furniture`), 정렬(`added` 넣은 순 · `name` 가나다 · `category` 카테고리별), 한 카테고리만 쓸 때 `category`. 그 밖의 원본은 Framework가 검사·보관만 하고, 실제로 채우는 건 그 원본을 가진 모듈(나중의 상점 모듈)이 `setList`/`UPDATE_GUI list`로 합니다. 쪽 넘김과 `{page}`·`{pages}`는 `list` 칸 기준입니다.
- **개발자 표로 채우기 (API 13):** `fill.from: data:<모듈>/<이름>`이면 Framework가 그 모듈의 공유 데이터(`CraftGO.data(this).global("<이름>", …)`, 웹패널 DB 조회의 global)를 최대 1000행 읽어 창을 열 때 스스로 채웁니다. 코드 할 일은 값 저장뿐이고, 코드가 `setList`/`UPDATE_GUI list`를 주면 그 창에선 코드 목록이 이깁니다. `refresh` 버튼이면 다시 읽습니다.
  `fill.columns: {item, content, name, lore, amount, category, value}`에 각 행 JSON의 필드 이름(점으로 안쪽 필드, `@key`는 행 키)을 적습니다. 비우면 같은 이름 필드(`item`은 `material`도), `value`(클릭 이벤트 `data`로 오는 값)는 행 키. `lore`는 배열 또는 줄바꿈 글자, 재료도 콘텐츠도 없으면 `PAPER`. `added` 정렬은 키 순서입니다.
`GuiSession`: `id`, `sessionId`, `page`(바꾸면 다시 그림), `setVars(map)`, `setItem(char: String, item)`, `setSlot(slot, item)`, `setList(items)`, `inputItems()`, `close()`. 어느 스레드에서 불러도 그 플레이어 스레드에서 적용됩니다.
`GuiItem`(`...framework.gui.GuiItem`)은 `.cggui` 아이템과 같은 필드(`material`, `amount`, `name`, `lore`, `glow`, `tooltip`, `model`, `customModelData`, `head`, `button`, `action`, `data`, `content`)이고, 이미 만든 아이템은 `GuiItems.of(stack, button, data)`.

- **이름 (API 9, D85·D87):** GUI의 전체 이름은 `네임스페이스:gui/id`(`[a-z0-9_]`, 예 `default:gui/shop`)이고, 모듈 jar식 `<모듈 id>.<이름>`은 네임스페이스 없이 그대로입니다. `shop`, `gui/shop`, `default:shop`도 `default:gui/shop`과 같습니다(`ns:mob/x`처럼 다른 종류는 거부). `show`·`onClick`에는 어느 형식을 적어도 되지만, 이벤트의 `e.gui`·`session.id`는 늘 전체 이름이므로 비교할 때는 핸들러를 id로 등록하는 쪽을 쓰세요. `content:` 아이템은 `[네임스페이스:][종류/]id`를 받습니다(ContentCore가 보낸 정의에는 `ns:item/id`).
- 우선순위: ContentCore(패널에서 고친 본) > 모듈 jar 본. ContentCore가 없거나 꺼져 있어도 jar 본과 마지막으로 받은 본(`plugins/CraftGO-Framework/gui-cache/`)으로 돕니다.
- 같은 id를 두 플러그인이 가져오면 먼저 등록한 쪽만 쓰고 경고합니다. 검사에 실패한 파일은 로그(파일·이유)를 남기고 건너뜁니다.
- 기본 동작 `action`: `close`, `back`(이전 GUI), `refresh`, `next_page`, `prev_page`, `open:<id>`, `player_command:<명령>`(그 플레이어 권한). `{player}`, `{page}`, `{pages}`는 늘 있는 변수.
- 표시 아이템에는 `craftgo:gui` 표시가 붙어, 창 밖으로 새면 지웁니다. 클릭은 플레이어당 50ms에 한 번(`config.yml`의 `gui.click-cooldown-ms`, 적지 않으면 50).
- 종류별 (API 7):
  - `anvil`: 칸 0·1·2(왼쪽·오른쪽·결과)를 누르면 `onClick`에 `text`가 같이 옵니다. 아이템은 들어가지도 나가지도 않고 경험치도 쓰지 않습니다. 글자를 칠 때마다 오는 이벤트는 없습니다.
  - `merchant`: 거래를 고르면 `click = SELECT`(`slot` -1, `tradeIndex`), 결과 칸을 누르면 `click = TAKE`. `vanilla: false`면 결과는 항상 막히고(결제는 그 이벤트를 받은 코드가), `true`면 바닐라처럼 교환됩니다.
  - `dialog`: 버튼을 누르면 `onSubmit`(+ 그 버튼의 `action`). Esc로 닫으면 아무것도 오지 않고, 다음 GUI가 열리거나 나갈 때 `onClose`(`REPLACED`·`DISCONNECT`)가 옵니다. `setVars`는 대화창을 다시 띄웁니다.
- 스크립트(RESR)에서는 액션 `OPEN_GUI {gui, vars?, list?, page?}`, `UPDATE_GUI {gui, session?, vars?, set?, list?, page?}`, `CLOSE_GUI {gui?}`, 조회 `GUI_LIST`, 이벤트 `gui_click`·`gui_submit`·`gui_close` (capability `gui`). `gui_click`에는 API 10부터 `area`(`gui`|`player`)·`player_slot`, API 11부터 토글 버튼이면 `toggled`도 실립니다.

### 연동값 `{주인.키}` (패키지 `kr.zepick.craftgo.framework.paper.text`, API 15, CraftGO-Docs D93)

다른 곳(GUI·태그·HUD·채팅)에 보여 줄 값은 **P&V Core에 등록**합니다(CraftGO-PnVCore README, `PV.placeholders`). Framework는 값을 갖지 않고, 글자 안의 `{이름}`을 등록된 해석기(P&V가 하나 등록함)에 물어 바꾸기만 합니다.

| 멤버 | 설명 |
|---|---|
| `CraftGO.placeholders.apply(player: Player?, text)` | `{player}`, `{server}`, `{mmo.level}` 같은 이름을 바꾼 글자. 모르는 이름은 그대로 둠(오타가 보이게) |
| `CraftGO.placeholders.resolve(player, name)` | 이름 하나의 값, 모르면 null |
| `CraftGO.placeholders.register(owner, PlaceholderResolver)` | 해석기 등록(보통 P&V만). `(player, name) -> String?`, 어느 스레드에서나 빨리 답할 것. owner가 꺼지면 빠짐 |

- 이름 규칙: `<주인>.<키>`(소문자·숫자·`_`, `.`으로 조각, 64자까지). 주인은 등록한 모듈 이름. 점 없는 이름은 `{player}`, `{server}`와 GUI의 `{page}`·`{pages}`·`vars`뿐.
- GUI 제목·이름·설명·제목 글자 표시(`texts`)의 `{…}`는 `vars` → 해석기 순으로 바뀝니다. 코드 할 일 없음.
- RESR 액션 `SEND_MESSAGE`·`SEND_ACTIONBAR`를 한 플레이어에게 보낼 때도 `{…}`를 그 플레이어 값으로 바꿉니다(스크립트·ContentCore 노드 메시지).
- 모듈이 자기 해석기를 등록하지 말고 P&V에 값을 등록하세요: 그래야 Go·스크립트·바깥 PAPI 플러그인과 편집기 "연동값" 목록에도 나옵니다.

### 권한 (CraftGO-Docs D94, Framework API 변화 없음)

권한은 PermCore가 한 곳에서 정하고, 짝 `CraftGO-Perm`이 모든 마크 서버에서 Bukkit 판정을 그 결과로 바꿉니다. 모듈은 **권한을 따로 저장하지 않습니다.**

```kotlin
if (!player.hasPermission("score.reset")) { player.sendMessage("권한이 없습니다"); return }   // 와일드카드(score.*, *)도 Perm이 처리
```

```yaml
# plugin.yml: 여기 적은 노드는 웹패널 "권한" 탭 목록에 설명과 함께 나옵니다
permissions:
  score.reset: { description: 점수 초기화, default: op }
```

- 그룹·주 그룹·접두사(메타)가 필요하면 RESR 조회(`PERM_GROUPS`, `PERM_PRIMARY`, `PERM_META`)나 짝 CoreModule에서 `perm.user`를 씁니다(PermCore README "공개 API").
- 권한을 주고 빼는 것은 Perm에 부탁합니다: CoreModule `perm.group.add`·`perm.node.set`, 또는 RESR 액션 `PERM_GROUP_ADD`.

### `Scheduler` (패키지 `kr.zepick.craftgo.framework.paper.scheduler`)

작업이 **무엇을 만지는지**로 고릅니다. Paper에서는 앞의 셋이 모두 서버 스레드라 같은 코드가 Folia에서도 맞게 동작합니다.

| 메서드 | 쓰는 곳 |
|---|---|
| `global {}` / `globalLater(ticks) {}` / `globalTimer(delay, period) {}` | 장소와 무관한 작업 (브로드캐스트, 명령, 콘솔) |
| `at(location) {}` / `atLater(location, ticks) {}` | 그 위치의 블록·청크 |
| `on(entity, retired) {}` / `onLater(entity, ticks, retired) {}` | 그 엔티티·플레이어. `retired`는 엔티티가 사라졌을 때 대신 실행 |
| `async {}` / `asyncLater(Duration) {}` / `asyncTimer(Duration, Duration) {}` | 게임 상태를 만지지 않는 작업 |

모두 `TaskHandle`(`cancel()`)을 돌려줍니다. Bukkit의 `BukkitScheduler`(`runTask` 등)는 Folia에서 동작하지 않으므로 **쓰지 않습니다.**

## 4. 스레드 규칙

| 코드가 도는 곳 | Bukkit API를 직접 써도 되나 |
|---|---|
| `onReady` | 예 (글로벌 리전). 단 Folia에서 특정 플레이어·블록은 `on`/`at`으로 넘김 |
| Redis 구독 핸들러, `onReconnect` | **아니요.** Framework의 단일 스레드(`CraftGO-Redis`). 도착 순서대로 하나씩 실행되므로 짧게 끝내고, 게임 작업은 스케줄러로 넘김 |
| `CompletableFuture`의 `thenAccept` 등 | **아니요.** Redis 클라이언트 스레드나 `CraftGO-DB` 스레드. 스케줄러로 넘김 |
| `PlayerData.get`/`update` | 어느 스레드에서나 부를 수 있음 (값만 다루고 Bukkit을 만지지 않으므로) |
| 이벤트 리스너 | 예 (그 이벤트의 스레드) |

## 5. 예제: 서버 간 공지 모듈

`/notice <메시지>`를 어느 서버에서 치든 모든 서버의 플레이어에게 보이고, 공지 기록을 Redis Set에 남깁니다.

```kotlin
package kr.zepick.craftgo.notice

import kr.zepick.craftgo.framework.core.FrameworkState
import kr.zepick.craftgo.framework.core.module.CraftGOModule
import kr.zepick.craftgo.framework.core.redis.Subscription
import kr.zepick.craftgo.framework.paper.CraftGO
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.plugin.java.JavaPlugin

class NoticePlugin : JavaPlugin(), CraftGOModule {
    override val id = "notice"
    override val version = "1.0.0"
    override val requiredApi = 5

    private val scheduler by lazy { CraftGO.scheduler(this) }
    private var subscription: Subscription? = null

    // 모든 서버가 같은 채널을 써야 하므로 shared
    private val channel get() = CraftGO.keys.shared(id, "broadcast")
    private val history get() = CraftGO.keys.shared(id, "history")

    override fun onEnable() = CraftGO.register(this, this)

    override fun onReady() {
        subscription = CraftGO.redis.subscribe(channel) { bytes ->
            // 여기는 CraftGO-Redis 스레드: Bukkit API를 직접 만지지 않는다
            val text = String(bytes, Charsets.UTF_8)
            scheduler.global { Bukkit.broadcast(Component.text("[공지] $text")) }
        }
        logger.info("notice module ready on ${CraftGO.serverId}")
    }

    override fun onShutdown() {
        subscription?.close()
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        if (args.isEmpty()) return false
        if (CraftGO.state != FrameworkState.READY) {
            sender.sendMessage("CraftGO가 아직 준비되지 않았습니다.")
            return true
        }
        val text = args.joinToString(" ")
        CraftGO.redis.publish(channel, text)
        CraftGO.redis.setAdd(history, "${System.currentTimeMillis()}|${CraftGO.serverId}|$text")
        return true
    }
}
```

`plugin.yml`에 추가:

```yaml
commands:
  notice:
    usage: /notice <메시지>
    permission: craftgo.notice
permissions:
  craftgo.notice:
    default: op
```

이 예제는 문서용이며 빌드로 검증하지 않았습니다. API 이름과 시그니처는 Framework 1.0.0 코드에서 확인했습니다.

## 6. 데이터 고르기와 예제: 점수 모듈

| 데이터 | 쓸 것 |
|---|---|
| 플레이어 한 명의 것 (스킬, 퀘스트 진행, 통계) | `PlayerData` |
| 서버 공용 문서 (길드, 상점, 공지 설정) | `GlobalData` |
| 여러 서버가 동시에 올리는 숫자 (누적 처치, 순위) | `Counter` |
| 잃어도 되는 것 (최근 위치, 쿨다운, 서버 간 메시지) | `CraftGO.redis` |

- 필드를 추가할 때는 **기본값과 함께** (`val title: String? = null`). 필드 이름 바꾸기·타입 바꾸기는 하지 않습니다 (옛 값을 못 읽어 그 플레이어의 접속이 거부됩니다).
- 다른 서버에 있는 플레이어의 데이터는 `readStored`로 읽기만 합니다.

**서버를 옮길 때:** PlayerData는 Framework가 옮겨 줍니다. 한 플레이어의 데이터는 언제나 한 서버만 씁니다(리스).
플레이어가 다른 서버로 가는 순간(보통 1초 미만) 이전 서버에서는 쓰기가 `PlayerTransferringException`으로 거부되고, **그 쓰기는 반영되지 않습니다.**
보상처럼 꼭 줘야 하는 쓰기는 `isWritable`을 먼저 보거나 예외를 잡아 다음 접속 때 주도록 합니다. 읽기는 퇴장할 때까지 마지막 값을 돌려줍니다.
서버가 꺼지거나 죽으면 CoreServer가 플레이어를 같은 그룹의 다른 서버로 옮기고, 데이터는 마지막 저장 시점에서 이어집니다.

`/score`, `/score add <n>`, `/score top`, `/score motd <글>`. 아래는 Framework 레포 `examples/stats`의 코드 그대로이고, 실제로 빌드되며 devenv에서 서버에 올려 자동 점검합니다.
점수를 스크립트에 여는 RESR 애드온(`SCORE`, `SCORE_ADD`, `stats.change`)과, 다른 플러그인·스크립트가 들을 수 있는 Bukkit 이벤트 `ScoreChangedEvent`도 들어 있습니다.
`observe` 콜백은 `CraftGO-Redis` 스레드, `thenAccept`는 `CraftGO-DB` 스레드에서 돌기 때문에 방송과 메시지는 `scheduler.global`로 넘깁니다 (4절).

`StatsPlugin.kt`:

```kotlin
package kr.zepick.craftgo.stats

import kotlinx.serialization.Serializable
import kr.zepick.craftgo.framework.core.data.Counter
import kr.zepick.craftgo.framework.core.data.GlobalData
import kr.zepick.craftgo.framework.core.data.PlayerData
import kr.zepick.craftgo.framework.core.data.PlayerTransferringException
import kr.zepick.craftgo.framework.core.module.CraftGOModule
import kr.zepick.craftgo.framework.core.redis.Subscription
import kr.zepick.craftgo.framework.paper.CraftGO
import kr.zepick.craftgo.framework.paper.data.get
import kr.zepick.craftgo.framework.paper.data.update
import kr.zepick.craftgo.framework.resr.api.ResrQueryError
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

@Serializable
data class Profile(val score: Long = 0, val earned: Long = 0)

@Serializable
data class Motd(val text: String, val by: String)

class StatsPlugin : JavaPlugin(), CraftGOModule {
    override val id = "stats"
    override val version = "1.0.0"
    override val requiredApi = 5 // CraftGO.resr (RESR addon API)

    private val scheduler by lazy { CraftGO.scheduler(this) }
    private lateinit var profile: PlayerData<Profile>
    private lateinit var motd: GlobalData<Motd>
    private lateinit var earned: Counter
    private var watch: Subscription? = null

    override fun onEnable() = CraftGO.register(this, this)

    override fun onReady() {
        val data = CraftGO.data(this)
        profile = data.player("profile", Profile.serializer()) { Profile() }
        motd = data.global("motd", Motd.serializer())
        earned = data.counter("earned")
        addScriptHooks()
        // Any server changing the motd tells every server; re-read and broadcast.
        watch = motd.observe { change ->
            if (change.key != null && change.key != "main") return@observe
            motd.get("main").thenAccept { m ->
                if (m != null) scheduler.global { Bukkit.broadcast(Component.text("[MOTD] ${m.text} (${m.by})")) }
            }
        }
    }

    /**
     * RESR addon API: scripts can read and add score and hear about changes.
     * Python: player.ask("SCORE"), player.action("SCORE_ADD", {"amount": 5}), @s.on("stats.change")
     */
    private fun addScriptHooks() {
        val resr = CraftGO.resr ?: return // RESR is off on this server
        try {
            resr.registerQuery(this, "SCORE") { q ->
                val p = q.player ?: throw ResrQueryError("offline")
                profile[p].score
            }
            resr.registerAction(this, "SCORE_ADD") { a ->
                val p = a.player ?: return@registerAction
                val n = (a.payload["amount"] as? Number)?.toLong() ?: return@registerAction
                change(p, n)
            }
        } catch (e: IllegalArgumentException) {
            // Already registered: onReady runs again after the Framework reconnects.
        }
    }

    /** Adds [n] to the score (server thread of [player]) and tells listening scripts. */
    private fun change(player: Player, n: Long): Profile {
        val p = profile.update(player) { it.copy(score = it.score + n, earned = it.earned + maxOf(n, 0)) }
        if (n > 0) earned.add(player.name, n)
        CraftGO.resr?.publish("stats.change", player, mapOf("score" to p.score, "delta" to n))
        server.pluginManager.callEvent(ScoreChangedEvent(player, p.score, n))
        return p
    }

    override fun onShutdown() {
        watch?.close()
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val player = sender as? Player
        when (args.getOrNull(0)) {
            null -> {
                if (player == null) return false
                val p = profile[player]
                sender.sendMessage("score: ${p.score} (earned ${p.earned}) on ${CraftGO.serverId}")
            }
            "add" -> {
                if (player == null) return false
                val n = args.getOrNull(1)?.toLongOrNull() ?: return false
                try {
                    sender.sendMessage("score: ${change(player, n).score}")
                } catch (e: PlayerTransferringException) {
                    sender.sendMessage("moving to another server; try again there")
                    return true
                }
            }
            "top" -> earned.top(5).thenAccept { rows ->
                val text = rows.mapIndexed { i, (name, v) -> "${i + 1}. $name $v" }.joinToString("\n").ifEmpty { "-" }
                scheduler.global { sender.sendMessage(text) }
            }
            "motd" -> {
                val text = args.drop(1).joinToString(" ").ifEmpty { return false }
                motd.set("main", Motd(text, "${sender.name}@${CraftGO.serverId}"))
            }
            else -> return false
        }
        return true
    }
}
```

`ScoreChangedEvent.kt`:

```kotlin
package kr.zepick.craftgo.stats

import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * A plugin's own Bukkit event (fired when a player's score changes). Other plugins can listen for it, and so
 * can RESR scripts once resr.yml events.allow has this package: Python `@s.advanced.on_event("kr.zepick.craftgo.stats.ScoreChangedEvent")`.
 */
class ScoreChangedEvent(val player: Player, val score: Long, val delta: Long) : Event() {
    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        @JvmStatic private val HANDLERS = HandlerList()

        @JvmStatic fun getHandlerList(): HandlerList = HANDLERS
    }
}
```

## 7. 반드시 지킬 것

1. 시작 코드는 `onReady`에. `onEnable`에서는 `register`와 리스너·명령 등록만.
2. Redis 키와 채널은 `CraftGO.keys`로만 만든다. 첫 인자는 자기 `id`.
3. Redis 핸들러와 future 콜백에서 Bukkit API를 직접 부르지 않는다. 스케줄러로 넘긴다.
4. 서버 스레드에서 future를 기다리지 않는다 (`get()`, `join()` 금지).
5. Bukkit의 `BukkitScheduler` 대신 `CraftGO.scheduler(this)`를 쓴다.
6. Framework, Paper API, Kotlin stdlib은 `compileOnly`. 다른 라이브러리는 relocate해서 넣는다.
7. Redis 접속 정보, DB, CoreServer 주소·토큰을 모듈 설정에 두지 않는다. 직접 Redis·DB 클라이언트를 만들지 않는다.
8. 다른 모듈의 키를 직접 읽거나 쓰지 않는다. 모듈끼리는 채널 메시지로 주고받는다.
9. `plugin.yml`에 `depend: [CraftGO-Framework]`와 `folia-supported: true`.
10. 잃으면 안 되는 데이터(인벤토리, 진행도 등)는 Redis가 아니라 `CraftGO.data`에 둔다.
11. `PlayerData.update`와 `GlobalData.update`의 람다는 짧고 순수하게. 그 안에서 Bukkit API, I/O, 다른 데이터 호출 금지.
12. `@Serializable` 클래스의 필드 이름·타입을 바꾸지 않는다. 추가는 기본값과 함께.
13. PlayerData 쓰기에서 나는 `PlayerTransferringException`을 삼키지 않는다 (그 쓰기는 반영되지 않았다).

## 8. 문제 해결

| 증상 | 원인 |
|---|---|
| `IllegalStateException: CraftGO-Framework is not enabled` | `plugin.yml`에 `depend`가 없거나 Framework가 꺼짐 (config.yml 미설정, CoreServer가 거부) |
| `IllegalStateException: Redis is not connected yet` | READY 전에 Redis 명령을 부름. `onReady` 이후로 옮기기 |
| `IncompatibleModuleException` | 메시지대로 Framework 또는 모듈을 업데이트 |
| `onReady`가 안 불림 | Framework가 CoreServer를 기다리는 중. `/craftgo status`로 `state` 확인 |
| `ClassCastException`, `LinkageError` | Framework나 Kotlin을 모듈 JAR에 넣음. `compileOnly`로 바꾸기 |
| 메시지가 다른 서버에 안 감 | `keys.of`(이 서버 전용)를 씀. 서버 간이면 `keys.shared` |
| `DataNotLoadedException` | 그 플레이어가 이 서버에 없음 (퇴장 후 비동기 콜백 등). `isLoaded`로 확인하거나 `readStored` |
| `could not load PlayerData '…' for the players online` | 서버가 켜진 채 설치된 모듈이 선언할 때 접속 중인 플레이어 값을 DB에서 못 읽음. DB 확인 뒤 모듈 다시 불러오기 |
| `PlayerTransferringException` | 그 플레이어가 다른 서버로 옮겨 가는 중. 쓰기는 반영되지 않음. 다음 서버에서 다시 |
| 접속 시 "이전 서버에서 데이터를 저장하는 중입니다" | 이전 서버가 12초 안에 데이터를 넘겨주지 않음 (멈췄거나 DB 문제). 잠시 뒤 재접속 |
| 접속 시 "데이터를 불러오지 못했습니다" | DB가 안 되거나, 저장된 JSON을 지금 클래스로 못 읽음 (필드 이름·타입 변경). 서버 로그 확인 |
| `the data API is not ready yet` | READY 전에 GlobalData/Counter를 부름. 또는 CoreServer가 DB를 주지 않음 |

`/craftgo status`는 Framework 상태, Redis·DB 연결, 데이터(로드된 플레이어, 스풀), 등록된 모듈 목록을 보여 줍니다.

## 9. 배포, 업데이트, 웹패널

### 서버에 올리기

- **짝 CoreModule이 있는 모듈 (권장, D63):** 모듈 JAR를 **CoreModule 실행 파일 안에 넣어** 배포합니다(`coremodule.ServerPlugin`).
  CoreServer `plugins/`에 그 실행 파일 하나만 넣으면(또는 웹패널 "모듈 스토어"에서 설치하면) 모든 마크 서버의 Framework가 JAR를 받아
  `plugins/CraftGO-Framework/modules/`에서 불러옵니다. 마크 서버 `plugins/`에는 Framework만 둡니다. JAR 형식·코드는 이 문서 그대로이고(plugin.yml, `depend`, `CraftGO.register`),
  **plugin.yml** 플러그인이어야 합니다(`paper-plugin.yml`은 Paper가 실행 중에 불러오지 못함). 레포는 하나에 `core/`(Go)와 `plugin/`(이 모듈)을 둡니다 (CraftGO-Docs `specs/module-packaging.md` 4절).
- 짝이 없는 모듈은 JAR를 그 기능이 필요한 서버마다 `plugins/`에 넣습니다 (Framework JAR와 함께). 서버 간 기능이면 같은 그룹의 모든 서버에 넣습니다.
- 모듈 자체 설정이 필요하면 Paper 방식 그대로 `plugins/<플러그인 이름>/config.yml`(`saveDefaultConfig()`)을 씁니다. Redis·DB·CoreServer 정보는 넣지 않습니다 (7절 규칙 7).
- 개발용 서버를 처음 꾸리는 순서는 getting-started.md에 있습니다.

### 업데이트

- CoreModule에 넣어 배포한 모듈은 CoreModule을 업데이트하면 새 JAR가 각 서버에 알려지고, 서버 카드에 **"재시작 필요"**가 뜹니다 (D63). 서버는 다시 켤 때까지 옛 판으로 돕니다.
- Paper는 플러그인을 안전하게 바꿔 끼우지 못하므로, JAR를 바꾼 뒤 **그 서버를 다시 켭니다** (D57). `/reload`나 플러그인 리로드 도구는 쓰지 않습니다.
  웹패널 서버 목록의 "다시 켜기"(서버에 실행 설정이 있을 때, D55)를 쓰면 됩니다. 그 서버의 플레이어는 Gate가 같은 그룹의 다른 서버로 옮기고, 데이터는 Framework가 넘깁니다 (D26).
  서버가 여러 대면 한 대씩 돌아가며 바꿉니다.
- 웹패널 모듈 탭의 **GitHub 릴리스 원클릭 업데이트**(`coremodule.UpdateFrom`, `SHA256SUMS`, D60)와 "업데이트 적용"(D57)은 **CoreModule 단위**입니다. Framework 모듈은 CoreModule 안에 넣었을 때 그것과 함께 업데이트됩니다.
- **판이 섞이는 동안 데이터:** 한 대씩 바꾸는 동안 새 판과 옛 판이 같은 데이터를 씁니다. 저장된 JSON에 모르는 필드가 있으면 옛 판은 **무시하고 읽지만,
  그 값을 다시 저장할 때 그 필드는 사라집니다.** 새 필드는 잃어도 되는 기본값으로 시작하게 하거나, 모든 서버를 바꾼 뒤에 그 필드를 쓰기 시작하세요.
- 새 Framework API를 쓰게 되면 `requiredApi`를 올리고, **서버의 Framework를 먼저** 그 판 이상으로 올립니다. 아니면 모듈 등록이 `IncompatibleModuleException`으로 거부됩니다.

### 웹패널에서 보이는 것

모듈이 따로 할 일은 없고, 아래는 Framework와 CoreServer가 저절로 보여 줍니다.

| 웹패널 | 모듈과의 관계 |
|---|---|
| 서버 카드의 모듈 목록 | `onReady`가 예외 없이 끝난 모듈의 `id`와 `version` (D44) |
| 데이터 탭 (D49) | 모듈마다 카드 하나. `player`/`global`/`counter`에 준 **이름**마다 종류와 개수, 게시판에서 키로 찾아 값을 보고 고침. 그러니 이름을 알아보기 쉽게 짓습니다 |
| 데이터 수정 (D45) | 관리자가 GlobalData를 고치면 모든 서버에 변경 알림이 가서 `observe`가 불립니다 → GlobalData를 캐시하는 모듈은 `observe`로 다시 읽습니다. PlayerData는 그 플레이어가 **접속해 있지 않을 때만** 고칠 수 있습니다 |
| 서버 콘솔 (D54) | 서버 로그 전체가 보이므로 모듈의 `logger` 출력도 보입니다. 관리자가 패널에서 친 명령은 콘솔 권한으로 실행됩니다 |
| 스크립트 (D28, D50) | 모듈이 RESR 애드온으로 연 액션·조회·이벤트를 웹패널의 Python/JS 스크립트가 씁니다 |
| 모듈 전용 탭 (D45) | CoreModule이 `panel` 경로로 화면 정의를 줄 때만 생깁니다. Framework 모듈은 지금 탭을 만들 수 없습니다 (10절) |

## 10. 아직 없는 API (쓰지 말 것)

아래는 **아직 구현되지 않았습니다.** 코드에 없는 이름을 지어내 쓰지 마세요. 필요한 모듈이면 사용자에게 알리세요.

| 기능 | 상태 | 근거 |
|---|---|---|
| 다른 서버에 **접속 중인** 플레이어의 데이터 쓰기 | 없음. 그 서버의 모듈에 Redis로 부탁. 접속하지 않은 플레이어는 `updateStored`(API 8) | CraftGO-Docs D24 |
| 조건 검색 (값 내용으로 찾기) | 없음. 키 접두사(`keys(prefix)`)와 `Counter.top`만 | D24 |
| CoreServer → 모듈 알림, 요청-응답 | 미정 | CraftGO-Docs Q3 |
| 플레이어를 다른 서버로 보내기 (`CraftGO.transfer` 같은 것) | 없음. 지금은 CoreServer 관리 API(`/v1/admin/players/{id}/move`)나 RESR이 아닌 방법이 없음 | 점검 보고서 M5 |
| Framework 모듈의 웹패널 탭 | 없음. 탭은 CoreModule의 `panel` 경로로만 생김 | D45 |
| Framework 모듈의 GitHub 릴리스 원클릭 업데이트 | 없음. JAR를 바꾸고 그 서버를 다시 켬 (9절) | D57, D60 |
| 모듈 설정을 CoreServer·웹패널에서 내려받기 | 없음. 모듈 설정은 그 서버의 `plugins/<이름>/config.yml` | README "CoreServer → Framework 설정 변경 알림: 미구현" |

API가 추가되면 `FrameworkApi.VERSION`이 올라가고 이 절이 3절로 옮겨집니다.

## 11. 참고

- 문서 지도: README.md, 개발 서버 준비: getting-started.md, 구조: architecture.md, AI용 요약: [SKILL-FRAMEWORK.md](SKILL-FRAMEWORK.md)
- 예제 모듈: Framework 레포 `examples/stats`(데이터·RESR 애드온), `examples/tracker`(위치 스트림)
- 설계 전체: [CraftGO-Docs](https://github.com/CraftGO-Project/CraftGO-Docs) (특히 architecture.md, decisions.md)
- CoreModule(CoreServer 쪽 Go 모듈): CoreServer 레포 README의 "CoreModule"과 `sdk/coremodule`
- Framework ↔ CoreServer 통신: protocol.md (모듈 개발에는 필요 없음)

## 12. 모듈 레포에 넣을 `CLAUDE.md` 템플릿

````markdown
# CraftGO-<이름> 모듈

CraftGO-Framework 위에서 도는 Paper/Folia 플러그인(CraftGO 모듈)입니다.

## 반드시 먼저 읽기
- 모듈 개발 가이드: https://github.com/CraftGO-Project/CraftGO-FrameworkAPI/blob/main/docs/module-guide.md
  모든 규칙과 API가 거기에 있습니다. 거기 없는 Framework API는 존재하지 않습니다.
- 빠른 확인용 요약: https://github.com/CraftGO-Project/CraftGO-FrameworkAPI/blob/main/docs/SKILL-FRAMEWORK.md

## 이 모듈
- id: `<id>`
- 하는 일: <한두 문장>
- 서버 간 채널: <keys.shared(id, ...) 목록>

## 규칙 요약
- 시작 코드는 onReady에. onEnable에서는 CraftGO.register(this, this)만.
- Redis 키는 CraftGO.keys로만. Redis 핸들러에서 Bukkit API 금지, CraftGO.scheduler(this)로 넘기기.
- Framework·Paper·Kotlin은 compileOnly. Redis/DB 클라이언트를 직접 만들지 않기.
- 영구 데이터는 CraftGO.data(this)로 (PlayerData는 onReady에서 선언). Redis는 잃어도 되는 것만.

## 빌드
- `./gradlew build` (JDK 21). libs/CraftGO-FrameworkAPI.jar가 필요합니다. 데이터 클래스에는 kotlin("plugin.serialization").
````
