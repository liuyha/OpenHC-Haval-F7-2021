package io.github.gcbond.openhc.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.gcbond.openhc.IdentityLoader
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.connection.Notice

/** 缺参数时首页仍可查看操作说明和设置，点开始只解释如何补齐，不触发系统授权。 */
@Composable
internal fun identityProblem(identity: IdentityLoader.Result): String? = when (identity) {
    is IdentityLoader.Result.Loaded -> null
    IdentityLoader.Result.Missing -> stringResource(R.string.home_identity_missing)
    is IdentityLoader.Result.Invalid -> stringResource(R.string.home_identity_invalid, identity.reason)
}

internal fun ConnectionUiState.withoutIdentityNotice(): ConnectionUiState =
    if (notice == Notice.IdentityMissing || notice is Notice.IdentityInvalid) copy(notice = null) else this
