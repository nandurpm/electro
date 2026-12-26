# ELECTRO 5.0.4

- Fix CircuitScope Instagram photos and videos inside the app: strip the WebView marker from the embedded user agent and accept third-party cookies so Instagram/YouTube embeds can load and play.
- Allow tapped media to start without a second gesture and support fullscreen HTML5 video with back-button exit.
- Main-frame navigation remains first-party only; no JavaScript bridge, file access, installer privilege, new account SDK, or app identity change.
- Physical-device confirmation of Instagram playback is still required.
