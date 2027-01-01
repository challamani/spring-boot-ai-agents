---
title: "7. Persistent memory"
parent: "Part 2: Memory and context"
nav_order: 2
---

# 7. Persistent memory
{: .no_toc }

Goal: conversations survive an application restart, and can be shared by several instances.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## The seam: a store interface

Both frameworks separate *how many messages to keep* (the memory) from *where they are saved* (the store):

| | Policy | Storage interface | Built-in implementations |
|---|--------|-------------------|--------------------------|
| LangChain4j | `MessageWindowChatMemory` | `ChatMemoryStore` | in-memory (default), community stores |
| Spring AI | `MessageWindowChatMemory` | `ChatMemoryRepository` | in-memory (default), JDBC, Cassandra, Neo4j |

The examples implement the interface with **one JSON file per conversation**. It is deliberately simple and has no
infrastructure: you can open the files and read what the agent remembers. Replace it with JDBC/Redis for production.

## LangChain4j: `FileChatMemoryStore`

LangChain4j already knows how to (de)serialise messages, including tool calls:

```java
public class FileChatMemoryStore implements ChatMemoryStore {

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        Path file = fileFor(memoryId);
        if (!Files.exists(file)) return List.of();
        return ChatMessageDeserializer.messagesFromJson(Files.readString(file, UTF_8));
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        Files.writeString(fileFor(memoryId), ChatMessageSerializer.messagesToJson(messages), UTF_8);
    }

    @Override
    public void deleteMessages(Object memoryId) { Files.deleteIfExists(fileFor(memoryId)); }
}
```

(IOExceptions are wrapped in `UncheckedIOException` in the real class.) The bean is passed to the memory in the
previous chapter with `.chatMemoryStore(store)`.

## Spring AI: `FileChatMemoryRepository`

Spring AI messages are not directly JSON-friendly, so the example stores `(role, text)` pairs. That is enough
because the advisor only saves user and assistant text:

```java
public class FileChatMemoryRepository implements ChatMemoryRepository {

    private record Stored(String role, String text) {}

    @Override public List<String> findConversationIds() { /* list *.json */ }
    @Override public List<Message> findByConversationId(String id) { /* read and map to Message */ }
    @Override public void saveAll(String id, List<Message> messages) { /* write (role, text) list */ }
    @Override public void deleteByConversationId(String id) { /* delete file */ }
}
```

Registering it replaces the default in-memory repository, because the auto-configuration backs off when it finds a bean of
that type:

```java
@Bean
ChatMemoryRepository chatMemoryRepository(@Value("${app.memory.store-dir}") String dir) {
    return new FileChatMemoryRepository(Path.of(dir));
}
```

## Security detail both implementations share

{: .beyond-docs }
A conversation id usually comes from the client. Using it directly as a file name allows `../../etc/x` style path
traversal. Both stores sanitise it:

```java
private Path fileFor(Object memoryId) {
    if (memoryId == null || String.valueOf(memoryId).isBlank()) {
        throw new IllegalArgumentException("memoryId must not be null or blank");
    }
    String id = String.valueOf(memoryId);
    String filename = id.matches("[a-z0-9]+")
            ? id
            : "__u16_" + HexFormat.of().formatHex(encodeUtf16CodeUnits(id));
    return dir.resolve(filename + ".json");
}

private static byte[] encodeUtf16CodeUnits(String id) {
    byte[] bytes = new byte[id.length() * 2];
    for (int i = 0; i < id.length(); i++) {
        char ch = id.charAt(i);
        bytes[i * 2] = (byte) (ch >>> 8);
        bytes[i * 2 + 1] = (byte) ch;
    }
    return bytes;
}
```

`sanitisesMemoryIdsSoTheyCannotEscapeTheDirectory` verifies that unsafe ids stay inside the store directory. The
examples keep only lowercase ASCII alphanumeric ids such as `alice` as `alice.json`; all other ids are encoded as
UTF-16 code-unit hex behind `__u16_`. Encoding code units preserves paired and unpaired surrogates exactly and avoids
UTF-8 replacement collisions. It is reversible for `findConversationIds()` and avoids collisions such as `a/b`,
`a_b`, `Alice`, and `alice`, including on case-insensitive filesystems. Null and blank ids are rejected; symbolic-link
files are rejected rather than followed.

Legacy stores must not be reused in place. Quarantine the old store directory and create a fresh, initially empty
directory for the implementation to use. The old implementation replaced unsafe characters with underscores and could
not reverse names such as `a_b.json` or `______evil.json` to a unique original ID. It also preserved case and hyphens,
so a case-insensitive filesystem can expose an existing `Alice.json` as `alice.json`. A `__u16_` name could also have
been a literal legacy filename. Such names are therefore ambiguous and must not be trusted or exposed automatically.

Migration requires a verified, explicit mapping from each legacy filename to its intended conversation ID. Review the
mapping, then copy or rewrite the conversations into the empty new directory using the new encoded filenames. Do not
infer IDs from sanitized or prefixed names and do not merge the legacy and new directories in place.

Filename encoding provides collision resistance and traversal protection, not authorization. In production, scope
conversation IDs to the authenticated user (for example `userId + ":" + conversationId`) and enforce access control
before exposing or modifying memory.

## Try it

```bash
curl -s localhost:8080/api/memory/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"ana","message":"Remember: my cat is called Miso."}'
# stop the app, start it again
curl -s localhost:8080/api/memory/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"ana","message":"What is my cat called?"}'
ls "${TMPDIR:-/tmp}"/lc4j-agents-memory        # or springai-agents-memory
```

The location is `app.memory.store-dir` (default: the system temp directory, which the OS may clean: change it for
anything you care about).

Next: [manage the context window]({{ site.baseurl }}/memory-context/context-window/).
