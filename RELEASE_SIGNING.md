# Android release signing

The release build reads `.release-signing/signing.properties`, which points to
`.release-signing/lilacanime-release.jks`. Both files are local and ignored by Git.
Back up the entire `.release-signing` directory securely. Future APKs must use
the same key to update an installed release app without removing its data.

Build with `./gradlew :app:assembleRelease`. The build fails if the signing
properties file is missing. A release APK has a different signature from the
debug APK, so Android cannot install it as an update over a debug installation.
