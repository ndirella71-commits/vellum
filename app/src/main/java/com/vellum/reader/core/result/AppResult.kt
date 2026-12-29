package com.vellum.reader.core.result

/** Explicit result type so repository boundaries never throw for expected failures. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

sealed interface AppError {
    val message: String

    data class Network(override val message: String) : AppError
    data class Auth(override val message: String) : AppError
    data class Quota(override val message: String) : AppError
    data class NotFound(override val message: String) : AppError
    data class Storage(override val message: String) : AppError
    data class Unsupported(override val message: String) : AppError
    data class Unknown(override val message: String) : AppError
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(value))
    is AppResult.Failure -> this
}
