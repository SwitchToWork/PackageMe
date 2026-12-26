# PackageMe — admin access

The Hall of Fame is edited only by the owner. There is no account, no GitHub login and no network check: the
credentials below are verified inside the app.

## Credentials

| | |
|---|---|
| **Code name** | `SwitchToMonk` |
| **Password** | `BonkerUnkilBonki` |

Case does not matter for the code name; the password must match exactly.

## How to unlock

1. Open **Settings** (or **About**).
2. Tap the **version** row **seven times** in a row. A small counter appears after the fourth tap.
3. The **Admin access** sheet opens. Enter the code name and the password.
4. On success the Hall of Fame gains **Add a person**, **Edit** and **Remove**, plus **Copy the JSON for the gist**.

Taps that are more than 2.5 seconds apart start the count again, so an accidental tap cannot unlock it.

## Where the list lives

The Hall of Fame is a public gist owned by `SwitchToMonk`, in a file named `hall-of-fame.json`:

```
https://gist.githubusercontent.com/SwitchToMonk/<gist-id>/raw/hall-of-fame.json
```

The app finds the gist id by reading `https://gist.github.com/SwitchToMonk` — no API, no token, no key. Reading is
free for everyone.

Editing is local: changes are saved on the device. To publish them for all users, tap **Copy the JSON for the gist**
and paste the result into `hall-of-fame.json` in the gist.

## Data shape

```json
{
  "members": [
    {
      "login": "github-handle",
      "telegram": "telegram-handle",
      "name": "Display name",
      "helped": "What they contributed",
      "bio": "About",
      "contact": "email or anything else",
      "links": [{ "label": "Website", "url": "https://example.com" }],
      "ghAvatar": "https://…",
      "tgAvatar": "https://…"
    }
  ]
}
```

Avatars fall back to `https://github.com/<login>.png` when no stored picture is present.

## Security note

The password is compiled into the app, so anyone who unpacks the APK can read it. It gates the editing UI, not a
server: the list is a public gist, and the gist itself is only writable by its owner's GitHub account. Treat the
password as a lock on the door of the UI, not as a secret that protects data.
