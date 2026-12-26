package com.krillsson.monitee.desktop.update

sealed interface UpdateProgress {
    data object Idle : UpdateProgress
    data object Working : UpdateProgress
    data class Failed(val message: String) : UpdateProgress
}
