# Release signing: an APK you can hand to players

Players install Party Sheet straight from an APK file (no Play Store). Android only
lets an update install over the old app if both are signed with **the same key**.
Debug builds don't give you that: every GitHub Actions run makes a new throwaway
debug key, so a new debug APK won't install over an old one, and uninstalling
deletes the player's characters. So releases are signed with one key you keep forever.

You do steps 1 to 3 once. After that, every push to GitHub builds a signed APK.

## 1. Make the key (once, on your PC)

`keytool` comes with every JDK, including the one bundled with IntelliJ. Open
PowerShell and run (adjust the IntelliJ folder name to your version, or use a JDK
under `C:\Users\<you>\.jdks\...\bin\keytool.exe`):

```powershell
mkdir $HOME\keys
cd $HOME\keys
& "C:\Program Files\JetBrains\IntelliJ IDEA 2025.3\jbr\bin\keytool.exe" -genkeypair -v `
  -keystore partysheet-release.jks -alias partysheet `
  -keyalg RSA -keysize 4096 -validity 10000
```

It asks for a password and then for a name, organisation etc. (anything is fine,
players never see it). If it asks for a separate key password, use **the same
password** (this keystore type uses one password for both).

**Back up `partysheet-release.jks` and the password** (password manager, cloud
drive). If you lose either, you can never ship an update that installs over the
current app: every player would have to export their characters, uninstall and
reinstall. Never put the file inside the repo folder; `.gitignore` blocks `*.jks`
anyway, but keep it in `$HOME\keys`.

## 2. Let GitHub Actions sign builds (once)

Turn the key file into text and copy it to the clipboard:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\keys\partysheet-release.jks")) | Set-Clipboard
```

On GitHub, open the repo, then **Settings → Secrets and variables → Actions →
New repository secret**, and add these four:

| Name | Value |
| --- | --- |
| `PARTYSHEET_KEYSTORE_BASE64` | paste the clipboard from the command above |
| `PARTYSHEET_KEYSTORE_PASSWORD` | the password |
| `PARTYSHEET_KEY_ALIAS` | `partysheet` |
| `PARTYSHEET_KEY_PASSWORD` | the password (same one) |

GitHub never shows secret values again, not even to you, and they aren't given
to pull requests from forks.

## 3. Build signed on your own PC (optional)

Create `keystore.properties` in the project root (next to `settings.gradle.kts`;
it's git-ignored). Use forward slashes in the path:

```properties
storeFile=C:/Users/<you>/keys/partysheet-release.jks
storePassword=your-password
keyAlias=partysheet
keyPassword=your-password
```

Then in IntelliJ open the Gradle tool window and run **app → Tasks → build →
assembleRelease**, or in the terminal `.\gradlew.bat :app:assembleRelease`.
The APK is `app\build\outputs\apk\release\app-release.apk`.

## Getting the APK to players

1. Push to GitHub. Open the **Actions** tab, click the run for your commit and
   download **party-sheet-release-apk** under Artifacts. It's a zip containing
   `party-sheet-<version>.apk`. (Artifacts are kept 90 days. For a permanent
   link, create a Release on GitHub and attach the APK.)
2. Send the APK however you like (Discord, Google Drive, WhatsApp).
3. On the phone, open the file. Android asks to allow installing apps from that
   app (the browser, Drive, Discord...): allow it. Play Protect may say the app is
   from an unknown developer: tap **More details → Install anyway**.

## Shipping an update

- Raise `versionCode` (by 1) and `versionName` in `app/build.gradle.kts`.
  Android refuses an APK whose `versionCode` isn't higher than the installed one.
- Push, download the new APK, send it. Players open it and tap **Update**; their
  characters stay.

## Switching over from debug APKs

Anyone who installed a debug APK before this has an app signed with a different
key, so the first signed release won't install over it ("App not installed" or
"package conflicts"). Once only: export characters, uninstall the old app,
install the release APK, import the characters again.

Debug builds now install as a separate app, "Party Sheet (debug)"
(`com.dndapp.partysheet.debug`), so testing never touches the players' version
on your own phone.
