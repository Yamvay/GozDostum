package com.gozdostum.core.common

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Error(val exception: AppException) : AppResult<Nothing>()

    inline fun onSuccess(action: (T) -> Unit): AppResult<T> {
        if (this is Success) action(data)
        return this
    }

    inline fun onError(action: (AppException) -> Unit): AppResult<T> {
        if (this is Error) action(exception)
        return this
    }
}

sealed class AppException(
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause) {
    class Network(message: String, cause: Throwable? = null) : AppException(message, cause)
    class Auth(message: String, cause: Throwable? = null) : AppException(message, cause)
    class Permission(message: String, cause: Throwable? = null) : AppException(message, cause)
    class OfflineFallback(message: String, cause: Throwable? = null) : AppException(message, cause)
    class Validation(message: String, cause: Throwable? = null) : AppException(message, cause)
    class Unknown(message: String, cause: Throwable? = null) : AppException(message, cause)
}

inline fun <T> runAppCatching(
    mapper: (Throwable) -> AppException = { AppException.Unknown(it.message ?: "Bilinmeyen hata", it) },
    block: () -> T
): AppResult<T> = try {
    AppResult.Success(block())
} catch (ce: kotlinx.coroutines.CancellationException) {
    throw ce
} catch (t: Throwable) {
    AppResult.Error(mapper(t))
}
