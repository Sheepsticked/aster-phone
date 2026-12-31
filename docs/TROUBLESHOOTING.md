# Troubleshooting

## Calls do not arrive

1. Under **Settings → Call readiness**, fix every item under **Needs attention**.
2. On a Samsung phone, add the app to **Settings → Battery → Background usage limits → Never sleeping apps**.
3. Check that the account shows **Registered** under **Settings → Accounts**. If not, check the password, the server address
   and the Wi-Fi or VPN connection.
4. After a reboot, unlock the phone once. The app cannot start before that.

The app shows a notification when an account is not registered for more than two minutes.

## Calls stop after the phone changes networks

When the phone moves between Wi-Fi and mobile data, it registers again from a new address. If Asterisk allows only one
address for the account, it can refuse the new one with `403 Forbidden` until the old one expires. The app then shows
**Refused: the server may still hold an old address**.

Set `remove_existing` in `pjsip.conf`, so that the new address replaces the old one:

```ini
[phone-aor](!)
type = aor
max_contacts = 1
remove_existing = yes
```

## The battery drains quickly

Every message from the server wakes the phone. Use intervals of a few minutes instead of the 30 to 60 seconds that are
common for desk phones:

| Setting | Where | Suggested value |
| --- | --- | --- |
| `qualify_frequency` | AOR in `pjsip.conf` | `300` |
| `keep_alive_interval`, only for TCP | `[global]` in `pjsip.conf` | `300` |
| **Re-register every** | Account in the app | `600`, the default, or more |

A longer registration interval does not delay calls after a network change. The app then registers again at once.

## TCP does not connect

Asterisk needs a TCP transport in `pjsip.conf`:

```ini
[transport-tcp]
type = transport
protocol = tcp
bind = 0.0.0.0:5060
```

## See the SIP messages

Turn on **Detailed SIP log** under **Settings** and read the log with `adb logcat`. Turn it off when you are done. The
log contains phone numbers and server addresses, so remove them before you share it.
