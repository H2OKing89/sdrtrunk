---
description: "Use when writing, editing, or running tests in sdrtrunk. Covers JUnit 5 + Mockito conventions, MockMvc standaloneSetup pattern for web controllers, build.gradle JVM arg requirements (--enable-preview, ByteBuddy experimental), and test run commands."
applyTo: ["src/test/**"]
---

# sdrtrunk Testing Instructions

## JVM Configuration — Required

Tests run under Java 25 with preview features and Mockito via ByteBuddy. Both flags are already set in `build.gradle` but must be preserved in any new test task or CI configuration:

```groovy
// in build.gradle test {} block (already present — do not remove)
jvmArgs = jvmArgsLinux + ['-Dnet.bytebuddy.experimental=true']
// Windows: jvmArgs = jvmArgsWindows + ['-Dnet.bytebuddy.experimental=true']
```

- `--enable-preview` — required for Project Panama Vector API used at runtime.
- `-Dnet.bytebuddy.experimental=true` — required for Mockito to instrument Java 25 classes; without it, `mock()` will throw at runtime.

## Run Commands

```bash
# All tests
./gradlew test

# Single test class
./gradlew test --tests "io.github.dsheirer.web.controller.WebControllerTest"

# Single test method
./gradlew test --tests "io.github.dsheirer.web.controller.WebControllerTest.getSystemStatus_returns200WithExpectedFields"

# All web controller tests
./gradlew test --tests "io.github.dsheirer.web.controller.*"
```

## File Layout

- Test sources: `src/test/java/io/github/dsheirer/`
- Test class names end in `Test` and live in the same package as the class under test.
- Test classes are **package-private** (`class WebControllerTest`, not `public class`) — Spring's `standaloneSetup` does not require public visibility.

## JUnit 5 + Mockito Conventions

```java
// Prefer static mock() over @Mock annotation — keeps setup explicit
mMockService = mock(ServiceClass.class);
when(mMockService.method()).thenReturn(value);
verify(mMockService, times(1)).method();

// Field naming: m-prefix for instance fields (matches the rest of sdrtrunk)
private SystemService mMockSystemService;
private MockMvc mSystemMvc;
```

- Use `@BeforeEach` for setup; avoid `@BeforeAll` (instance state is safer under JUnit 5 parallel execution).
- Prefer `ArgumentMatchers.any()` over raw `null` in `when()` stubs.
- Assert JSON shapes with `jsonPath()` rather than `content().json(rawString)` — more readable and pinpoints the broken field.

## MockMvc — Web Controller Tests

### The `standaloneSetup` Pattern

Do **not** use `@SpringBootTest` or `@WebMvcTest` — they load the full Spring context or auto-configure security and will fail without a real `PlaylistManager`. Use standalone setup instead:

```java
@BeforeEach
void setUp()
{
    mMockFooService = mock(FooService.class);

    GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

    mFooMvc = MockMvcBuilders
            .standaloneSetup(new FooController(mMockFooService))
            .setControllerAdvice(exceptionHandler)   // ← always include
            .build();
}
```

- Always add `setControllerAdvice(new GlobalExceptionHandler())` — otherwise `@ControllerAdvice` mappings (e.g., `404 → ProblemDetail`) are silently absent and exception tests will fail.
- One `MockMvc` instance per controller under test; multiple controllers in one test class is fine when they share closely related concerns (see `Phase2ControllerTest`).

### Request / Response Assertions

```java
// GET — happy path
mFooMvc.perform(get("/api/v1/foos")
        .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$[0].uuid").value("some-uuid"))
        .andExpect(jsonPath("$[0].name").value("Expected Name"));

// POST — with JSON body
mFooMvc.perform(post("/api/v1/foos")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
                { "name": "New Foo", "system": "FIRE" }
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.uuid").isNotEmpty());

// 404 path
mFooMvc.perform(get("/api/v1/foos/nonexistent-uuid")
        .accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isNotFound());

// 409 Conflict (ChannelException path)
when(mMockFooService.startFoo("uuid")).thenThrow(new FooException("already running"));
mFooMvc.perform(post("/api/v1/foos/uuid/start"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").isNotEmpty());
```

### Mutation Verification

After any `POST`/`PUT`/`DELETE` test, verify the service was called exactly as expected:

```java
verify(mMockFooService, times(1)).createFoo(any(FooRequestDTO.class));
```

## GPL Header

Every new Java test file must include the GPL-3 license header (same as production sources — copy from any existing test in the package).
