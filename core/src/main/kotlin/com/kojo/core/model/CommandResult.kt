package com.kojo.core.model

/**
 * Platform-independent outcome returned by a command handler.
 * The initial foundation build defines the contract only; handlers are added later.
 */
sealed interface CommandResult {
    data object Success : CommandResult
    data class NeedsClarification(val prompt: String) : CommandResult
    data class Unsupported(val reason: String) : CommandResult
    data class Failure(val message: String) : CommandResult
    data class PermissionRequired(val permission: String, val explanation: String) : CommandResult
}
