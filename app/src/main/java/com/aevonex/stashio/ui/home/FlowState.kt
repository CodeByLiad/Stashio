// SPDX-License-Identifier: GPL-3.0-or-later
package com.aevonex.stashio.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Collects a database flow for the screen. A flow can fail while the vault is closing (the database shuts under
 * it); that must end the collection quietly, never crash, so errors are swallowed and the last value stays.
 * [key] decides when to start over, normally the repository the flow came from.
 */
@Composable
fun <T> Flow<T>.collectSafely(key: Any, initial: T): State<T> =
    remember(key) { catch { } }.collectAsStateWithLifecycle(initial)

/** Like [collectSafely] but null until the first value arrives, so a screen can tell "loading" from "empty". */
@Composable
fun <T : Any> Flow<T>.collectSafelyOrNull(key: Any): State<T?> =
    remember(key) { map<T, T?> { it }.catch { } }.collectAsStateWithLifecycle(null)
