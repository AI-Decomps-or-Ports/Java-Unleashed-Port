# Signing key (private repo only)

`port.keystore` signs every build of this app (debug and release, here and on GitHub), so a new
build always installs over the old one and keeps your saves and unpacked game data.

It is a throwaway key made only for this private, personal-use app (owner's choice: keep it in
the private repo rather than in GitHub secrets). Password `unleashed-port`, alias `port`.
Never reuse it for anything published.
