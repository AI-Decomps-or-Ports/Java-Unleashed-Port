# Signing

No signing key is kept in this repository. Android only installs an update over an earlier build
when both are signed with the same key, so builds you want to update in place need one fixed key
of your own.

Without a key, the build still works: debug builds are signed with Android's own debug key (the
one on your machine, so each machine gives a different signature) and release builds come out
unsigned.

## Use your own key

Make a key once (keep it and its passwords somewhere safe, outside the repository):

```sh
keytool -genkeypair -v -keystore ~/unleashed-port.keystore -alias port \
    -keyalg RSA -keysize 4096 -validity 10000
```

Then either:

**A. A local file.** Create `app/signing/signing.properties` (ignored by git):

```properties
# paths are relative to app/
storeFile=signing/port.keystore
storePassword=...
keyAlias=port
keyPassword=...
```

and put the keystore at that path (`app/signing/*.keystore` and `*.jks` are ignored by git too).

**B. Environment variables** (these win over the file):

| Variable | What |
| --- | --- |
| `UNLEASHED_KEYSTORE` | path to the keystore (relative paths are relative to `app/`) |
| `UNLEASHED_KEYSTORE_PASSWORD` | the keystore's password |
| `UNLEASHED_KEY_ALIAS` | the key's alias |
| `UNLEASHED_KEY_PASSWORD` | the key's password |

The same key signs debug and release builds when it is set.

## GitHub Actions

The `apk` workflow signs with a fixed key only if the repository has these secrets:
`UNLEASHED_KEYSTORE_B64` (the keystore file, base64), `UNLEASHED_KEYSTORE_PASSWORD`,
`UNLEASHED_KEY_ALIAS` and `UNLEASHED_KEY_PASSWORD`. Without them it builds with the runner's
debug key. Pull requests from forks never get the secrets.

Never commit a keystore, a `signing.properties` file or a password. If a key was ever committed,
treat it as public: make a new one for anything you publish.
