# Contributing to SafeGuard

Thanks for helping improve SafeGuard!


## Reporting Bugs

Please open an issue on the [issue tracker](https://github.com/bardiatheguy/SafeGuard/issues) and include:

- Your **Android version** and **phone model**

- Which **browser or app** was involved

- Steps to reproduce the issue

> In SafeGuard, you can head to **Settings → About** and tap the copy button to copy your device/app info automatically.


## Translations

If you'd like to help translate SafeGuard into another language:

1. Copy `app/src/main/res/values/strings.xml`.

2. Place your translated file in `app/src/main/res/values-<lang>/strings.xml` (for example, `values-es` for Spanish or `values-de` for German).

3. Open a pull request. If you're not comfortable with Git, you can open an issue and attach the translated `strings.xml` file.


## Pull Requests

- For bug fixes or small tweaks, feel free to open a pull request directly against `main`.

- For larger features or UI changes, please **open an issue first** so we can discuss it beforehand.

- Keep PRs focused on one change at a time and match the existing code style.

- Please don't add internet permissions, analytics, or third-party tracking SDKs. SafeGuard is strictly offline.
