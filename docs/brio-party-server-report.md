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

## 4. Your phone test (step 2)

You need an Android phone with **ReChord 1.32.1 or newer**, signed in, on the same Wi-Fi as this PC. Nothing goes on the internet, and no security setting of the phone changes.

1. In PowerShell, start the server and leave the window open:

   ```powershell
   cd "$HOME\Documents\Projects\Brio\party-server"; npm.cmd run phone
   ```

2. If Windows asks about the firewall, allow **private networks** only.
3. Find this PC's address. It is the IPv4 address of your Wi-Fi, such as `192.168.1.20`:

   ```powershell
   ipconfig
   ```

4. On the phone: Listen Together, custom server address, `http://192.168.1.20:8787` with your own number. It has to say that the server is online.
5. In Brio: the same address in the custom server box.

| Try | Should happen |
|---|---|
| Phone creates, Brio joins with the code; then the other way round | Both see each other |
| Play, pause, jump, next on each side | The other follows; the songs line up by ear |
| Add, move and remove songs | Same list on both |
| "Only the host controls" on | The guest cannot change the music |
| Remove the guest | The guest leaves and cannot come back in |
| Flight mode for 30 seconds, then off | The phone comes back by itself |
| Phone locked for 10 minutes while playing | Still in the party |
| Leave it running for 30 minutes | No dropouts, still in step |

Afterwards press Ctrl+C in the window and empty the custom server box in both apps.

## 5. Trusted HTTPS for older phones

ReChord before 1.32.1 accepts only `https://` with a certificate Android already trusts. What was looked at:

| Way | Verdict |
|---|---|
| Home-made certificate | Does not work: ReChord trusts only Android's built-in list. Changing that would mean changing the app or weakening the phone, so no |
| Cloudflare's free address (`workers.dev`) | **Recommended.** Trusted certificate, works from anywhere. This is step 3 |
| Temporary Cloudflare tunnel to this PC | Trusted and free without an account, but it opens this PC's server to the internet and needs another download |

The last two put the server online, so both wait for your approval.

## 6. Open points

- Whether Cloudflare counts messages 20 to 1 for the free limit. Only an online test can show it; until then 25 rooms are the limit.
- Real delay from phones, mobile networks, and how rooms behave when Cloudflare moves them.
- The local copy does not count Cloudflare's daily limits, so the answer "over the free limit" is built but was not seen for real.
- Somebody determined can still use up the free day. The cost is a pause until 8:00 AM, not money.
- Brio's own changes (invite links, a different made-up ID per server, asking for a name) belong to step 4 and are not made.
