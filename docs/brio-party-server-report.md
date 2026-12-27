# Brio Party Server: step 1 report

27 December 2026, branch `brio-atmosphere`, folder `party-server/`. **Runs only on this PC. Nothing is online, no account was made, Brio's server address is unchanged.**

## 1. Result

- The server from the [plan](brio-party-server-plan.md) is built and passes its tests.
- **ReChord 1.32.6's own party code, exactly as published, works with it.** It was taken from Git untouched and run on this PC: phone with phone, phone with Brio, Brio with phone.
- A real phone has not joined yet. That is step 2, part 4 below.

## 2. What was tested

| Test | Result |
|---|---|
| The rules of a room: 21 tests, among them 20,000 random commands | Pass |
| The whole server with real connections: 14 tests | Pass |
| The apps' own code against the server: 4 parties | Pass |
| 125 connected apps in 25 rooms on this PC | A button press reached everybody in 1.3 ms (middle), 4.2 ms at worst, without any internet in between |
| Trial build for Cloudflare, not sent | 39 KB |

The app parties covered: the custom server box, the button on the invite page, create, preview, join, play, pause, jump, next, previous, adding, moving, removing and clearing songs, AutoPlay, party size,
"only the host controls", host leaving, coming back, removing somebody, a server restart in the middle of a song, and a room that no longer exists.

- **In step:** two apps worked out the same song position to within 60 ms. Both ran on one PC; this says nothing about phones on mobile data.
- **Restart:** both apps came back by themselves to the same song and position.
- **Dead room:** both apps left by themselves. With the old server they keep trying for ever.

**What stood in for Android:** its settings storage, network status and sign-in. The connection code, messages, clock and link reading are the app's own. The music player and the screens were not part of it.

## 3. Safety, as built

- Each member gets a random token. The server keeps only its hash.
- **Private sources cannot leak.** Files, SMB, WebDAV, Jellyfin and any web address as a song ID are refused; unknown fields are dropped; pictures pass only from public picture services. A test looks for planted passwords, addresses and tokens in everything the other app receives.
- Per network address and minute: 5 new rooms, 30 joins or previews, 60 connections. Per member: 30 messages at once, then 5 a second; 25 controls at once, then 3 a second. A flood ends that connection only.
- At most 25 rooms for now. An empty room goes after 2 minutes, any room after 12 hours, silent connections after about 15 minutes. Everything in it is deleted.
- No log. Pages of other websites are refused.

## 4. Your tablet or phone test (step 2)

Follow [the tablet guide](brio-tablet-party-guide.md), step by step. It needs ReChord 1.32.1 or newer and the same Wi-Fi as this PC. Nothing goes on the internet, and no
security setting of the tablet changes.

Three things were found while it was written (27 Dec 2026):

- **The Wi-Fi of this PC is set to Public.** Allowing "private networks only", as this page said before, would have kept the tablet out. The guide sets the home Wi-Fi to Private first.
- **The local server opened Cloudflare's own inspection pages**, which can list its rooms. A request that named another address was already refused; they are switched off now all the same (`local.env`).
- **A slow flood was never disconnected**, only refused message by message, because every accepted message forgave all the refused ones. Fixed, with a test.

The server's own tests: 35, all pass.

## 5. Trusted HTTPS for older phones

ReChord before 1.32.1 accepts only `https://` with a certificate Android already trusts. What was looked at:

| Way | Verdict |
|---|---|
| Home-made certificate | Does not work: ReChord trusts only Android's built-in list. Changing that would mean changing the app or weakening the phone, so no |
| Cloudflare's free address (`workers.dev`) | **Recommended.** Trusted certificate, works from anywhere. This is step 3 |
| Temporary Cloudflare tunnel to this PC | Trusted and free without an account, but it opens this PC's server to the internet and needs another download |

The last two put the server online, so both wait for your approval.

## 6. Open points

**The online test copy has its own report: [brio-party-server-online.md](brio-party-server-online.md).**

- Whether Cloudflare counts messages 20 to 1 for the free limit. Its price page says so, the dashboard does not show it; so 25 rooms stay the limit.
- Real delay from phones, mobile networks, and how rooms behave when Cloudflare moves them.
- The local copy does not count Cloudflare's daily limits, so the answer "over the free limit" is built but was not seen for real.
- Somebody determined can still use up the free day. The cost is a pause until 8:00 AM, not money.
- Brio's own changes (invite links, a different made-up ID per server, asking for a name) belong to step 4 and are not made.
