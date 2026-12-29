# Google sign-in on iPhone and iPad

**The number is set, the next build will hold it.** The owner made it on 29 December 2026, and it stands on GitHub as the variable
`BRIO_GOOGLE_CLIENT_ID`. Versions up to 0.3.0 (11) do not have it and go on saying "Google sign-in is not set up". Nobody has signed in yet.

**Checked on 29 December, without signing in**

| What | Result |
| --- | --- |
| Brio's own request to Google | Google opens its sign-in page |
| The way back: the number turned round, then `:/signed-in` | Accepted. Another address is refused (`redirect_uri_mismatch`) |
| Permission: `youtube.readonly` and nothing else | Accepted. Whether the project lists it, only a real sign-in shows |
| The number at Google's token service | Known. No secret and no bundle ID is asked for |
| Sideloading changes the bundle ID | Brio never sends it, and Apple's sign-in window needs nothing for the way back in the app's settings. So it should not matter; a real sign-in has to prove it |
| Where the sign-in is kept | Only in the keychain, on this device only, not in backups, never logged. The short pass for one hour stands in memory alone |

The keychain belongs to the Apple account that signs the app. Always use the same one in Sideloadly; with another, Brio asks to sign in again.
In the Google project do not switch on **App Check** for this client: a sideloaded app could not pass it.

## What it does

Profile picture → **Add account** → Google's own page, in Apple's secure sign-in window → choose account and profile there → Brio shows
the picture and name → **Use this profile** → back in Brio. Several profiles, switching and signing out work from the same card as on Android.

- Brio never sees the password. It gets a permission that can **only read** YouTube playlists and liked videos.
- That permission stands in the iPhone's keychain, on this device only, not in backups. Signing out deletes it and gives it back to Google.
- Names and pictures are asked again every day and never kept longer than 30 days. Lists are forgotten when Brio closes.

## What it cannot do, and why

Android signs in on a web page inside the app and uses YouTube Music's private interface with the cookies. Google forbids both, so it was
**not** copied. The official way gives less:

| Wanted | On the iPhone |
| --- | --- |
| Playlists, liked videos | Yes, to look at and play |
| Search | Yes, music videos. Google allows 100 searches a day **for all users of Brio together** |
| Discovery | Popular music in your country. No personal mixes, Home shelves or radio: no official access |
| Playing | YouTube's own player, with picture and ads, while it is on the screen. It stops when you leave the page or lock the phone |
| Background, sound only, downloads, equalizer, machines, pipeline for YouTube | **Not allowed** by YouTube's rules for apps |
| History, uploads, YouTube Music's own library, Premium | No official access |
| Changing playlists or likes | Left out: it would need a wider permission |

## Set it up (done on 29 December 2026, kept for a new project)

Do this with the Google account that shall own Brio. The names of the pages change now and then.

1. Open `console.cloud.google.com`, make a project called **Brio**. No billing account is needed.
2. **APIs & Services > Library**: find **YouTube Data API v3**, press **Enable**.
3. **Google Auth Platform**: name **Brio**, your support address, audience **External**.
4. **Data access**: add the scope `https://www.googleapis.com/auth/youtube.readonly` and no other.
5. **Audience > Test users**: add the accounts that may try it, up to 100.
6. **Clients > Create client**: type **iOS**, bundle ID `io.github.dodzminic.brio`. There is no secret. Copy the **Client ID**, it ends in `.apps.googleusercontent.com`.
7. On GitHub, `Dodzminic/Brio` > Settings > Secrets and variables > Actions > **Variables**: new variable `BRIO_GOOGLE_CLIENT_ID` with that ID. It is not a secret; every copy of the app holds it. Or paste the ID into the chat and let Claude do this step:

```powershell
gh variable set BRIO_GOOGLE_CLIENT_ID -R Dodzminic/Brio --body "NUMBER-LETTERS.apps.googleusercontent.com"
```

8. Build a new IPA (a new `ios-trial-...` tag).

**29 December 2026, second client:** the number set today was made for the old app ID with `.trial`. The next build is
`io.github.dodzminic.brio`, so steps 6 and 7 are done once more with that ID, **before** the build. Keep the first client until sign-in works in the new app.

## Try it

- [ ] Add account, choose a profile, "Use this profile": picture at the top right
- [ ] Press Cancel on Google's page: Brio simply stays as it was
- [ ] A Google account with a brand channel: does Google let you choose it?
- [ ] A second profile, switching, signing out
- [ ] Close Brio and open it again: still signed in
- [ ] Playlists, liked videos, search, popular music
- [ ] A video plays; Brio's own music pauses; lock the phone: the video stops
- [ ] Remove Brio at `myaccount.google.com/permissions`: Brio says the sign-in has ended

While the project is in **Testing**, Google ends every sign-in after **7 days**. That is not a fault of Brio.

## Before the public may use it

1. **Google's verification** of the app. It wants a home page, a privacy policy on a web address of yours ([a draft is ready](brio-privacy-draft.md)) and probably a short video. Without it, Google shows a warning and allows 100 users in all.
2. **YouTube's logo** beside its lists. Brio writes "From YouTube" now; the official picture has to come from YouTube's brand page.
3. More searches than 100 a day need a request to YouTube, with a check of the app.
