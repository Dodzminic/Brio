# Brio Party Server

Rooms for Listen Together on Cloudflare's free plan: one Worker, one Durable Object per room, WebSockets that let a quiet room sleep.
It speaks the protocol in [`backend/README.md`](../backend/README.md), so ReChord and Brio need no change. Only song IDs, titles, artists,
public cover links and positions pass through it; **never audio**. It has nothing to do with Brio Connect.

It is built on ReChord's Go server in `backend/`, which stays the reference, and is under the same licence (GPL-3.0).

| File | What |
|---|---|
| `src/safe.ts` | Codes, and everything a client sends: checked, shortened, private addresses refused |
| `src/party.ts` | The rules of a room; no network, no storage |
| `src/server.ts` | Requests, connections, sleep, storage, clean-up, limits |
| `src/invite.ts` | The page behind an invite link |
| `test/` | The Go server's tests ported, plus sleep, restart, floods, leaks and clean-up |
| `compat/` | ReChord's published party code and Brio's own, run against the server |

## Commands

```
npm install          # once
npm test             # rules and server, about 15 s
npm run test:apps    # the apps' own code; needs Java 21, uses only libraries already in Gradle's cache
npm run local        # this PC only, http://127.0.0.1:8787
npm run phone        # also for phones in the same Wi-Fi, port 8787
```

`npm run test:apps` tests ReChord 1.32.6. Another release: add `-Prelease=v1.33.0` to the Gradle call.

## Differences from the Go server that apps can notice

- The state is repeated in the answer to a ping or a report instead of every 5 s by a timer. A timer would keep the room awake and use up the free plan.
- A room that is gone is reported over the connection (`no_such_party`, `bad_token`) instead of refusing it. Both apps retry a refusal for ever.
- "Full" and "over the free limit" are 429, not 503. A 5xx makes the apps switch to another server.
- A lost member keeps their place for 2 minutes instead of 45 s. A removed one stays out while the room exists.
- The user ID others see is different in every room. Cover and profile pictures are passed on only from known public picture services.
- Songs that only their owner can open (files, SMB, WebDAV, Jellyfin, any address) are refused with `invalid_track` or left out of the queue.
- Messages may be 256 KB instead of 16 KB, and at most 50 played songs are kept.

Settings are in `wrangler.jsonc`. Putting it online is a separate step that needs the owner's approval.
