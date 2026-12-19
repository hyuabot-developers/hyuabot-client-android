package app.kobuggi.hyuabot.service.appauth

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds and emulators cannot pass Play Integrity, so they use the debug provider. It logs a
 * debug secret on first launch, which must be registered under Manage debug tokens in the Firebase
 * console. Never commit that secret: the repository is public.
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
