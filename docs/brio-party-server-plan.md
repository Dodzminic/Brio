# Brio Party Server: research and plan (phase 0)

27 December 2026. Research only: no app code changed, nothing deployed, no account made, nothing published. **Waits for the owner's approval.**

Marks used below: **[docs]** Cloudflare's own pages, read today. **[code]** read in the source. **[measured]** tried from the owner's PC today. **[open]** not proven yet.

## 1. The answer in short

- **Yes, a free replacement can be built**, on Cloudflare Workers with one SQLite-backed Durable Object per room and hibernating WebSockets.
- **Yes, by its code an unmodified ReChord phone can join** through its own custom server setting, if the server keeps today's protocol exactly. **[code]** Not yet tried on a real phone. **[open]**
- So: **keep the protocol, replace only the server.** Brio's current server address is not changed until a real, unmodified phone has passed the tests in part 9.
- That phone test can run **before anything is put online**, against a copy on the owner's PC over home Wi-Fi.

## 2. What exists today [code]

| Part | Where |
|---|---|
| Server, Go, one process, rooms in memory only | `backend/` (about 2,700 lines without tests) |
| Written protocol | `backend/README.md` |
| Shared message types and clock | `shared/.../data/listentogether/` |
| Brio's client, follower and page | `DesktopListenTogether.kt`, `DesktopPartySync.kt`, `DesktopListenTogetherUi.kt` |
| Android's client | `app/.../data/listentogether/ListenTogether.kt`, `PartySync.kt` |

How it stays in time: the server never says "play now". It says "position 42.0 s was true at server time T". Every device measures its own distance from the server's clock and works out
where it should be. A late message therefore still lands in the right place. Only song IDs, titles, artists, cover links and positions travel. **Audio never does**; each app gets the song itself.

## 3. Can unmodified ReChord phones join?

Checked against the source of **ReChord 1.32.6**, the newest release (27 December 2026). Its party messages are the same as those in this repository.

| What the phone needs | What our server must do | Result |
|---|---|---|
| Accept the address in its custom server box | Any `https://` name with a dot | Fits [code] |
| Server test: `GET /healthz` must contain exactly `"ok":true` | Send it without spaces | Fits [code] |
| Create, join, preview, leave over HTTPS | Same paths, bodies, status numbers, error names | Fits [code] |
| WebSocket with the token in the `Authorization` header | Workers can read it at connection time | Fits [code] |
| Network-level pings every 20 s | Answered by Cloudflare without waking the room | Fits [docs] |
| Clock pings carrying the phone's own time | Must be answered by our code; the automatic reply cannot do it | Fits |
| The state repeated regularly (today every 5 s) | Repeat it in the answer to each ping and report, see part 5 | Fits [code] |
| Not be refused by Cloudflare's bot check on free addresses | Both apps' network names got a normal answer from a live Cloudflare demo; a Python script was refused | Fits [measured] |

**What stays different for those phones**

- **Tapping an invite link opens a web page first**, with a button that opens the app. The app only claims its own official web address directly. Typing the code always works.
- Everybody must use the same server. If our server does not answer, the phone **quietly falls back to ReChord's own default server**, and the code is then unknown there.
- The person must be signed in, as today. This is a rule in the apps, not in the server.
- ReChord **1.32.1 and newer** also accept a plain `http://` address on a home network. 1.32.0 and older refuse it.

**A trap we must handle.** When a room is gone, the old server refuses the connection, and both apps then **retry about every 30 seconds, for ever**. One forgotten phone would use 2,880 requests a day,
and 35 of them the whole free day. Ours accepts the connection, sends the existing `no_such_party` or `bad_token` message, and closes. Both apps already understand that and leave by themselves.

## 4. The free limits today [docs]

| Free plan, per day unless noted | Limit |
|---|---|
| Worker requests | 100,000 |
| Room (Durable Object) requests | 100,000 |
| Room running time | 13,000 GB-s, which is 104,000 seconds awake |
| Rows read / written | 5 million / 100,000 |
| Storage, all rooms together | 5 GB |
| Processor time per Worker request | 10 ms |

- Only SQLite-backed objects are free, as you asked for.
- **Going over does not cost money on the free plan: calls fail** until 00:00 UTC, which is 8:00 in the morning in the Philippines.
- Outgoing messages and network pings are free. Incoming messages count **20 to 1**. Cloudflare describes this as a billing rule; **it does not say whether the free daily limit counts the same way. [open]**
- A room that could sleep is not charged for time, even in the 10 seconds before it does.
- A free `name.workers.dev` address comes with the account, so no domain is needed. Cloudflare says it is **meant for hobby projects**, and a few networks block it. A domain could be added later.

## 5. Recommended design

```
Brio / ReChord app --HTTPS, WebSocket--> Worker (checks, limits, invite page)
                                             |--> Lobby object: how many rooms are open
                                             `--> Room object, one per code: members, playback, queue (SQLite)
```

**Creating and codes.** Same six characters, without I, L and O: 1.29 billion codes, from a secure random source. The code is the room's address, so no list of codes is needed. The room keeps itself in one or two small rows.

**Playback.** Same rules as now: numbered states, a start planned 350 ms ahead, the sender follows the same message as everybody else.

**The main change: no timer.** The Go server repeats the state every 5 s. A timer here would keep the room awake, which allows only **29 room-hours a day**; wake-up alarms would allow about 139.
The apps already send a ping every 15 s and a report every 10 s, so our server adds the current state to each answer. Outgoing messages are free, so the repeat costs nothing and the room can sleep.

**Queue.** Same limits: 25 upcoming songs, sent only when it changes. Two faults of the old server to fix without changing the protocol:
- Removing or moving a song that was also played earlier finds the old copy and refuses. Ours looks after the current song first.
- Messages over 16 KB cut the connection, and Brio sends its whole played history. Ours accepts 64 KB and trims the history.

**Reconnecting.** A room is saved at every change, so it survives Cloudflare restarting it; today a restart ends every party. A lost member keeps their place for **2 minutes** instead of 45 seconds, which suits phones.
If the host goes, the member who joined first takes over instead of a random one.

**Ending.** One alarm per room: 2 minutes after the last person leaves, and 12 hours at most. Then everything in it is deleted.

**If the server or its daily limit fails,** the music keeps playing on every device; only the syncing stops. We answer with 429 and a plain message, not 503, because 503 is what sends phones to the other server.

## 6. Safety and privacy

| Point | Plan |
|---|---|
| Identity | A random 192-bit token per member, given once and stored only as a hash. Never in a web address |
| Who somebody is | Not provable, as today: a name can be made up. A code is an invitation, so share it only with friends |
| Removed members | Stay out for the life of that room. Today only the app itself remembers |
| Limits | Rooms and join attempts per network address, 30 messages and 25 controls per second per member, message and text sizes, open rooms in total |
| Web pages | Browsers from unknown sites are refused; the apps send no such mark |
| Stored | Name, picture link, made-up IDs, the queue. Deleted with the room |
| Not stored | Network addresses, history, accounts, emails. No logging of names, codes, songs or tokens |
| Invite page | Shows the code only. Today's page also shows the current song to anybody with the link |

**Honest limits.** Cloudflare carries the traffic and can technically see it. And **somebody determined could use up the free day on purpose**: a free `workers.dev` address has no firewall rules of its own, and
our limits only run after a request has counted. The result is no parties until 8:00 AM, not a bill. A shared secret inside Brio would not help (it can be read out of the app) and would lock out ReChord phones.

## 7. How many people it can carry

An app in a party sends about 600 messages an hour (4 pings and 6 reports a minute).

| Per day | If 20 to 1 applies | If it does not [open] |
|---|---|---|
| Hours, all devices added up | about 3,300 | about 166 |
| Parties of 2 people for 2 hours | about 830 | about 41 |
| Parties of 5 people for 3 hours | about 220 | about 11 |

The other limits come later: rows read at about 4,100 device-hours, running time at about 17,000 (at 10 ms a message, the figure in Cloudflare's own example). These are calculations, **not a load test**.
Until the counting is proven, I would allow only 25 open rooms. Brio itself can stop sending reports, which nothing depends on; that makes a Brio device 2.5 times cheaper.

**Delay.** From the owner's PC, Cloudflare answered from **Los Angeles**, about 0.17 to 0.31 s for a connection. [measured] That fits the 350 ms head start. It affects how quickly a button reacts for the others,
not how closely the songs line up. Free plans cannot choose the route.

## 8. Brio, Android, iPhone and home network

**Brio needs small changes later (phase 4):**
- Its invite links assume that the default server is the old one. With a new default they would point to the wrong place.
- It sends the same made-up user ID to every server. Android already uses a different one per server, which is more private.
- Without a nickname it can fall back to the first part of the email address. It should ask for a name instead.
- Songs from a Navidrome server can enter a party, where nobody else can play them. They should stay on the PC, like local files. (Their sign-in is not sent; checked.)

**Listen Together stays apart from Brio Connect.** One is about people, the other about music sources. No shared settings, code or accounts.

**Brio Android** can use the existing Android client. **iPhone and iPad:** the protocol is plain HTTPS, WebSocket and JSON, and the message types and clock are in the shared code. Apple pauses apps that play nothing,
so a paused phone will drop out and come back; the 2 minutes help. No iPhone app exists yet, so this is a judgement, not a test.

**Home network mode (optional, last).** One Brio PC hosts the room; no internet server and no daily limit. Same protocol, so ReChord 1.32.1 or newer could join by typing the PC's address.
Limits: everybody on the same Wi-Fi, the PC stays on, Windows asks to allow it through the firewall, and names travel unencrypted inside that network. The songs still need their usual source.

## 9. Steps

| Step | What | Passes when |
|---|---|---|
| **1. Server on this PC** | New folder `party-server/` in TypeScript. `backend/` stays untouched as the reference. Port its room, code, rejoin, connection and invite tests | All ported tests pass, plus tests for sleeping, waking, restarts, limits and expiry |
| **2. Real phone at home** | An **unmodified** ReChord 1.32.1 or newer joins the copy on this PC over Wi-Fi. Create, join, play, pause, skip, queue, host-only, remove, flight mode, 30 minutes; the phone hosts, then Brio hosts | Every point passes. Otherwise the server is fixed, not the protocol |
| **3. Private test online** | The owner makes the free account and signs in; the server goes to a test address. Repeat step 2 on mobile data, also with a ReChord older than 1.32.1. Measure the 20 to 1 question | Same results online; capacity known |
| **4. Brio** | The changes in part 8, then Brio's default address. ReChord's own servers keep working through the custom box | Full Brio tests, then the owner's own test |
| **5. Home network mode** | Optional, separate decision | The same shared tests |

Each step ends with a report and waits for a yes before anything goes online. Undoing step 4 is one address in a Brio build.

**Needed from the owner:** for step 1, a yes to download Cloudflare's free developer tools; for step 2, an Android phone with ReChord, signed in; for step 3, a free Cloudflare account, **without a payment card or paid plan**.

The server builds on ReChord's work, so it stays under GPL-3.0 with credit in `NOTICE`.

## 10. What was not checked

- No unmodified phone has joined anything yet; part 3 comes from reading its code.
- Whether the free daily limit counts messages 20 to 1, and whether the built-in rate limiter works on a free account. If it does not, the Lobby object does the counting.
- How the free address behaves on Philippine mobile networks. From this PC's connection it works.

## 11. Sources

Cloudflare, read 27 December 2026: [Durable Objects pricing](https://developers.cloudflare.com/durable-objects/platform/pricing/), [Durable Objects limits](https://developers.cloudflare.com/durable-objects/platform/limits/),
[Workers limits](https://developers.cloudflare.com/workers/platform/limits/), [WebSockets and hibernation](https://developers.cloudflare.com/durable-objects/best-practices/websockets/),
[object lifecycle](https://developers.cloudflare.com/durable-objects/concepts/durable-object-lifecycle/), [alarms](https://developers.cloudflare.com/durable-objects/api/alarms/),
[rate limiting](https://developers.cloudflare.com/workers/runtime-apis/bindings/rate-limit/), [workers.dev](https://developers.cloudflare.com/workers/configuration/routing/workers-dev/),
[data location](https://developers.cloudflare.com/durable-objects/reference/data-location/).
