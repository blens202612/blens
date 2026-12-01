package com.blens.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.blens.ui.detail.DetailScreen
import com.blens.ui.home.HomeScreen
import com.blens.ui.scan.ScanScreen

object Routes {
    const val HOME = "home"
    const val SCAN = "scan"
    const val DETAIL = "detail/{fingerprint}"
    fun detail(fingerprint: String) = "detail/${Uri.encode(fingerprint)}"
}

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(onStartScan = { nav.navigate(Routes.SCAN) })
        }
        composable(Routes.SCAN) {
            ScanScreen(
                onBack = { nav.popBackStack() },
                onDeviceClick = { fp -> nav.navigate(Routes.detail(fp)) },
            )
        }
        composable(
            route = Routes.DETAIL,
            arguments = listOf(navArgument("fingerprint") { type = NavType.StringType }),
        ) {
            DetailScreen(onBack = { nav.popBackStack() })
        }
    }
}
