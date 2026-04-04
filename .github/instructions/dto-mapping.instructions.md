---
description: "Use when creating or modifying DTOs and service facade mapping methods in sdrtrunk. Covers how to map between JavaFX-thread domain objects and REST DTOs without leaking ObservableList, Property, or other JavaFX types into the API layer."
applyTo: ["src/main/java/io/github/dsheirer/web/dto/**", "src/main/java/io/github/dsheirer/web/service/**"]
---

# sdrtrunk DTO Mapping Instructions

## Core Rule: No JavaFX Types in DTOs or Service Return Values

DTOs and service facades are the firewall between the JavaFX domain model and the Spring REST layer. The following types must **never** appear in a DTO or service method signature:

| Forbidden type | Why |
|---|---|
| `ObservableList<T>` | Not JSON-serializable; Jackson will fail or produce unexpected output |
| `SimpleStringProperty`, `SimpleIntegerProperty`, etc. | JavaFX property wrappers are not POJOs |
| `ReadOnlyObjectProperty<T>` | Same — never expose |
| `javafx.beans.*` | Any `javafx.beans` type is forbidden in the web package |
| `javafx.collections.*` | Same |

## Snapshot Pattern for Reads

Always copy an `ObservableList` to a plain `List` **before** streaming or forwarding to a DTO:

```java
// CORRECT — snapshot copy first, then stream
public List<ChannelDTO> getAllChannels()
{
    return List.copyOf(mPlaylistManager.getChannelModel().getChannels())
            .stream()
            .map(this::toDTO)
            .collect(Collectors.toList());
}

// WRONG — streaming the live ObservableList from a non-FX thread
return mPlaylistManager.getChannelModel().getChannels()
        .stream()
        .map(this::toDTO)
        .toList();
```

The problem in the wrong example is streaming directly from the `ObservableList` itself, which is a live FX-thread-affine collection. `toList()` is not the bug; snapshot the list first with `List.copyOf(observableList)` and only then call `.stream()` / `.toList()`.

`List.copyOf(observableList)` captures a snapshot that is safe to stream from a Tomcat thread without holding a lock on the FX-thread-affine collection.

## toDTO Helper Pattern

Every service facade has one or more private `toDTO` methods. Follow this shape:

```java
private FooDTO toDTO(Foo foo)
{
    return new FooDTO(
            foo.getUuid(),
            foo.getName(),
            // ... include only serializable plain Java types
    );
}
```

- `toDTO` is **always private** — it is an implementation detail of the service, not a public API.
- Do not expose the domain object (`Foo`, `Channel`, `Alias`, etc.) beyond the service.
- Return immutable collections from DTO getters: `Collections.unmodifiableList(list)` or `List.of(...)`.

## Discriminated-Union Fields (Identifier / Action Types)

When a domain polymorphic type (e.g., `AliasID`, `AliasAction`) maps to a discriminated-union DTO, use a **single DTO class with a `type` discriminator and nullable extra fields**, not a DTO class hierarchy:

```java
// CORRECT — flat DTO, type string discriminates the shape
public class AliasIdentifierDTO {
    private String type;      // always set — matches AliasIDType.name()
    private String protocol;  // set for TALKGROUP, RADIO_ID, etc.
    private Integer value;    // set for TALKGROUP, RADIO_ID, etc.
    private Integer minValue; // set for TALKGROUP_RANGE, RADIO_ID_RANGE
    private Integer maxValue;
    private Integer wacn;     // set for P25_FULLY_QUALIFIED_*
    private Integer system;
    // ... other optional fields
}
```

Map using a `switch` on the domain object's type enum:

```java
private AliasIdentifierDTO toIdentifierDTO(AliasID id)
{
    AliasIdentifierDTO dto = new AliasIdentifierDTO();
    dto.setType(id.getType().name());       // always set first

    switch (id.getType())
    {
        case TALKGROUP ->
        {
            Talkgroup tg = (Talkgroup) id;
            dto.setProtocol(tg.getProtocol().name());
            dto.setValue(tg.getValue());
        }
        case TALKGROUP_RANGE ->
        {
            TalkgroupRange tgr = (TalkgroupRange) id;
            dto.setProtocol(tgr.getProtocol().name());
            dto.setMinValue(tgr.getMinTalkgroup());
            dto.setMaxValue(tgr.getMaxTalkgroup());
        }
        // ... all cases
        default ->
        {
            // unknown type — type field is still set; extra fields are null
        }
    }
    return dto;
}
```

The `default` branch must always be present and **must not throw** — unknown identifier types should produce a DTO with only the `type` discriminator populated so the REST layer degrades gracefully instead of returning 500.

## Request DTO → Domain Object (applyRequest)

Mutations from REST requests use a private `applyRequest(DomainObject, RequestDTO)` helper:

- Only apply fields that are **non-null** in the request — treat `null` as "leave unchanged" (partial update semantics).
- `applyRequest` is called inside `FxThreadHelper.runOnFxThread()` for any field that touches JavaFX-thread state.
- For collections (e.g., identifiers, actions), replace the whole collection rather than diffing; the domain model does not support partial list updates.

```java
private void applyRequest(Alias alias, AliasRequestDTO req)
{
    if (req.getName() != null)        alias.setName(req.getName());
    if (req.getGroup() != null)       alias.setGroup(req.getGroup());
    if (req.getColorHex() != null)    alias.setColor(parseColor(req.getColorHex()));
    if (req.getIdentifiers() != null) replaceIdentifiers(alias, req.getIdentifiers());
    // ...
}
```

## Enums — Always Serialize as Strings

Serialize enum values using `.name()` in `toDTO`:

```java
dto.setProtocol(radio.getProtocol().name());     // "APCO25", "DMR", etc.
dto.setDecoderType(channel.getDecodeConfiguration().getDecoderType().name());
```

Never serialize the ordinal. When deserializing from a request DTO, use `Enum.valueOf(EnumClass.class, value)` inside a try/catch and return `422` if the value is unrecognized.

## DTO Class Structure

Use plain Java classes for request DTOs that need setter-based partial binding or optional-field semantics, and use records for simple immutable DTOs when that shape is a better fit. Jackson 2.12+ can deserialize records such as `SystemStatusDTO` through the canonical constructor when parameter names match the JSON field names, or when `jackson-module-parameter-names` or `@JsonProperty` annotations provide the mapping explicitly. Mutable plain classes are still preferred for request DTOs such as `ChannelRequestDTO` where `null` means "leave unchanged" and callers rely on partial updates through setters.

```java
// Response-only DTO — record is fine when the full shape is always supplied
public record SystemStatusDTO(long uptimeSeconds, double cpuPercent, long heapUsedMb,
                               long heapTotalMb, int threadCount, int activeChannels, int activeTuners) {}

// Request DTO with optional fields / partial updates — plain class preferred
public class ChannelRequestDTO {
    private String name;        // nullable = "leave unchanged"
    private Long frequencyHz;
    // ... getters + setters
}
```

Choose records for immutable response shapes or request bodies that are always fully specified and map cleanly to a canonical constructor. Choose plain classes for PATCH-like or partial-update semantics, optional request fields, and any DTO where setter-based binding is clearer than constructor-based deserialization.

## Type Safety for Numeric Frequencies

Frequencies in sdrtrunk are `long` (Hz). Use `Long` (boxed) in request DTOs so `null` means "not provided", and `long` (primitive) or `Long` in response DTOs:

```java
// Request DTO — boxed so null is detectable
private Long frequencyHz;

// Response DTO — primitive in record, boxed in class
public record ChannelDTO(..., long frequencyHz, ...) {}
```
