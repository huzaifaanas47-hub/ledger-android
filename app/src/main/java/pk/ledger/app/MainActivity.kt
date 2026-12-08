package pk.ledger.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LedgerTheme { App(vm) } }
    }

    override fun onStop() { super.onStop(); vm.onBackground() }
    override fun onStart() { super.onStart(); vm.onForeground() }
}

private val tabs: List<Triple<Tab, String, ImageVector>> = listOf(
    Triple(Tab.Khata, "Khata", LedgerIcons.Khata),
    Triple(Tab.Cash, "Cash", LedgerIcons.Wallet),
    Triple(Tab.Bills, "Bills", LedgerIcons.Bill),
    Triple(Tab.Stock, "Stock", LedgerIcons.Stock),
    Triple(Tab.More, "More", LedgerIcons.Grid),
)

@Composable
fun App(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.toast) {
        val t = vm.toast
        if (t != null) { snack.showSnackbar(t); vm.toast = null }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            when {
                !vm.loggedIn -> AuthScreen(vm)
                vm.locked -> LockScreen(vm)
                else -> MainShell(vm, snack)
            }
            if (vm.busy > 0) LinearProgressIndicator(Modifier.fillMaxWidth().statusBarsPadding().align(Alignment.TopCenter))
        }
    }

    vm.message?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.message = null },
            confirmButton = { TextButton(onClick = { vm.message = null }) { Text("OK") } },
            text = { Text(msg) }
        )
    }
}

@Composable
private fun MainShell(vm: AppViewModel, snack: SnackbarHostState) {
    val top = vm.stack.lastOrNull()
    BackHandler(enabled = top != null || vm.tab != Tab.Khata) {
        if (!vm.back()) vm.tab = Tab.Khata
    }

    if (top != null) {
        Scaffold(snackbarHost = { SnackbarHost(snack) }, containerColor = MaterialTheme.colorScheme.background) { pad ->
            Box(Modifier.padding(pad)) {
                when (top) {
                    is Route.PartyLedger -> PartyLedgerScreen(vm, top.id)
                    is Route.ItemDetail -> ItemScreen(vm, top.id)
                    is Route.BillDetail -> BillScreen(vm, top.id)
                    is Route.NewBill -> NewBillScreen(vm, top.partyId)
                    is Route.StaffDetail -> StaffScreen(vm, top.id)
                    Route.StaffList -> StaffListScreen(vm)
                    Route.Reports -> ReportsScreen(vm)
                    Route.Businesses -> BusinessesScreen(vm)
                    Route.Settings -> SettingsScreen(vm)
                }
            }
        }
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                for ((t, label, icon) in tabs) {
                    NavigationBarItem(
                        selected = vm.tab == t, onClick = { vm.tab = t },
                        icon = { Icon(icon, contentDescription = null) }, label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (vm.tab) {
                Tab.Khata -> KhataTab(vm)
                Tab.Cash -> CashTab(vm)
                Tab.Bills -> BillsTab(vm)
                Tab.Stock -> StockTab(vm)
                Tab.More -> MoreTab(vm)
            }
        }
    }
}
