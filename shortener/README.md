# URL shortener

Java 21 / Spring Boot service (`:shortener`, port 8082). The API contract is in
[openapi.yaml](openapi.yaml).

## Build and run

Run these from the repository root.

```sh
./gradlew :shortener:build                  # compile, test and quality checks
make verify-module MODULE=shortener         # the same from a clean build
./gradlew :shortener:bootRun                # or: make run MODULE=shortener
java -jar shortener/build/libs/shortener-0.0.1-SNAPSHOT.jar   # after a build
```

## Storage

Links are kept in one JSON file, set by the `shortener.storage-path` property
(default `var/shortener/links.json`).

A relative path resolves against the working directory of the process:

| Started with                                       | Default store file                   |
| -------------------------------------------------- | ------------------------------------ |
| `bootRun` or `make run`                            | `shortener/var/shortener/links.json` |
| `java -jar shortener/build/libs/...` from the root | `var/shortener/links.json`           |

Both are under gitignored `var/` directories. To use another file:

```sh
./gradlew :shortener:bootRun --args='--shortener.storage-path=/absolute/path/links.json'
java -jar shortener/build/libs/shortener-0.0.1-SNAPSHOT.jar \
  --shortener.storage-path=/absolute/path/links.json
```

- A missing file means an empty store. Missing parent directories are created.
- Startup fails, leaving the file unchanged, if it is unreadable or corrupt: empty,
  truncated, not valid JSON, duplicate JSON keys, or an entry with unknown or
  missing fields, a duplicate code, an invalid URL or code, a malformed timestamp,
  or `clicks` that is not a non-negative integer. Only `expiresAt` may be absent;
  `lastAccessedAt` must be present but may be `null` (see
  [Expiration](#expiration)). Stored timestamps (`createdAt`, non-null
  `lastAccessedAt`, non-null `expiresAt`) must be ISO-8601 instant strings such as
  `2026-01-15T10:30:00Z`; numbers and other formats are rejected. Repair or move
  the file to start again.
- Each write goes to a temporary file in the same directory, which is flushed and
  then atomically moved over the store. The filesystem must support atomic moves.
- If a write fails, the request returns `500`, the previous file is kept and the
  change is not applied. Later requests work once writing does.

## Expiration

Every new link, with a generated code or an alias, expires a fixed time after it
is created. The lifetime is service-wide, set by the `shortener.link-ttl`
property:

```sh
./gradlew :shortener:bootRun --args='--shortener.link-ttl=7d'
java -jar shortener/build/libs/shortener-0.0.1-SNAPSHOT.jar --shortener.link-ttl=12h
```

- The default is `30d`.
- Accepted values are Spring Boot durations: a number with a unit, such as `90s`,
  `1m`, `12h` or `30d`, or ISO-8601, such as `PT12H` or `P30D`. A number without a
  unit is read as milliseconds.
- The range is `1m` to `365d`, both inclusive. A blank, unparseable or
  out-of-range value makes startup fail, without touching the store file.

`expiresAt` is the creation time plus the lifetime. It is stored with the link and
never changes: clicks, `HEAD` requests and statistics reads do not extend it, and
changing `shortener.link-ttl` affects only links created after the restart. There
is no per-link override and no unlimited mode.

A link is expired from `expiresAt` onwards:

| Request                        | Response for an expired link                  |
| ------------------------------ | --------------------------------------------- |
| `GET /{code}`                  | `410`, no `Location`, no click, nothing saved |
| `HEAD /{code}`                 | `410`, no `Location`, nothing saved           |
| `GET /api/links/{code}/stats`  | `200` with the history and `expiresAt`        |
| `POST /api/links` as its alias | `409`                                         |

`404` is returned only for unknown codes. Expired links stay in the store with
their statistics, and their codes and aliases stay reserved permanently. There is
no cleanup.

Links stored before expiration existed have no `expiresAt` (or `null`). They never
expire, statistics report `"expiresAt": null`, and loading them does not rewrite
the file.

The store format is forward-only: once this version writes `expiresAt` entries,
an older build that rejects unknown fields will fail to start on that file. Back
up the store file before upgrading.

## Example requests

Create a link. The `Content-Type` header is needed; other content types get `415`.

```sh
curl -i http://localhost:8082/api/links \
  -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com/docs?page=1"}'
```

```text
HTTP/1.1 201
{"code":"aB3xY9q","shortUrl":"http://localhost:8082/aB3xY9q","url":"https://example.com/docs?page=1","expiresAt":"2026-02-14T10:30:00.123456Z"}
```

Choose your own alias by adding an optional `alias` field. On success the alias is
returned as `code` and works everywhere a generated code does:

```sh
curl -i http://localhost:8082/api/links \
  -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com/docs?page=1","alias":"docs"}'
```

```text
HTTP/1.1 201
{"code":"docs","shortUrl":"http://localhost:8082/docs","url":"https://example.com/docs?page=1","expiresAt":"2026-02-14T10:30:00.123456Z"}
```

An alias must fully match `^[A-Za-z0-9_-]{3,32}$`, is case-sensitive, and shares one
namespace with generated codes. An invalid alias, including the reserved name
`error` (Spring Boot's own route), or an invalid `url` returns `400`; an alias
already used by any link, as a code or as an alias, returns `409`. Nothing is
stored on either error. Omitting `alias`, or sending `"alias": null`, generates a
code as before.

Follow it, using the returned code. This counts one click:

```sh
curl -i http://localhost:8082/aB3xY9q      # 302 with a Location header
```

An expired link returns `410` instead (see [Expiration](#expiration)).
`curl -I` sends `HEAD`, which returns the same status without counting a click. The
`Location` header is the stored URL with ASCII characters unchanged (including any
existing `%XX` escapes) and each non-ASCII character percent-encoded as its UTF-8
bytes in uppercase hex, without Unicode normalization.

Read the statistics:

```sh
curl http://localhost:8082/api/links/aB3xY9q/stats
```

```json
{
    "code": "aB3xY9q",
    "url": "https://example.com/docs?page=1",
    "createdAt": "2026-01-15T10:30:00.123456Z",
    "clicks": 1,
    "lastAccessedAt": "2026-01-15T10:31:00.654321Z",
    "expiresAt": "2026-02-14T10:30:00.123456Z"
}
```

`lastAccessedAt` is `null` until the first click. Unknown codes return `404`.

A `url` must use `http` or `https`, have a host and be at most 2048 characters;
anything else, including malformed JSON or a URL that cannot be encoded as UTF-8
(such as an unpaired surrogate), returns `400`. Hosts that `java.net.URI` cannot
parse, such as names with underscores, are also rejected.

## Known limitations

- No authentication or rate limiting. Anyone who can reach the port can create
  links, read statistics and grow the store without bound. No bind address is
  configured, so the service listens on all interfaces; add
  `--server.address=127.0.0.1` to restrict it to the local machine.
- Open redirect by design: any valid `http` or `https` URL is accepted. The service
  never fetches it.
- Single instance: only one process may use a store file. There is no file lock.
- Every create and click rewrites the whole file while other writes wait, so
  throughput falls as the store grows.
- The parent directory is not flushed to disk, so a power loss could lose the most
  recent write.
- `shortUrl` follows the scheme, host and port of the create request, including a
  caller-supplied `Host` header.
- Links cannot be deleted, and their expiry cannot be changed. Expired records
  are never cleaned up, so the store only grows.
- Aliases are anonymous and first come, first served: anyone who can reach the
  port can claim a name, and an alias cannot be changed, released or deleted. It
  stays reserved after its link expires, so names can be squatted.
