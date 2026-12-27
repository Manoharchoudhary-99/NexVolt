# NexVolt — Smart EV Route Planning & Charging (Pune & PCMC)

**One EV. One App. Multiple Charging Networks.**

NexVolt is a native Android application built with Kotlin, Jetpack Compose, Material 3, Firebase Firestore, Google Sign-In (Credential Manager), Room caching, DataStore, and Google Maps Platform.

## Features Implemented
- **Onboarding & Google Sign-In**: Branded carousel with location rationale and Credential Manager sign-in (`GetSignInWithGoogleOption`).
- **Home Dashboard**: Dark forest-green active EV hero card, battery range estimate, quick Pune/PCMC routes, nearby stations, favourites, recently viewed, and charging activity.
- **Smart Route Planner**: Interactive Google Maps Compose canvas (with automatic light Pune corridor preview fallback when `MAPS_API_KEY` is missing), debounced Places API (New) autocomplete, cached Routes API (New) Essentials alternatives, EV/battery controls, and expandable route comparison sheet.
- **Route Details**: Turn-by-turn summary, ordered charging stops with connector match, detour distance/time, and live **Add / Remove Stop** recalculation.
- **Charging Station Discovery & Details**: 13 curated sample hubs covering all 11 Pune & PCMC target areas (Shivajinagar, Kothrud, Baner, Balewadi, Wakad, Hinjewadi, Aundh, Kharadi, Hadapsar, Pimpri, Chinchwad) plus Expressway corridors.
- **Charging Cockpit (Demo)**: Dark forest-green charging screen with animated radial gauge, DC taper curve, live kWh/power/duration/cost telemetry, and Firestore session logging.
- **Booking & Demo UPI**: Slot reservation, simulated UPI checkout, transaction history, and GST-style demo invoice dialog.
- **Profile & EV Garage**: Pre-seeded popular Indian EVs (Tata Nexon.ev LR 45 kWh, MG ZS EV, BYD Atto 3 ER, Mahindra XUV400 EL Pro), custom EV CRUD, route reserve preferences, favourites, and history.

## Demo vs. Live Integrations
- **Live Cloud Sync**: Firebase Firestore (`/users/{userId}/...` with zero-trust rules) + Google Sign-In.
- **Live Mapping (when `MAPS_API_KEY` is configured)**: Maps SDK for Android, Routes API (New) Essentials, Places API (New) with Room caching and debounced queries.
- **Clearly Labeled Demo Data**: Station availability, ₹/kWh tariffs, charging session telemetry, slot bookings, and UPI payments are simulated MVP data backed by OCPI-ready provider interfaces.

## Configuring Google Maps Platform (`MAPS_API_KEY`)
1. Open the **Secrets panel in AI Studio** and add `MAPS_API_KEY` with your Google Cloud API key. (Do **not** commit real keys or put them in `local.properties`.)
2. In **Google Cloud Console**, enable:
   - Maps SDK for Android (unlimited free mobile loads)
   - Routes API (`TRAFFIC_UNAWARE` Essentials field mask used to minimize cost)
   - Places API (New) (400 ms debounce + session tokens + Room caching)
3. Restrict your key to Android package `com.aistudio.nexvolt.kpvqmr` and your signing SHA-1 fingerprint, and configure monthly quotas and billing budget alerts (check Google Maps Platform India pricing sheet for current SKU-specific free caps).

> **Security Warning**: Android APKs can be decompiled, and any API keys packaged via `BuildConfig` or manifest metadata can be extracted. Do not share generated APK files publicly if they contain billing-enabled keys. For production releases, move Routes/Places API calls behind a secure server proxy.
