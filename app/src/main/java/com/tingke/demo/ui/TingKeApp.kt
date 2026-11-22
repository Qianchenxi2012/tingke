package com.tingke.demo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * 两个页面：采集（MainScreen）与手账（JournalScreen）。
 * 只有一个 ViewModel，两个页面共享同一份 captures，切页不重新拉数据。
 */
@Composable
fun TingKeApp() {
    val vm: CaptureViewModel = viewModel()
    var page by rememberSaveable { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        when (page) {
            0 -> MainScreen(vm = vm, onOpenJournal = { page = 1 })
            else -> JournalScreen(vm = vm, onBack = { page = 0 })
        }
    }
}
