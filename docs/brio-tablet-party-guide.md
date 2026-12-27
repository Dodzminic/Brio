# Test Listen Together on your Honor Pad 10 Pro

Your tablet runs the normal ReChord app. Your PC runs Brio **and** the party server. Everything stays inside your own Wi-Fi: nothing goes online, and nothing is changed in ReChord or in the tablet's security settings.

Do the steps in order. Each one ends with what you should see.

## What you need

- ReChord **1.32.1 or newer** on the tablet, signed in. The server was tested with ReChord 1.32.6.
- Brio 1.23.1 on the PC, signed in. The same account on both is fine.
- Both on the **same home Wi-Fi**. Not a guest network: those often keep devices apart.
- The PC plugged in, so it does not go to sleep during the test.

## Part 1: get the PC ready

**1. Tell Windows that this is your home network.** Your Wi-Fi is set to *Public* now, and then Windows hides the PC from the tablet.

Windows **Settings → Network & internet → Wi-Fi → (your network) properties → Private network**.

Only do this on your own Wi-Fi at home. You can set it back to *Public* after the test.

**2. Start the server.** Leave the window that shows it open.

```powershell
cd "$HOME\Documents\Projects\Brio\party-server"; npm.cmd run phone
```

You should see: `Ready on http://0.0.0.0:8787`, or a similar line with 8787.

**3. If Windows asks about the firewall**, the name is probably **workerd**. That is the server. Tick **Private networks** only, then **Allow**.

**4. Find your PC's address.** Use a second PowerShell window:

```powershell
(Get-NetIPConfiguration | Where-Object { $_.IPv4DefaultGateway }).IPv4Address.IPAddress
```

You should see something like `192.168.1.20`. **Below, always use your own number instead of this one.**

## Part 2: check the connection first

On the tablet, open the browser and go to:

`http://192.168.1.20:8787/healthz`

You should see a short line with `"ok":true`. **If you do not, stop here** and go to "If something does not work". The apps cannot connect either until this works.

## Part 3: connect the two apps

**On the tablet**

1. ReChord → tap your profile picture → **Settings → Listen together**.
2. Tap **Use your own server**.
3. Type `http://192.168.1.20:8787`. The `http://` in front is needed.
4. Tap **Test**. You should see **Online** and a number. Then tap **Save**.

**On the PC**

1. Brio → **Settings → General → Listen together**.
2. Under **Party server**, type the same address, also with `http://`.
3. Click **Save**, then **Test**. You should see **Party server online**.

## Part 4: the test

Use songs from the online catalog. A song file on your PC cannot be shared: the server never carries music, each device plays the song itself.

**Start with the tablet:** tap **Create a party**. In Brio, type the six-character code under **Join a party**, click **Look up party**, then **Join party**. The letters O and I are never used, so a round sign is always a zero.

| | Try this | This should happen | OK? |
|---|---|---|---|
| 1 | Join with the code | Both see each other's name | |
| 2 | Play a song on the tablet | Brio plays the same song at the same place | |
| 3 | Pause, play, jump and next, on the tablet | Brio follows | |
| 4 | The same, but in Brio | The tablet follows | |
| 5 | Put both next to each other and listen | They sound together, without an echo that bothers you | |
| 6 | Add, move and remove songs, on both sides | Both show the same list | |
| 7 | Turn on **Only I control the music** on the tablet | Brio cannot change the song any more | |
| 8 | Turn the tablet's Wi-Fi off for 30 seconds, then on | It says **Reconnecting…**, then comes back by itself | |
| 9 | Lock the tablet for 10 minutes while music plays | It is still in the party and still in step | |
| 10 | Let it play for 30 minutes | No stops, still in step | |
| 11 | In the party on the tablet, **Remove** Brio | Brio leaves and cannot join that party again | |
| 12 | Leave the party. Now create one in Brio and join from the tablet (**Join existing**) | Works the same the other way round | |

If something goes wrong, write down the number of the step, the time, and what the screen said. That is enough for me to look into it.

## Part 5: keep ReChord alive when the screen is off

Do this only if step 9 fails. Honor closes apps in the background to save battery. The names may be a little different on your tablet:

1. Tablet **Settings**, search for **App launch**.
2. Find **ReChord** and turn off **Manage automatically**.
3. In the window that opens, leave **Run in background** on.
4. Open the recent apps and lock ReChord there, so that clearing them does not close it.

Then try step 9 again.

## If something does not work

| What you see | What to do |
|---|---|
| The browser on the tablet finds nothing | Is the server window still open? Is the Wi-Fi *Private* now (part 1, step 1)? Is the tablet on the same Wi-Fi, with mobile data and VPN off? |
| Still nothing, and the firewall question never came or you closed it | Windows search → **Allow an app through Windows Firewall** → **Change settings** → tick **workerd**, and only **Private** next to it |
| Still nothing | Your router may keep devices apart. Look for "AP isolation" or "client isolation" in its settings |
| It worked yesterday, not today | The PC may have a new address. Do part 1, step 4 again and change it in both apps |
| **Custom server unreachable · Using default fallback** | The tablet cannot reach your PC. Go back to part 2 |
| **Listen together** is missing in ReChord | ReChord is set to **Local only**. Switch it back to **Online & Local** |
| It says there are too many tries | Wait one minute. That is the server's protection |
| "Port 8787 is already in use" | The server already runs in another window. Close that one first |

Do not turn the firewall off. It is never needed for this.

## When you are done

1. In both apps, leave the party.
2. ReChord: **Use your own server → Remove server**. Brio: empty the address box and click **Use built-in**.
3. In the server window, press **Ctrl+C**.
4. If you like, set your Wi-Fi back to *Public*.

## Not checked by me

I do not have your tablet. The server was tested with ReChord's own connection code and with Brio's, on this PC only. The connection over Wi-Fi, the sound, the Honor battery settings and how the tablet behaves with its screen off are exactly what this test is for.
