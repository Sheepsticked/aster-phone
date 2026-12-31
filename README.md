<p align="center">
  <img src="docs/icon.svg" alt="Aster Phone icon" width="96">
</p>

<h1 align="center">Aster Phone</h1>

<p align="center">
  An Android SIP phone for your own Asterisk server.
  <br />
  <a href="docs/SCREENSHOTS.md"><strong>Explore the screenshots »</strong></a>
  <br />
  <br />
  <a href="https://github.com/Sheepsticked/aster-phone/releases/latest">Download</a>
  ·
  <a href="docs/TROUBLESHOOTING.md">Troubleshooting</a>
  ·
  <a href="https://github.com/Sheepsticked/aster-phone/issues">Bug Report</a>
</p>

<p align="center">
  <img src="docs/screenshots/dialer-sim-ready.png" alt="Dialer with the selected account and its SIM" width="30%">
  <img src="docs/screenshots/call-waiting.png" alt="Second incoming call during a call" width="30%">
  <img src="docs/screenshots/recents-dark.png" alt="Call history in the dark theme" width="30%">
</p>

## About

Aster Phone makes and receives calls through an [Asterisk](https://www.asterisk.org) server in your local network or
over a VPN. It has extra features for [Aster](https://github.com/Sheepsticked/aster), a GSM gateway based on Asterisk,
but does not require it.

- **Background calls:** calls arrive when the app is closed or the screen is locked, without Google services.
- **Several accounts:** use many SIP accounts at once and choose which one to call from.
- **Call waiting:** answer a second call, put the first one on hold and swap between them.
- **Mobile calls and Bluetooth:** a SIP call goes on hold when you answer a mobile call. Headsets, watches and cars can
  answer and end calls.
- **Contacts:** see names from your phone's contacts and get suggestions while you type a number.
- **Call history:** see missed, declined and forwarded calls, and call back from the same account.
- **Automatic tones:** dial `600,,12` to call 600 and send the tones 12 after the answer. Each comma waits two seconds.
- **Aster:** open the Aster web interface in the app and see which SIM your calls use.

Video, messages and encrypted calls are not supported.

## Getting Started

### Prerequisites

- A 64-bit ARM phone with Android 10 or newer
- An Asterisk server that the phone can reach over Wi-Fi or a VPN
- A SIP account on that server with the G.711 codec (`alaw` or `ulaw`)

### Installation

1. Download the APK from the [latest release](https://github.com/Sheepsticked/aster-phone/releases/latest) and open it
   on the phone. Allow the installation if Android asks.
2. Open **Settings → Accounts** and tap **Add account**. Enter the extension, the password and the server address, for example
   `192.0.2.10`. The default port `5060` and UDP work for most servers.
3. Open **Settings → Call readiness** and fix every item under **Needs attention**. Without this, Android can stop the app and you will miss calls.
4. On a Samsung phone, also add the app to **Settings → Battery → Background usage limits → Never sleeping apps**.

When the account shows **Registered**, you can make and receive calls.

> [!NOTE]
> After a reboot, unlock the phone once. The app then starts by itself.

## Usage

- **Change the account:** tap the account at the top of the dialer. Hold an account in the list to edit it.
- **Call the last number again:** the empty keypad shows the number you called last, with its name when it is in your contacts.
  Tap it to bring the number back, then call. When you have copied a phone number, **Paste** stands next to it.
- **Save a number:** type it, tap **New contact**, or **Existing** to add it to a contact you have.
- **Call back:** on the **Recents** tab, tap the phone icon. Tap the entry itself to put the number in the dialer, or hold it to
  call through another account, copy the number or delete the call.
- **Clear missed calls:** on the **Recents** tab, choose **Missed** and tap **Clear missed**. **Clear all** under **All** empties the
  whole list. Opening **Recents** also removes the count and the missed call notifications.
- **Change the theme, ringtone or vibration:** open **Settings**.
- **Hide the background notification:** tap **Hide** on it. Calls still arrive, and you still see notifications about
  calls and connection problems.

### Aster

If your server runs Aster, the app finds it by itself. Open the **Aster** tab and sign in with your Aster password.

The dialer then shows which modem and SIM the selected account uses for calls. The line is red when the modem is not
ready.

If Aster is not found, for example because it uses another port, see [Aster page](docs/ASTER.md).

## Troubleshooting

If calls do not arrive, check **Settings → Call readiness** first. For other problems and the recommended Asterisk settings, see
[Troubleshooting](docs/TROUBLESHOOTING.md).

If this does not help, [open an issue](https://github.com/Sheepsticked/aster-phone/issues). Do not include passwords or
phone numbers.

## Security

Calls and the connection to the server are not encrypted. Use the app in your local network or over a VPN.

SIP passwords are stored encrypted on the phone. Contacts are read only on the phone and are not uploaded.

## Development

See [Development](docs/DEVELOPMENT.md) for how to build, test and sign the app.

## License

GPL-3.0-or-later, see [LICENSE](LICENSE). The app uses the [Linphone SDK](https://linphone.org) (GPL-3.0) and
[Material Icons](https://github.com/google/material-design-icons) (Apache-2.0).
