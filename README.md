# SafeGuard

Block websites, keywords and apps on Android. Lock the settings so you won’t bypass them on a bad day.

<p align="center">
  <img src="screenshots/websites.png" width="23%" alt="Websites tab">
  <img src="screenshots/apps.png" width="23%" alt="Apps tab">
  <img src="screenshots/locks.png" width="23%" alt="Locks tab">
  <img src="screenshots/warning.png" width="23%" alt="Warning screen">
</p>

Most blockers are easy to bypass. You open the app, flip the switch off, and you’re back where you started. SafeGuard blocks things like the other apps, but it makes the blocks hard to take off. Locks run on timers and there’s no cancel button. The app can guard its own permissions, refuse to be uninstalled, and won’t be fooled by normal cheating methods, like changing the phone’s clock.

Trusting apps like these with so many sensitive permissions is hard. I’ve made this app completely open-source, so you can check the code for yourself and rest assured that it doesn’t have any malicious purposes. It doesn’t have any internet permission, and it’s completely offline, meaning you won’t see any ads or any pop-up asking you to create an account. The only activity history it records is the log of blocked items, which is wiped after 24 hours.

That is why I decided to build SafeGuard with the help of Claude. There are already few to no apps out there that can actually provide this level of control and blocks that make it hard to bypass, and among the ones that exist, none are open-source and trustworthy. I wanted to build something that will be of actual help to those that need it.

I’m actively trying to add support for more languages. If you’d like to help translate SafeGuard into other languages, feel free to open an issue or a pull request.

## What it does

### Websites

The first tab is for the websites. You add a domain or a keyword. SafeGuard watches the address bar of your browser. If what’s in there contains one of your entries, a warning screen will cover the page. Closing the screen sends the browser to google.com (or your website of choice).

* Pasting a full link is fine. `https://www.github.com/safeguard` gets saved as `github.com`.
* Matching is plain text against the address bar, so a keyword also catches search queries and paths. For example, the keyword `bet` will also match `alphabet`.
* The list can be searched, copied item by item, exported to a `.txt` file and imported again (one entry per line).
* Chrome, Samsung Internet, Firefox, Edge, Brave, DuckDuckGo and Opera work out of the box. For other browsers, the app tries to find the address bar on its own. If yours isn’t picked up, open an issue.

### Apps

The second tab is for apps. Apps can be added in one of the two lists. Temporary apps are only blocked while the App Blocker switch is on, and you can remove them whenever you want. Permanent apps are blocked all the time and can’t be removed from inside SafeGuard, unless you uninstall the app. Be careful which app you add to the Permanent list. For example DO NOT add system apps to the Permanent list.

You can type an app’s package name manually, or tap the search icon and search through your installed apps. Note that apps without a launcher icon don’t show up in the picker. Opening a blocked app brings up the same warning screen, and closing it throws you back to the home screen.

### Locks

This tab is the main part of the app. You pick a duration for the lock (up to 30 days), and it runs until the timer runs out. These are the locks:

* **Uninstall Lock:** When active, it gives SafeGuard device admin permissions, which is only used to prevent the app from being uninstalled or force-stopped from Android’s app settings. You can turn it off again as long as List Lock isn’t running.
* **List Lock:** When active, it prevents you from making changes with the purpose of bypassing a block. While it runs, you won’t be able to remove entries from the website or app lists, turn off the App Blocker or other locks, or change the bypass duration.
* **Settings Lock:** When active, it prevents you from disabling the accessibility service, the "Display over other apps" and the device admin permissions (if you use the Uninstall Lock). Only the permissions you have given the app are blocked. If you turn off any of them, a full-screen curtain covers everything with a button that takes you to the respective settings section for you to turn it back on. The curtain will cover the screen until you do so.
* **Temporary Bypass:** It is a "Pause Detection" button that switches website and app detection off for the selected duration (15 seconds by default). It exists for the times you actually need to open something briefly settings.
* **Telegram Chat Page Block:** SafeGuard can’t detect websites that have been opened by apps in their in-app browsers. A popular example is Telegram’s in-app browser. This lock exists to prevent the user from re-enabling Telegram’s browser by blocking access to that specific section in settings.
* **App Locks:** A section made for preventing access to certain apps. Unlike the previous tab, these locks only block access to the added apps for the selected duration. Telegram, Reddit and Twitter/X are already added. You can add any other app you want with "Add Custom Platform Lock" (name and package name, or pick it from your installed apps. Same as how you do it in the App Blocker tab). The app can’t be opened until the timer ends. You can remove these apps whenever their timer isn’t active.

<p align="center">
  <img src="screenshots/locks-platform.png" width="30%" alt="Platform specific locks">
</p>

### Logs

The fourth tab is the history tab. It logs everything that SafeGuard has blocked in the last 24 hours, with a timestamp and the reason (the matched keyword and the address, the app name, and so on).

<p align="center">
  <img src="screenshots/logs.png" width="30%" alt="Logs screen">
</p>

### Settings

This is the tab where you can control the app’s internal settings. They include:

**App Lock:** Protects SafeGuard itself with a PIN, a password or a pattern, with biometric unlock added for easier use. Because the app controls a lot and isn’t something you’d want to lose access to, when you create a lock, five recovery strings are generated in case you forget what you set.

The PIN, password or pattern is never stored as is. It goes through PBKDF2 with a random salt, and the result is run through an HMAC with a key that stays inside the Android Keystore. The recovery keys are encrypted with another Keystore key.

<p align="center">
  <img src="screenshots/app-lock-settings.png" width="30%" alt="App Lock settings">
  <img src="screenshots/app-lock-pattern.png" width="30%" alt="Pattern unlock screen">
</p>

**Data Management:** You can make and import a backup file from here. A restore replaces your websites, temporary apps, settings, and inactive locks. Existing Permanent apps and custom locks with an active timer are kept, so restoring a backup can’t be used to bypass an active lock.

**Blocking Defaults:** You can change the default values of the app here. For example, you can change the duration of the Temporary Bypass button (maximum of 30 seconds) or change the default message shown on the warning screens.

<p align="center">
  <img src="screenshots/blocking-defaults-setting.png" width="30%" alt="Blocking defaults settings">
</p>

## Installation

Grab the latest APK from the [Releases](https://github.com/bardiatheguy/SafeGuard/releases) page. You need Android 9.0 (API 28) or higher.

Expect a few warnings during installation. SafeGuard isn’t on the Play Store, plus it needs accessibility services, and Android is cautious about both. This app is open-source, and you can verify everything yourself and check that this app isn’t malicious.

The steps below are for Samsung phones. Other brands are covered at the end of this section.

Note that if you have activated Auto Blocker on Samsung, you have to deactivate it first to be able to install the APK. You can turn it back on after the installation.

### Installing the APK

1. Open the downloaded file. The first time, Android asks whether your browser or file manager is allowed to install apps. Allow it.
2. A Google Play Protect pop-up says the app might be harmful because it hasn’t been scanned. You can install without scanning (by hitting "More details"), and the pop-up asks for your biometric to allow the installation. Alternatively, you can hit the scan button and wait for the scan to complete and then install if you’re anxious about the app.
3. Open SafeGuard once it’s installed.

<p align="center">
  <img src="screenshots/play-protect.png" width="30%" alt="Google Play Protect pop-up">
</p>

### Turning on the accessibility service

SafeGuard can’t block anything until this permission is given. Open the Websites tab. On a fresh install it shows a red SYSTEM INACTIVE badge and a card for every permission that’s missing.

<p align="center">
  <img src="screenshots/setup.png" width="30%" alt="First run permission cards">
</p>

1. Tap the "Accessibility Service is Disabled" card. Android opens its accessibility settings.
2. Find SafeGuard in the list (on Samsung it’s under Installed apps), then try enabling the permission.
3. Android might block it with a "Restricted setting" message. That’s the protection Android 13 and newer puts on apps that are installed from outside a store. Go to Settings > Apps > SafeGuard, tap the three dots in the top right corner and choose Allow restricted settings. If the option isn’t in the menu, go back and try the accessibility switch once more first. It usually only shows up after Android has blocked it once.
4. Back in the accessibility settings page, turn SafeGuard on. If the permissions are granted, the red SYSTEM INACTIVE badge then turns into a green SYSTEM ACTIVE label.

<p align="center">
  <img src="screenshots/restricted-settings.png" width="30%" alt="Allow restricted settings menu">
</p>

### Device Admin (optional)
Device admin is optional, and it’s only used for the Uninstall Lock. You can turn it on from the Locks tab. On Samsung phones, you have to switch Auto Blocker off first if it’s on (you can find it by searching for it in the settings). You can turn it back on afterward.

### Other phones

These steps are from a Samsung phone. Pixel, Xiaomi, OnePlus and other Android phones show the same kinds of warnings, just with different wording and in different menus. If yours shows something that isn’t covered here, or if you have specific questions about the installation process on your phone, open an issue with a screenshot and I will add it to the guide.

Some brands also have their own battery manager and restrictions. If blocking stops working after a while, look through those settings.

### Developer verification

Google is rolling out developer verification for Android devices. As of late 2026, it’s active in Brazil, Indonesia, Singapore, and Thailand, with a global rollout (including direct APK installs) planned for 2027.

If your phone blocks the installation because the developer isn’t verified, you have two ways to install SafeGuard (or any other APK) anyway:
* Use Android’s **Advanced Flow** (a one-time setup in Developer Options that lets you sideload apps from unverified developers after acknowledging the risks).
* Install the APK over **ADB**.

## Permissions

| Permission                  | What it’s for                                                                                            |
|-----------------------------|----------------------------------------------------------------------------------------------------------|
| Accessibility service       | Reads the browser’s address bar and checks which apps are in the foreground. This is how blocking works. |
| Display over other apps     | Lets the Settings Lock draw its curtain.                                                                 |
| Device admin                | Used for the Uninstall Lock only.                                                                        |
| Ignore battery optimization | Stops Android from killing the service.                                                                  |
| Foreground service          | Shows a low-priority notification (if notifications are allowed) while a Settings Lock is running.       |
| Biometrics                  | Optional fingerprint or face unlock for the app.                                                         |
| Boot completed              | Restarts the Settings Lock watcher after a reboot, only if the lock is still running.                    |

## How it works

For those who are curious, and for anyone who wants to read the code.

`MyAccessibilityService` gets an event whenever a window changes in any app. Each time, it checks the foreground app against your app lists and the running locks, and if that app is a browser, it reads the address bar. Known browsers are read by their view ID. For the rest, it scores every text field on screen (view ID, content description, whether the text looks like a URL, whether it’s editable), picks the best one and caches the ID for 15 days so it doesn’t need to scan again. Samsung Internet gets a short polling loop on top of that (20 checks, 200 ms apart).

The Settings Lock is handled by a separate foreground service, `AccessibilityGuardService`. While a lock is running it checks twice a second whether the accessibility service, device admin and overlay permission are still on, and shows the curtain if one isn’t. It draws that curtain with whichever of the two overlay methods is still available, so revoking one of them doesn’t get you out of it.

Settings and lock timers live in SharedPreferences, and the log lives in a small Room database. `TimeCheatReceiver` handles clock changes.

## Limitations

SafeGuard makes cheating as hard and annoying as possible, but still not impossible. There are still things that it can’t touch to prevent you from uninstalling the app or removing certain permissions. I won’t tell you the ways to bypass the app, but if you’re having issues removing the app from your device or if you’re stuck in a loop, open an issue, and I’ll get in touch with you as fast as possible. A few more things to know:
* With no Settings Lock running, anyone can switch the accessibility service off in Android’s settings and the blocking stops.
* Browsers change their internals now and then. If blocking stops working in one after an update, open an issue.

## Building

You need Android Studio. Clone the repo, open the folder, let Gradle sync and run it on a device.

```
git clone https://github.com/bardiatheguy/SafeGuard.git
```

From the terminal:

```
./gradlew assembleDebug
```

## Contributing

Bug reports and ideas go in the [issue tracker](https://github.com/bardiatheguy/SafeGuard/issues). For bugs, include your Android version, your phone model, the browser or the app involved and what you did. The About page in the app’s settings has a button that copies them for you. A lot of this is device specific, so those details save a lot of time.

Pull requests are welcome. Smaller ones are easier to review, and for anything big it’s worth opening an issue first so we can talk about it. Try to match the style of the code around your change.

## Donating❤️

SafeGuard is free and open-source, and it will stay that way forever. I built it to be of actual help to those who need it. If it helped you, and you’d like to support it, you can send crypto to one of the addresses below. The app’s behavior won’t change even if you don’t make a donation.

| Coin            | Network                           | Address                                                                                           |
|-----------------|-----------------------------------|---------------------------------------------------------------------------------------------------|
| Bitcoin (BTC)   | Bitcoin                           | `bc1q8ent9dhs870vu2gx3lvqpt74nskmcpg2ffq72s`                                                      |
| Ethereum (ETH)  | Ethereum, Base, Arbitrum, Polygon | `0xb326eFb6CC4D8B8aAe69cc28CFa0e879FDAF9665`                                                      |
| USD Coin (USDC) | Ethereum, Base, Arbitrum, Polygon | `0xb326eFb6CC4D8B8aAe69cc28CFa0e879FDAF9665`                                                      |
| USD Coin (USDC) | Solana                            | `8uymLM8FEMHsNdzNeKUoGDzF69nUE9vhiaMcYCxd4smb`                                                    |
| Tether (USDT)   | TRC-20                            | `TYn6373reGjW7bRVLg2KrGH7fVPiCEp2ie`                                                              |
| Monero (XMR)    | Monero                            | `89WvFD2EfLA4SwvRXEyn3iBHyNT1zDdNE8ghzjyhBNnpToqV3H5pJJX98Q7R5jhQkdWhMafprpC44Nau1HpkaLYLMEMSxTg` |

These are the only addresses I use. Check that they match the ones in the app (Settings > About) before you send anything. If they don’t, the APK that you have isn’t mine, so don’t send anything and open an issue. Also double-check the network. Funds sent on the wrong network can’t be recovered.

## License

SafeGuard is licensed under the GNU GPLv3. See [LICENSE](LICENSE) for the full text.
