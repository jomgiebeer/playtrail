# Playtrail for Android

An Android app that follows what you play on your phone and sends it to Playtrail. It works with Spotify, YouTube Music, Tidal, Deezer, Apple Music, SoundCloud, Amazon Music and TuneIn. Regular YouTube videos are never counted.

It needs Android 10 or newer on a 64-bit ARM phone (almost every phone from 2019 on).

## Three ways to use it

The app is in Dutch for now. When you open it for the first time, you choose one:

- **Mijn eigen server** (your own server): the phone sends your listens to Playtrail on your NAS. Fill in its address, your password and, if you are not the main user, your username. The app makes its own API key named `Playtrail Android`. Your password is not stored.
- **Op deze telefoon** (on this phone): Playtrail itself runs on the phone, with your data on the phone. With the Quick Settings tile **Thuisnetwerk** (home network) others on your Wi-Fi can open it at port 4110. It is off by default.
- **Demo bekijken**: look around with a made-up history. Nothing is saved.

You can come back to this choice with the app shortcut **Startmenu** (press and hold the app icon).

### Behind Cloudflare Access

If your server is behind Cloudflare Access, the app cannot use the login page. Ask the owner of the domain for a **service token** and an Access policy with the action **Service Auth** for it. Fill in its Client ID and Client Secret in the app. The app sends them only to your own server.

## Following your music

Tap **Koppel Spotify** on Home, or **Doorgaan** in the start menu, and allow notification access for Playtrail. The app reads which song is playing from the media notification. No Spotify login is needed.

- A song counts after half of it (at least 30 seconds, at most 4 minutes), like Last.fm and ListenBrainz.
- The song that is playing shows as **Nu** (now) on Home.
- Without internet, listens wait on the phone and are sent later.
- In the start menu, **Meeluisteren** (listening along) shows the last song sent or the last error, and has a switch for each app.
- The app asks once to be left out of battery optimisation, so Android does not stop it in the background.

## Build it yourself

You need Go (see `app/go.mod`), JDK 17 and the Android SDK with build-tools 35 and platform 35. Gradle is not used. From Git Bash or any bash:

```bash
bash android/build.sh
```

The APK is `android/build/playtrail.apk`. The first build makes a signing key `android/playtrail.keystore`; it stays local and is never committed. Keep it: an update signed with another key cannot replace the installed app.

The build makes the Go server as `libplaytrail.so` for arm64 and puts it next to a small Java app with a WebView. The server code is the same as on the NAS; only these parts are Android-specific:

- `app/cmd/playtrail/dns_android.go`: Android has no `/etc/resolv.conf`, so the app passes the phone's DNS servers in `PLAYTRAIL_DNS`.
- `PLAYTRAIL_HOST` (in `serve.go`): `127.0.0.1` keeps the server on the phone private until **Thuisnetwerk** is on.
- The `Playtrail Android` key sends for several players, so its listens keep the player from the payload (`PhoneKeyLabel` in `lb.go`).
- Home shows **Connect Spotify** (Dutch: Koppel Spotify) instead of the usual first step when the page runs inside the app (`window.PlaytrailAndroid`).

## Tested

Tested by hand on a Samsung Galaxy S25 Ultra (Android 16) with Spotify, against a Playtrail server behind Cloudflare Access as a second user:

| What | Result |
|---|---|
| Linking to a server with username, password and service token | Works; the key is made and listens arrive with the Spotify logo |
| Wrong password, missing username, service token not accepted, Cloudflare login page | Each shows its own clear message |
| Listens while the app is closed and removed from Recents | Arrive |
| Now playing | Shows as **Nu** on Home |
| Status line in the start menu | Shows the last song sent and when |
| Switching Spotify off, then on | Nothing is sent while off, also not the song that is playing; sent again after |
| Battery optimisation | Asked once; after you allow it the button is gone |
| **Thuisnetwerk** tile | Turns sharing on and off; grey when the app uses your own server |
| Regular YouTube video | Not counted |

Not tested yet: the offline queue after a long time without internet, a phone restart, and other phone brands, which may stop background apps more strictly.

`go test ./...` covers the server part (`TestPhoneKeyKeepsPlayerName`). The Java app has no automated tests.
