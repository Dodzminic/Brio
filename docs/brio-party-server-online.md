# Brio Party Server: online test copy

27 December 2026. **The test copy is online and works.** Brio's own default server is unchanged, nothing was released, nothing was paid.

The address is not written in this file: the project is public, and strangers could use up the free day.
The owner has it. It is also on the Cloudflare dashboard under **Workers & Pages → brio-party-staging**.

## 1. What is running

| | |
|---|---|
| Name | `brio-party-staging`, a test copy of its own |
| Plan | Workers **Free**. Checked: Cloudflare refused a setting that only paid plans have |
| Parts | One small program (40 KB), one sleeping room per party, one counter for the open rooms |
| Logs | Off. Preview addresses: off |
| Sign-in on this PC | Limited to reading the account and managing Workers. No access to billing or domains |

## 2. What changed before it went online

- **One network can keep 5 rooms open**, out of 25 in all. Before, one person could have taken every room. For this the room counter keeps a scrambled form of the network address, only while the room exists.
- **Unencrypted use is refused.** The free address also answered plain `http`; a party over it could have been read along the way. A home network may still use it.

## 3. Test results

Everything ran from the owner's PC, so all devices shared one internet connection.

| Test | Result |
|---|---|
| Server tests on this PC | 36 of 36 passed |
| ReChord 1.32.6's own published party code, online: phone with phone, phone with Brio, Brio with phone | 3 of 3 passed |
| Brio 1.23.1, the same program as in the installer, on a test profile: address entered, saved, **Test** pressed | "Party server online · 408 ms" |
| A button reaches the other app | 113 ms in the middle of 12 tries, 2.2 s at worst |
| Nobody does anything for 40 s, then a button | Connection stayed open, party complete, 0.4 s |
| Connection lost and back | Same song, same place, same queue |
| Private song addresses, passwords in links, file paths, tokens | None reached the other device; private songs are refused |
| Flood of messages | Only the flooding connection is ended |
| Removed person tries to come back | Refused |
| Everybody left | Room deleted after about 2 minutes; a late app is told so |
| Faked network address | Blocked by Cloudflare itself |
| A party of 10 minutes with 117 buttons pressed | Never disconnected. Middle 92 ms, 9 of 10 under 0.42 s, worst 0.75 s |
| The server gets new code during a party (twice) | Nobody was cut off, no answer lost |
| One network opens many parties quickly | Stopped at 5 open parties |
| Guessing party codes | Stopped after 31 tries in a minute. So Cloudflare's limits do work on the Free plan |

"Phone" here means ReChord's real party code running on this PC. **No Android device has been used yet.**

### Again on 28 December 2026, with the newest apps

The server was not touched: still the version of 27 December, 16:38, and the server's code in the project has not changed since.

| Test, online | Result |
|---|---|
| ReChord 1.32.6 and Brio for Windows, each hosting and joining | 3 of 3 |
| The iPhone's party code as guest of ReChord and of Windows, and as host of both | 3 of 3 |
| The same six with Brio for Android 1.23.5 in place of ReChord | 6 of 6 |
| The live test: encryption, privacy, sleep, coming back, flood, removal, clean-up, limits | 3 of 3 |
| A button reaches the other app | 77 ms in the middle of 12 tries, 106 ms at worst |

**29 December 2026:** it answers, refuses unencrypted use, and is still the version of 27 December. The parties were not run again, because neither the server nor the party code has changed.

All of it ran on the owner's PC with the apps' real party code. For the iPhone, Apple's network code and player were replaced by stand-ins.
**A party between real devices is still to be tried.** A server restart cannot be tried online; on this PC the apps came back by themselves.

## 4. Watching the use

1. Open the Cloudflare dashboard → **Workers & Pages** → **brio-party-staging**. The metrics page shows requests and errors.
2. For the parties: **Durable Objects** → the `PartyRoom` entry → **Metrics**. It shows the last 24 hours.

| What you see | Meaning |
|---|---|
| Worker requests far below 100,000 a day | Normal |
| Room messages | The dashboard shows **every** message. For the limit, Cloudflare counts 20 messages as 1 |
| Worker requests above 50,000 on one day | Look closer: either many parties, or somebody is misusing it |
| Many errors | Tell me the time it happened |

The free day starts again at **8:00 in the morning** (Philippine time). When it is used up, parties stop until then. The music on each device keeps playing, and it **cannot cost money** on the Free plan.
Never press "Upgrade" or "Switch to a paid plan" on those pages; nothing here needs it.

## 5. Switching it off

- **Pause:** Workers & Pages → brio-party-staging → **Settings → Domains & Routes** → `workers.dev` → **Disable**. The same place switches it on again. A new deployment from this project also switches it on again.
- **Remove for good:** in `party-server`, run `npx wrangler delete`. It asks first. Open parties are lost; nothing else is affected.
- **After a change in the code:** in `party-server`, run `npm run deploy`. Going back to older code: check it out and run the same command.
- **Sign this PC out:** in `party-server`, run `npx wrangler logout`.

## 6. Making it the real server (needs the owner's yes)

**Why Brio says the party server is switched off:** the address every Brio and ReChord uses by default belongs to somebody else, and its owner suspended it.
Checked on 28 December 2026: HTTP 503, "This service has been suspended by its owner". Nobody but that owner can bring it back, and no change in Brio can.

Nothing below was done. It stays free as long as nobody presses "Upgrade".

**No second server is needed.** The one that is online is the one to make public: its code and settings are the project's own, and
everything in section 3 was tested on it. A second one would share the same free day and the same limits, and gain nothing.

1. Say yes to making its address public. From then on strangers can find it and use up the free day; it still cannot cost money.
2. Optional: a nicer name. The word "staging" stays in the address, because Cloudflare ties the name to the server. Another name means another server, tested again, and this one removed.
3. Run the live test once more. Fill in the address:

```powershell
$env:PARTY_SERVER = "https://ADDRESS"; npm run test:online
```

4. **Your own builds only:** write `LISTEN_TOGETHER_SERVER=https://ADDRESS` into `local.properties`. That file never leaves this PC. Windows and Android take it at the next build.
5. **For everybody:** the same address in `gradle.properties`, line `listenTogetherDefault`, and a new release. The address is public from then on.
6. The iPhone app has no address built in. Listeners type it in **Library > Listen together**.

Until then every app can use the test copy: type its address into the custom server box.

## 7. Android tests still to do

Follow [the tablet guide](brio-tablet-party-guide.md), the **online way**. No Wi-Fi or firewall settings are needed. The most important ones:

- [ ] ReChord accepts the `https://` address and shows the server as online
- [ ] Tablet starts, Brio joins; then Brio starts, tablet joins
- [ ] The song, play, pause, skipping and queue match on both, by ear
- [ ] Tablet screen off for 10 minutes: the party goes on
- [ ] Wi-Fi off and on again; change from Wi-Fi to mobile data
- [ ] The invite link opens ReChord in the right party
- [ ] A friend in another place joins
- [ ] A phone with an older Android version joins

## 8. Not proven yet

- Real Android devices, mobile networks, and people in different places. The delay there will be different.
- A real party on screen in Brio. It needs a YouTube Music sign-in, which the test profile does not have.
- Reaching the daily limit for real. The message for it is built and was only tried on this PC.
- The 20 to 1 counting is what [Cloudflare's price page](https://developers.cloudflare.com/durable-objects/platform/pricing/) says; the dashboard does not show the counted number. So the limit of 25 rooms stays.
- A server that really goes down during a party. Both apps come back by themselves when it is stopped **on this PC**; online it cannot be stopped on purpose.
- Many parties at the same time. That was not load-tested, to spare the free day.
- Somebody determined can still use up a free day. The harm is a pause until 8:00 AM.

Sources: [prices](https://developers.cloudflare.com/durable-objects/platform/pricing/), [free limits](https://developers.cloudflare.com/workers/platform/limits/), [metrics](https://developers.cloudflare.com/durable-objects/observability/metrics-and-analytics/), [switching the address off](https://developers.cloudflare.com/workers/configuration/routing/workers-dev/).
