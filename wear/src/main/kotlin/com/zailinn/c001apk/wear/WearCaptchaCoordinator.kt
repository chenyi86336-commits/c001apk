package com.zailinn.c001apk.wear

import com.zailinn.c001apk.core.net.CaptchaChallenge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates one in-flight Yidun CAPTCHA verification between CoolapkClient's
 * suspending interceptor and the full-screen GeckoView overlay.
 */
class WearCaptchaCoordinator {
    class Pending(
        val challenge: CaptchaChallenge,
        private val deferred: CompletableDeferred<String?>,
    ) {
        val isCompleted: Boolean
            get() = deferred.isCompleted

        fun acceptValidate(validate: String?): Boolean {
            val proof = challenge.proof(validate) ?: return false
            return deferred.complete(proof)
        }

        fun cancel() {
            deferred.complete(null)
        }
    }

    private val mutex = Mutex()
    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending.asStateFlow()

    suspend fun verify(challenge: CaptchaChallenge): String? = mutex.withLock {
        val deferred = CompletableDeferred<String?>()
        val request = Pending(challenge, deferred)
        _pending.value = request
        try {
            deferred.await()
        } finally {
            if (_pending.value === request) _pending.value = null
        }
    }

    fun cancelActive() {
        _pending.value?.cancel()
    }
}
