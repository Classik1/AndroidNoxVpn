package app.nox.vpn.feature.main

import app.nox.vpn.domain.ImportProblem

sealed interface NoxMessage {
    data object ProfileImported : NoxMessage
    data object StorageReadFailed : NoxMessage
    data object SelectFailed : NoxMessage
    data object DeleteFailed : NoxMessage
    data object LaunchDenied : NoxMessage
    data object PermissionDenied : NoxMessage
    data class ImportFailed(val problem: ImportProblem) : NoxMessage
}
