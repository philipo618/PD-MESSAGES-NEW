# PD MESSAGES — Sound Asset Licensing & Provenance Record

**Date Verified:** 2026-12-03  
**Project:** PD MESSAGES (`com.aistudio.pdmessages.pdxsmq`)  
**Repository:** `philipo618/PD-MESSAGES-NEW`  

## Licensing Research Summary

Before selecting audio assets for PD MESSAGES, legitimate public sound libraries were reviewed against Android APK redistribution and open-source GitHub source-code distribution rules:

1. **Mixkit Sound Effects (`https://mixkit.co/free-sound-effects/`, License: `https://mixkit.co/license/`):**  
   Mixkit permits free personal and commercial inclusion inside compiled end-product apps without attribution, **but explicitly prohibits redistributing standalone raw audio files alongside source code or inside reusable source repositories**. Because PD MESSAGES is hosted in an open GitHub repository (`philipo618/PD-MESSAGES-NEW`), bundling third-party Mixkit `.wav`/`.mp3` files inside `app/src/main/res/raw/` would violate that restriction.
2. **Pixabay Sound Effects (`https://pixabay.com/sound-effects/`) & Freesound (`https://freesound.org/`):**  
   Direct file retrieval and per-file license verification from automated downloads could not be executed in the offline/unauthenticated build environment without user authentication/browser verification. Per project policy, unverified or un-downloaded third-party files were **not** substituted.

## Resolution: Original Custom-Synthesized Acoustic Assets (CC0 1.0)

To guarantee a clean, modern, pleasant messaging soundscape with **zero third-party copyright or source-distribution ambiguity**, 12 bespoke 48 kHz 16-bit mono PCM `.wav` assets were synthesized specifically for PD MESSAGES using smooth resonant harmonic and swept bubble-pop acoustic modeling with cosine-tapered anti-click fades.

All 12 files are **100% original project assets** dedicated under **CC0 1.0 Universal (Public Domain Dedication)** (`https://creativecommons.org/publicdomain/zero/1.0/`).

### Outgoing Message Sounds (`app/src/main/res/raw/`)

| Filename | Option Name | Original Source | Creator | Original Asset URL | License Name | Attribution Required | Date Verified | Modifications Made |
|---|---|---|---|---|---|---|---|---|
| `pd_out_soft_digital_tap.wav` | Soft Digital Tap | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_out_soft_digital_tap.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized, normalized to -6.0 dBFS, 4 ms edge fades |
| `pd_out_gentle_message_pop.wav` | Gentle Message Pop | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_out_gentle_message_pop.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized pitch-swept pop, normalized to -5.5 dBFS |
| `pd_out_premium_glass_click.wav` | Premium Glass Click | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_out_premium_glass_click.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized modal glass transient, normalized to -6.0 dBFS |
| `pd_out_smooth_confirmation.wav` | Smooth Confirmation | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_out_smooth_confirmation.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized two-note ascending interval, normalized to -5.5 dBFS |
| `pd_out_subtle_messenger_tone.wav` | Subtle Messenger Tone | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_out_subtle_messenger_tone.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized velvet plucked dyad, normalized to -5.5 dBFS |
| `pd_out_modern_bubble_pop.wav` | Modern Bubble Pop | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_out_modern_bubble_pop.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized airy droplet pop, normalized to -5.5 dBFS |

### Incoming Message Sounds (`app/src/main/res/raw/`)

| Filename | Option Name | Original Source | Creator | Original Asset URL | License Name | Attribution Required | Date Verified | Modifications Made |
|---|---|---|---|---|---|---|---|---|
| `pd_in_soft_incoming_chime.wav` | Soft Incoming Chime | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_in_soft_incoming_chime.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized warm two-note chime, normalized to -4.0 dBFS |
| `pd_in_gentle_glass_notification.wav` | Gentle Glass Notification | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_in_gentle_glass_notification.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized harmonic glass bloom, normalized to -4.5 dBFS |
| `pd_in_warm_message_arrival.wav` | Warm Message Arrival | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_in_warm_message_arrival.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized warm felt triad, normalized to -4.0 dBFS |
| `pd_in_minimal_digital_bell.wav` | Minimal Digital Bell | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_in_minimal_digital_bell.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized pure single bell drop, normalized to -4.5 dBFS |
| `pd_in_modern_messenger_alert.wav` | Modern Messenger Alert | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_in_modern_messenger_alert.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized friendly double-note drop, normalized to -4.5 dBFS |
| `pd_in_elegant_short_notification.wav` | Elegant Short Notification | Original custom DSP synthesis (48 kHz 16-bit WAV) | Philipo Dickson / PD MESSAGES | Original project asset (`app/src/main/res/raw/pd_in_elegant_short_notification.wav`) | CC0 1.0 Universal | None | 2026-12-03 | Synthesized calm C6-G6 drop, normalized to -4.5 dBFS |
