package com.vellum.reader.data.provider.zlib

/** Server explicitly said the session is no longer valid. Re-login through the native sign-in screen. */
class ZlibAuthException(
    message: String = "Z-Library session expired. Sign in again to continue.",
) : Exception(message)

/** Daily per-user download budget is spent. */
class ZlibQuotaExceededException : Exception(ZlibConstants.QUOTA_EXHAUSTED_MESSAGE)

/** Network failure or 5xx — the public domain may need re-probing. */
class ZlibNetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Unexpected response shape or non-auth HTTP error. */
class ZlibProtocolException(message: String) : Exception(message)
