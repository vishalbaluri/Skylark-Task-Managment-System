package com.skylark.tasks.core.common.result

sealed interface AppError {
    data class Network(val message: String = "No internet connection") : AppError
    data class Unauthorized(val message: String = "Please sign in again") : AppError
    data class Forbidden(val message: String = "You do not have permission for this action") : AppError
    data class Validation(val message: String) : AppError
    data class AccountDeactivated(val message: String = "Your account has been deactivated") : AppError
    data class Unknown(val message: String = "Something went wrong") : AppError
}

sealed interface Resource<out T> {
    data object Loading : Resource<Nothing>
    data class Success<T>(val data: T) : Resource<T>
    data class Error(val error: AppError) : Resource<Nothing>
}
